package com.autopi.autopieapp.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RealtimeExtraRefreshTrackerTest {
    @Test fun `typing or pasting keeps the triggering field while other fields refresh`() {
        val tracker = RealtimeExtraRefreshTracker()
        tracker.edited("text")
        val run = tracker.startRun()

        assertFalse(tracker.canRefresh("text", run))
        assertTrue(tracker.canRefresh("dependent", run))
    }

    @Test fun `all edits combined by the debounce are preserved`() {
        val tracker = RealtimeExtraRefreshTracker()
        tracker.edited("first")
        tracker.edited("second")
        tracker.edited("first")
        val run = tracker.startRun()

        assertFalse(tracker.canRefresh("first", run))
        assertFalse(tracker.canRefresh("second", run))
        assertTrue(tracker.canRefresh("dependent", run))
    }

    @Test fun `edits during a run survive its completion and the following run`() {
        val tracker = RealtimeExtraRefreshTracker()
        val firstRun = tracker.startRun()
        tracker.edited("text")
        val secondRun = tracker.startRun()

        assertFalse(tracker.canRefresh("text", firstRun))
        assertFalse(tracker.canRefresh("text", secondRun))
        assertTrue(tracker.canRefresh("dependent", firstRun))
        assertTrue(tracker.canRefresh("dependent", secondRun))
    }

    @Test fun `a field can refresh again when another field triggers a later run`() {
        val tracker = RealtimeExtraRefreshTracker()
        tracker.edited("text")
        val firstRun = tracker.startRun()
        tracker.edited("button")
        val secondRun = tracker.startRun()

        assertFalse(tracker.canRefresh("text", firstRun))
        assertTrue(tracker.canRefresh("text", secondRun))
        assertFalse(tracker.canRefresh("button", secondRun))
    }

    @Test fun `an in-flight text fetch can detect a newer edit without blocking other fields`() {
        val tracker = RealtimeExtraRefreshTracker()
        val textRevision = tracker.editRevision("text")
        val otherRevision = tracker.editRevision("dependent")
        tracker.edited("text")

        assertNotEquals(textRevision, tracker.editRevision("text"))
        assertEquals(otherRevision, tracker.editRevision("dependent"))
    }

    @Test fun `a written binding can refresh until the user edits it again`() {
        val tracker = RealtimeExtraRefreshTracker()
        tracker.edited("field", "FIELD_VALUE", "typed")
        val firstRun = tracker.startRun()
        assertEquals(mapOf("FIELD_VALUE" to "typed"), firstRun.environmentWrites)
        assertTrue(tracker.canRefresh("field", firstRun))

        tracker.edited("field", "FIELD_VALUE", "")
        assertFalse(tracker.canRefresh("field", firstRun))
        val nextRun = tracker.startRun()
        assertEquals(mapOf("FIELD_VALUE" to ""), nextRun.environmentWrites)
        assertTrue(tracker.canRefresh("field", nextRun))
        assertTrue(tracker.startRun().environmentWrites.isEmpty())
    }

}
