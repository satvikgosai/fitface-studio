package dev.fitface.studio.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateScheduleTest {

    private fun v(text: String) = AppVersion.parse(text)!!

    private val day = UpdateSchedule.IntervalMillis
    private val now = 1_800_000_000_000L

    @Test
    fun dueWhenNeverCheckedOrADayHasPassed() {
        assertTrue(UpdateSchedule.isDue(null, now))
        assertTrue(UpdateSchedule.isDue(now - day, now))
        assertFalse(UpdateSchedule.isDue(now - day + 1, now))
        assertFalse(UpdateSchedule.isDue(now, now))
    }

    @Test
    fun aClockSetBackPastTheLastCheckIsDue() {
        assertTrue(UpdateSchedule.isDue(now + 1, now))
    }

    /** A notice lasts until the update is installed; only its "new" mark goes when offered. */
    @Test
    fun aNewerReleaseIsNewUntilTheDialogOffersIt() {
        assertEquals(UpdateNotice(v("0.3.2"), seen = false), UpdateSchedule.notice(v("0.3.2"), v("0.3.1"), null))
        assertEquals(UpdateNotice(v("0.3.2"), seen = false), UpdateSchedule.notice(v("0.3.2"), v("0.3.1"), v("0.3.1")))
        assertEquals(UpdateNotice(v("0.3.2"), seen = true), UpdateSchedule.notice(v("0.3.2"), v("0.3.1"), v("0.3.2")))
    }

    /** Seeing 0.3.2 offered does not hide 0.3.3 when it comes out. */
    @Test
    fun aReleaseAfterTheSeenOneIsNewAgain() {
        assertEquals(UpdateNotice(v("0.3.3"), seen = false), UpdateSchedule.notice(v("0.3.3"), v("0.3.1"), v("0.3.2")))
    }

    @Test
    fun nothingNewerOrNothingKnownIsNoNotice() {
        assertNull("installed it", UpdateSchedule.notice(v("0.3.2"), v("0.3.2"), v("0.3.2")))
        assertNull("a local build ahead", UpdateSchedule.notice(v("0.3.1"), v("0.3.2"), null))
        assertNull(UpdateSchedule.notice(null, v("0.3.1"), null))
        assertNull(UpdateSchedule.notice(v("0.3.2"), null, null))
    }
}
