package com.example.furyai.agent

import android.content.Context
import android.content.Intent
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.furyai.data.FuryStateHolder
import com.example.furyai.data.ScheduledTaskStore
import com.example.furyai.voice.WakeWordService

/**
 * Fires one scheduled task (issue #18). The task enters through the exact same
 * text-command path as a typed instruction, so the engine's deterministic
 * gates, confirmations and takeovers all apply unchanged — if a step needs the
 * owner's approval and nobody answers, it is denied, never auto-approved.
 * After firing, the worker re-arms the chain for the next day.
 */
class ScheduledTaskWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    companion object {
        const val KEY_SCHEDULE_ID = "schedule_id"
    }

    override suspend fun doWork(): Result {
        val scheduleId = inputData.getString(KEY_SCHEDULE_ID) ?: return Result.success()
        val schedule = ScheduledTaskStore.load(applicationContext)
            .firstOrNull { it.id == scheduleId }
            ?: return Result.success() // Schedule was removed; let the chain die.
        if (!schedule.enabled) return Result.success()

        FuryStateHolder.addLog("USER", "Scheduled task fired", schedule.task)
        val intent = Intent(applicationContext, WakeWordService::class.java).apply {
            action = WakeWordService.ACTION_TEXT_COMMAND
            putExtra(WakeWordService.EXTRA_COMMAND_TEXT, schedule.task)
        }
        applicationContext.startForegroundService(intent)

        // Re-arm for tomorrow so the daily chain survives this run.
        ScheduledTaskStore.arm(applicationContext, schedule)
        return Result.success()
    }
}
