package com.example.furyai.data

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar
import java.util.concurrent.TimeUnit

/** Next-occurrence maths for daily schedules (issue #18). */
class ScheduledTaskStoreTest {

    private fun at(hour: Int, minute: Int): Calendar =
        Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

    @Test
    fun laterTodayIsToday() {
        val delay = ScheduledTaskStore.delayUntilNext(11, 30, at(10, 0))
        assertEquals(TimeUnit.MINUTES.toMillis(90), delay)
    }

    @Test
    fun earlierTodayRollsToTomorrow() {
        val delay = ScheduledTaskStore.delayUntilNext(9, 0, at(10, 0))
        assertEquals(TimeUnit.HOURS.toMillis(23), delay)
    }

    @Test
    fun exactlyNowRollsToTomorrow() {
        val delay = ScheduledTaskStore.delayUntilNext(10, 0, at(10, 0))
        assertEquals(TimeUnit.DAYS.toMillis(1), delay)
    }

    @Test
    fun midnightFromLateEvening() {
        val delay = ScheduledTaskStore.delayUntilNext(0, 0, at(23, 30))
        assertEquals(TimeUnit.MINUTES.toMillis(30), delay)
    }
}
