package org.fossify.messages.helpers

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExportReminderSchedulerTest {
    private val day = ExportReminderScheduler.DAY_MILLIS

    @Test
    fun `does not notify when disabled or snoozed`() {
        val now = 20 * day
        assertFalse(
            ExportReminderScheduler.shouldNotify(
                nowMillis = now,
                enabled = false,
                intervalDays = 7,
                lastExportMillis = 10 * day,
                snoozedUntilMillis = 0L,
                latestReceivedMillis = 15 * day
            )
        )
        assertFalse(
            ExportReminderScheduler.shouldNotify(
                nowMillis = now,
                enabled = true,
                intervalDays = 7,
                lastExportMillis = 10 * day,
                snoozedUntilMillis = 25 * day,
                latestReceivedMillis = 15 * day
            )
        )
    }

    @Test
    fun `respects snooze window when user has never exported before`() {
        assertFalse(
            ExportReminderScheduler.shouldNotify(
                nowMillis = 5 * day,
                enabled = true,
                intervalDays = 7,
                lastExportMillis = 0L,
                snoozedUntilMillis = 7 * day,
                latestReceivedMillis = 4 * day
            )
        )
        assertTrue(
            ExportReminderScheduler.shouldNotify(
                nowMillis = 8 * day,
                enabled = true,
                intervalDays = 7,
                lastExportMillis = 0L,
                snoozedUntilMillis = 7 * day,
                latestReceivedMillis = 4 * day
            )
        )
        assertEquals(0, ExportReminderScheduler.daysSinceLastExport(8 * day, 0L))
    }

    @Test
    fun `skips reminder when no new messages arrived since last export`() {
        val now = 20 * day
        assertFalse(
            ExportReminderScheduler.shouldNotify(
                nowMillis = now,
                enabled = true,
                intervalDays = 7,
                lastExportMillis = 10 * day,
                snoozedUntilMillis = 0L,
                latestReceivedMillis = 9 * day
            )
        )
    }

    @Test
    fun `notifies when interval elapsed and new messages exist`() {
        val now = 20 * day
        assertTrue(
            ExportReminderScheduler.shouldNotify(
                nowMillis = now,
                enabled = true,
                intervalDays = 7,
                lastExportMillis = 13 * day,
                snoozedUntilMillis = 0L,
                latestReceivedMillis = 14 * day
            )
        )
        assertEquals(7, ExportReminderScheduler.daysSinceLastExport(now, 13 * day))
    }

    @Test
    fun `does not notify before interval elapses`() {
        val now = 19 * day
        assertFalse(
            ExportReminderScheduler.shouldNotify(
                nowMillis = now,
                enabled = true,
                intervalDays = 7,
                lastExportMillis = 13 * day,
                snoozedUntilMillis = 0L,
                latestReceivedMillis = 15 * day
            )
        )
    }
}
