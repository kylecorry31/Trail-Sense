package com.kylecorry.trail_sense.shared.andromeda_temp

import com.kylecorry.andromeda.core.time.TimeProvider
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class TimeoutTrackerTest {
    private class FakeTimeProvider(var elapsedMillis: Long = 0L) : TimeProvider {
        override fun elapsedRealtime() = elapsedMillis
        override fun currentTimeMillis() = elapsedMillis
    }

    @Test
    fun `starts on first timeout check by default`() {
        val timeProvider = FakeTimeProvider()
        val tracker = TimeoutTracker(timeProvider)

        assertFalse(tracker.isTimedOut(1_000L))
        timeProvider.elapsedMillis = 999L
        assertFalse(tracker.isTimedOut(1_000L))
        timeProvider.elapsedMillis = 1_000L
        assertTrue(tracker.isTimedOut(1_000L))
    }

    @Test
    fun `the first check can leave the timer stopped`() {
        val timeProvider = FakeTimeProvider()
        val tracker = TimeoutTracker(timeProvider)

        assertFalse(tracker.isTimedOut(0L, startIfNotStarted = false))
        timeProvider.elapsedMillis = 1_000L
        assertFalse(tracker.isTimedOut(1_000L, startIfNotStarted = false))

        tracker.start()
        timeProvider.elapsedMillis = 2_000L
        assertTrue(tracker.isTimedOut(1_000L, startIfNotStarted = false))
    }

    @Test
    fun `explicit start uses the start time and restarts the timeout`() {
        val timeProvider = FakeTimeProvider(1_000L)
        val tracker = TimeoutTracker(timeProvider)

        tracker.start()
        timeProvider.elapsedMillis = 1_999L
        assertFalse(tracker.isTimedOut(1_000L))
        timeProvider.elapsedMillis = 2_000L
        assertTrue(tracker.isTimedOut(1_000L))

        timeProvider.elapsedMillis = 3_000L
        tracker.start()
        assertFalse(tracker.isTimedOut(1_000L))
        timeProvider.elapsedMillis = 4_000L
        assertTrue(tracker.isTimedOut(1_000L))
    }

    @Test
    fun `reset stops tracking until the next check starts it again`() {
        val timeProvider = FakeTimeProvider()
        val tracker = TimeoutTracker(timeProvider)

        tracker.start()
        timeProvider.elapsedMillis = 2_000L
        tracker.reset()
        assertFalse(tracker.isTimedOut(1_000L, startIfNotStarted = false))

        assertFalse(tracker.isTimedOut(1_000L))
        timeProvider.elapsedMillis = 3_000L
        assertTrue(tracker.isTimedOut(1_000L))
    }
}
