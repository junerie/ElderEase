package com.veiren.elderease.service

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar

class AlarmSchedulerTest {

    private fun at(day: Int, hour: Int, minute: Int): Long = Calendar.getInstance().apply {
        set(2026, Calendar.MARCH, day, hour, minute, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    @Test fun `later today stays today`() {
        assertEquals(at(10, 20, 0), AlarmScheduler.nextTriggerAt(20, 0, now = at(10, 8, 0)))
    }

    @Test fun `earlier today moves to tomorrow`() {
        assertEquals(at(11, 7, 30), AlarmScheduler.nextTriggerAt(7, 30, now = at(10, 8, 0)))
    }

    @Test fun `exactly now moves to tomorrow so it does not fire twice`() {
        assertEquals(at(11, 8, 0), AlarmScheduler.nextTriggerAt(8, 0, now = at(10, 8, 0)))
    }
}
