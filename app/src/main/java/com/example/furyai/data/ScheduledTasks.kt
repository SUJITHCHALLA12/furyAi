package com.example.furyai.data

import android.content.Context
import androidx.work.Data
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.example.furyai.agent.ScheduledTaskWorker
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar
import java.util.UUID
import java.util.concurrent.TimeUnit

/** One owner-configured daily schedule (issue #18). */
data class FurySchedule(
    val id: String = UUID.randomUUID().toString(),
    val hour: Int,
    val minute: Int,
    val task: String,
    val enabled: Boolean = true
)

/**
 * Stores Fury's schedules and keeps WorkManager in step with them.
 *
 * A schedule is a chain of one-time work requests: each run enqueues the next
 * day's run, so pause/remove only has to cancel the pending link. The worker
 * starts the normal text-command path, so every action a scheduled task takes
 * goes through the same deterministic gates and owner confirmations as an
 * interactive task — a schedule never grants approval by itself.
 */
object ScheduledTaskStore {
    private const val PREFS_NAME = "furyai_prefs"
    private const val KEY = "schedules_json"
    private const val WORK_PREFIX = "fury_schedule_"

    fun load(context: Context): List<FurySchedule> {
        val raw = context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getString(KEY, "[]") ?: "[]"
        val result = mutableListOf<FurySchedule>()
        runCatching {
            val array = JSONArray(raw)
            for (i in 0 until array.length()) {
                val item = array.getJSONObject(i)
                result.add(
                    FurySchedule(
                        id = item.optString("id"),
                        hour = item.optInt("hour"),
                        minute = item.optInt("minute"),
                        task = item.optString("task"),
                        enabled = item.optBoolean("enabled", true)
                    )
                )
            }
        }
        return result
    }

    fun save(context: Context, schedules: List<FurySchedule>) {
        val array = JSONArray()
        schedules.forEach { schedule ->
            array.put(
                JSONObject()
                    .put("id", schedule.id)
                    .put("hour", schedule.hour)
                    .put("minute", schedule.minute)
                    .put("task", schedule.task)
                    .put("enabled", schedule.enabled)
            )
        }
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY, array.toString())
            .apply()
    }

    /** Milliseconds from now until the schedule's next occurrence (today if still ahead). */
    fun delayUntilNext(hour: Int, minute: Int, now: Calendar = Calendar.getInstance()): Long {
        val next = now.clone() as Calendar
        next.set(Calendar.HOUR_OF_DAY, hour)
        next.set(Calendar.MINUTE, minute)
        next.set(Calendar.SECOND, 0)
        next.set(Calendar.MILLISECOND, 0)
        if (!next.after(now)) next.add(Calendar.DAY_OF_YEAR, 1)
        return next.timeInMillis - now.timeInMillis
    }

    /** (Re)arms the pending run for [schedule]; a disabled schedule is disarmed instead. */
    fun arm(context: Context, schedule: FurySchedule) {
        val manager = WorkManager.getInstance(context.applicationContext)
        val workName = WORK_PREFIX + schedule.id
        if (!schedule.enabled) {
            manager.cancelUniqueWork(workName)
            return
        }
        val request = OneTimeWorkRequestBuilder<ScheduledTaskWorker>()
            .setInitialDelay(delayUntilNext(schedule.hour, schedule.minute), TimeUnit.MILLISECONDS)
            .setInputData(Data.Builder().putString(ScheduledTaskWorker.KEY_SCHEDULE_ID, schedule.id).build())
            .addTag(workName)
            .build()
        manager.enqueueUniqueWork(workName, ExistingWorkPolicy.REPLACE, request)
    }

    fun disarm(context: Context, scheduleId: String) {
        WorkManager.getInstance(context.applicationContext)
            .cancelUniqueWork(WORK_PREFIX + scheduleId)
    }
}
