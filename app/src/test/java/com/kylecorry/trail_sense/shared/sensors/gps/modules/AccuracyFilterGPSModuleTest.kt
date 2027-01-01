package com.kylecorry.trail_sense.shared.sensors.gps.modules

import com.kylecorry.andromeda.core.time.TimeProvider
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.settings.infrastructure.IGPSPreferences
import com.kylecorry.trail_sense.shared.sensors.gps.GPSAccuracyFilter
import com.kylecorry.trail_sense.shared.sensors.gps.ModularGPSData
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import java.time.Duration

class AccuracyFilterGPSModuleTest {
    private val configuredFilter = GPSAccuracyFilter(16f, Duration.ofSeconds(8))
    private val prefs = mock<IGPSPreferences> {
        on { accuracyFilter }.thenReturn(configuredFilter)
    }
    private var nowMillis = 0L
    private val timeProvider = object : TimeProvider {
        override fun elapsedRealtime() = nowMillis
        override fun currentTimeMillis() = nowMillis
    }
    private val module = AccuracyFilterGPSModule(prefs, mock(), timeProvider)
    private val previous = ModularGPSData(location = Coordinate(0.5, 0.5), eventTimeElapsedNanos = 0L)
    private val accuracyWait = configuredFilter.maxAccuracyWait!!.toMillis()

    private fun secondsToNanos(seconds: Long) = seconds * 1_000_000_000L

    private fun reading(accuracy: Float?) = ModularGPSData(
        location = Coordinate(1.0, 1.0), hasValidReading = true, horizontalAccuracy = accuracy,
        eventTimeElapsedNanos = previous.eventTimeElapsedNanos + secondsToNanos(1)
    )

    @Test
    fun `accepts inaccurate reading when there is no previous location`() = runBlocking<Unit> {
        val empty = ModularGPSData(eventTimeElapsedNanos = 0L)
        assertTrue(module.update(empty, reading(100f)))
        assertFalse(module.update(previous, reading(100f)))
    }

    @Test
    fun `timeout returns a snapshot of the most accurate fix`() = runBlocking<Unit> {
        val best = reading(20f).apply {
            location = Coordinate(2.0, 3.0)
            altitude = 123f
        }
        assertFalse(module.update(previous, best))
        // The pipeline reuses its candidate, so retaining the reference is insufficient.
        best.location = Coordinate(4.0, 5.0)
        best.horizontalAccuracy = 100f
        best.eventTimeElapsedNanos = best.eventTimeElapsedNanos + secondsToNanos(1)
        nowMillis = accuracyWait
        assertTrue(module.update(previous, best))
        assertEquals(Coordinate(2.0, 3.0), best.location)
        assertEquals(20f, best.horizontalAccuracy)
        assertEquals(123f, best.altitude)
        assertEquals(secondsToNanos(1), best.eventTimeElapsedNanos)
        assertEquals(0L, previous.eventTimeElapsedNanos)

        // Until a fix lands the filter stands aside instead of re-offering the selected one.
        val retry = reading(80f).apply { eventTimeElapsedNanos = secondsToNanos(3) }
        assertTrue(module.update(previous, retry))
        assertEquals(secondsToNanos(3), retry.eventTimeElapsedNanos)
        assertEquals(Coordinate(1.0, 1.0), retry.location)

        best.copyInto(previous)
        val next = reading(90f)
        assertFalse(module.update(previous, next))
        nowMillis += accuracyWait
        assertTrue(module.update(previous, next))
        assertEquals(90f, next.horizontalAccuracy)
    }

    @Test
    fun `retains best fix for five seconds and drops older candidates`() = runBlocking<Unit> {
        val best = { reading(20f).apply { location = Coordinate(2.0, 3.0) } }
        val arrival = { seconds: Long ->
            reading(80f).apply {
                location = Coordinate(4.0, 5.0)
                eventTimeElapsedNanos = secondsToNanos(seconds)
            }
        }

        assertFalse(module.update(previous, best()))
        val recent = arrival(6)
        nowMillis = accuracyWait
        assertTrue(module.update(previous, recent))
        assertEquals(Coordinate(2.0, 3.0), recent.location)
        assertEquals(20f, recent.horizontalAccuracy)

        module.update(previous, reading(5f))
        assertFalse(module.update(previous, best()))
        val stale = arrival(7)
        nowMillis += accuracyWait
        assertTrue(module.update(previous, stale))
        assertEquals(Coordinate(4.0, 5.0), stale.location)
        assertEquals(80f, stale.horizontalAccuracy)
    }

    @Test
    fun `awaiting acceptance leaves later readings alone`() = runBlocking<Unit> {
        assertFalse(module.update(previous, reading(20f).apply { location = Coordinate(2.0, 3.0) }))

        val stale = reading(80f).apply {
            location = Coordinate(4.0, 5.0)
            eventTimeElapsedNanos = secondsToNanos(7)
        }
        nowMillis = accuracyWait
        assertTrue(module.update(previous, stale))
        assertEquals(Coordinate(4.0, 5.0), stale.location)

        // The chosen fix reaches the pipeline once; later readings pass through as themselves.
        val retry = reading(90f).apply {
            location = Coordinate(6.0, 7.0)
            eventTimeElapsedNanos = secondsToNanos(8)
        }
        assertTrue(module.update(previous, retry))
        assertEquals(Coordinate(6.0, 7.0), retry.location)
        assertEquals(90f, retry.horizontalAccuracy)
    }

    @Test
    fun `includes the timeout arrival and prefers the latest equally accurate fix`() = runBlocking<Unit> {
        assertFalse(module.update(previous, reading(100f)))
        nowMillis = 2_000L
        assertFalse(module.update(previous, reading(30f)))
        val latest = reading(30f).apply { eventTimeElapsedNanos = secondsToNanos(3) }
        nowMillis = accuracyWait
        assertTrue(module.update(previous, latest))
        assertEquals(30f, latest.horizontalAccuracy)
        assertEquals(secondsToNanos(3), latest.eventTimeElapsedNanos)
    }

    @Test
    fun `resets discard the retained candidate`() = runBlocking<Unit> {
        val resets: List<suspend () -> Unit> = listOf(
            { module.stop(previous); module.start(previous) },
            { module.update(previous, reading(5f)) },
            { module.update(previous, reading(null)) },
            {
                whenever(prefs.accuracyFilter).thenReturn(GPSAccuracyFilter.None)
                module.update(previous, reading(100f))
                whenever(prefs.accuracyFilter).thenReturn(configuredFilter)
            }
        )
        for (reset in resets) {
            module.update(previous, reading(5f))
            module.start(previous)
            assertFalse(module.update(previous, reading(20f)))
            reset()
            assertFalse(module.update(previous, reading(80f)))
            nowMillis += accuracyWait
            val fallback = reading(100f)
            assertTrue(module.update(previous, fallback))
            assertEquals(80f, fallback.horizontalAccuracy)
        }
    }

    @Test
    fun `cached fixes do not start the accuracy wait`() = runBlocking<Unit> {
        previous.eventTimeElapsedNanos = secondsToNanos(10)
        val older = reading(100f).apply { eventTimeElapsedNanos = previous.eventTimeElapsedNanos - secondsToNanos(1) }
        val cached = reading(100f).apply { eventTimeElapsedNanos = previous.eventTimeElapsedNanos }
        assertTrue(module.update(previous, older))
        nowMillis = 5_000L
        assertTrue(module.update(previous, cached))
        nowMillis = 60_000L
        assertTrue(module.update(previous, cached))

        val fresh = reading(100f)
        assertFalse(module.update(previous, fresh))
        nowMillis = 60_000L + accuracyWait - 1
        assertFalse(module.update(previous, fresh))
        nowMillis = 60_000L + accuracyWait
        assertTrue(module.update(previous, fresh))
    }

    @Test
    fun `fallback stays open until the pipeline accepts the first allowed fix or newer`() = runBlocking<Unit> {
        previous.eventTimeElapsedNanos = 0L
        val first = reading(100f).apply { eventTimeElapsedNanos = secondsToNanos(1) }
        assertFalse(module.update(previous, first))
        nowMillis = accuracyWait
        assertTrue(module.update(previous, first))
        val newer = reading(100f).apply { eventTimeElapsedNanos = secondsToNanos(2) }
        nowMillis += 1_000L
        assertTrue(module.update(previous, newer))
        assertEquals(secondsToNanos(2), newer.eventTimeElapsedNanos)
        previous.eventTimeElapsedNanos = first.eventTimeElapsedNanos
        newer.eventTimeElapsedNanos = first.eventTimeElapsedNanos + secondsToNanos(1)
        assertFalse(module.update(previous, newer))
        nowMillis += accuracyWait
        assertTrue(module.update(previous, newer))
        previous.eventTimeElapsedNanos = newer.eventTimeElapsedNanos + secondsToNanos(1)
        assertTrue(module.update(previous, newer))
    }

    @Test
    fun `lifecycle preserves pending fallback until accepted`() = runBlocking<Unit> {
        previous.eventTimeElapsedNanos = 0L
        val candidate = reading(100f).apply { eventTimeElapsedNanos = secondsToNanos(1) }
        assertFalse(module.update(previous, candidate))
        nowMillis = accuracyWait
        assertTrue(module.update(previous, candidate))
        module.stop(previous)
        module.start(previous)
        nowMillis += accuracyWait
        assertTrue(module.update(previous, candidate))
        candidate.copyInto(previous)
        module.stop(previous)
        module.start(previous)
        assertFalse(module.update(previous, reading(100f)))
    }

    @Test
    fun `accepts inaccurate readings while timed out`() = runBlocking<Unit> {
        val timedOut = ModularGPSData(eventTimeElapsedNanos = 0L, isTimedOut = true)
        assertTrue(module.update(timedOut, reading(100f)))
        assertFalse(module.update(previous, reading(100f)))
    }

    @Test
    fun `accepts every reading when no accuracy is required`() = runBlocking<Unit> {
        whenever(prefs.accuracyFilter).thenReturn(GPSAccuracyFilter.None)
        repeat(10) {
            assertTrue(module.update(previous, reading(1000f)))
        }
    }

    @Test
    fun `accepts readings meeting the requirement`() = runBlocking<Unit> {
        assertTrue(module.update(previous, reading(16f)))
        assertTrue(module.update(previous, reading(1f)))
    }

    @Test
    fun `accepts readings with an unusable accuracy`() = runBlocking<Unit> {
        assertTrue(module.update(previous, reading(null)))
        assertTrue(module.update(previous, reading(0f)))
        assertTrue(module.update(previous, reading(-1f)))
    }

    @Test
    fun `accepts after its wait regardless of callback count`() = runBlocking<Unit> {
        val candidate = reading(17f)
        assertFalse(module.update(previous, candidate))
        nowMillis = accuracyWait - 1
        repeat(100) {
            assertFalse(module.update(previous, candidate))
        }
        nowMillis = accuracyWait
        assertTrue(module.update(previous, candidate))

        // Only pipeline acceptance starts a fresh wait.
        candidate.copyInto(previous)
        assertFalse(module.update(previous, reading(17f)))
        nowMillis = 2 * accuracyWait - 1
        assertFalse(module.update(previous, reading(17f)))
        nowMillis = 2 * accuracyWait
        assertTrue(module.update(previous, reading(17f)))
    }

    @Test
    fun `accurate reading resets the wait`() = runBlocking<Unit> {
        val resetAt = accuracyWait / 2
        assertFalse(module.update(previous, reading(17f)))
        nowMillis = resetAt
        assertTrue(module.update(previous, reading(5f)))
        assertFalse(module.update(previous, reading(17f)))
        // The original deadline passes without an acceptance because the wait restarted.
        nowMillis = accuracyWait
        assertFalse(module.update(previous, reading(17f)))
        nowMillis = resetAt + accuracyWait
        assertTrue(module.update(previous, reading(17f)))
    }

    @Test
    fun `stopped time does not count toward the wait`() = runBlocking<Unit> {
        module.start(previous)
        assertFalse(module.update(previous, reading(100f)))
        nowMillis = accuracyWait / 2
        module.stop(previous)
        nowMillis = 60_000L
        module.start(previous)
        assertFalse(module.update(previous, reading(100f)))
        nowMillis = 60_000L + accuracyWait / 2 - 1
        assertFalse(module.update(previous, reading(100f)))
        nowMillis++
        assertTrue(module.update(previous, reading(100f)))
    }

    @Test
    fun `single reading sessions accumulate active rejection time`() = runBlocking<Unit> {
        val sessionWait = accuracyWait / 2
        repeat(2) {
            module.start(previous)
            assertFalse(module.update(previous, reading(20f)))
            nowMillis += sessionWait
            module.stop(previous)
            nowMillis += 60_000L
        }

        module.start(previous)
        val fallback = reading(100f)
        assertTrue(module.update(previous, fallback))
        // A retained candidate from an earlier session must not replace this fix.
        assertEquals(100f, fallback.horizontalAccuracy)
        fallback.copyInto(previous)
        module.stop(previous)

        nowMillis += 60_000L
        module.start(previous)
        assertFalse(module.update(previous, reading(100f)))
        nowMillis += accuracyWait - 1
        assertFalse(module.update(previous, reading(100f)))
        nowMillis++
        assertTrue(module.update(previous, reading(100f)))
    }

    @Test
    fun `unknown accuracy resets the wait`() = runBlocking<Unit> {
        val resetAt = accuracyWait / 2
        assertFalse(module.update(previous, reading(100f)))
        nowMillis = resetAt
        assertTrue(module.update(previous, reading(null)))
        assertFalse(module.update(previous, reading(100f)))
        nowMillis = accuracyWait
        assertFalse(module.update(previous, reading(100f)))
        nowMillis = resetAt + accuracyWait
        assertTrue(module.update(previous, reading(100f)))
    }

    @Test
    fun `disabling accuracy filter resets the wait`() = runBlocking<Unit> {
        val resetAt = accuracyWait / 2
        assertFalse(module.update(previous, reading(100f)))
        nowMillis = resetAt
        whenever(prefs.accuracyFilter).thenReturn(GPSAccuracyFilter.None)
        assertTrue(module.update(previous, reading(100f)))
        whenever(prefs.accuracyFilter).thenReturn(configuredFilter)
        assertFalse(module.update(previous, reading(100f)))
        nowMillis = accuracyWait
        assertFalse(module.update(previous, reading(100f)))
        nowMillis = resetAt + accuracyWait
        assertTrue(module.update(previous, reading(100f)))
    }

    @Test
    fun `does not modify either reading`() = runBlocking<Unit> {
        val candidate = reading(17f)
        assertFalse(module.update(previous, candidate))
        assertTrue(previous.horizontalAccuracy == null)
        assertTrue(candidate.horizontalAccuracy == 17f)
        assertTrue(previous.location == Coordinate(0.5, 0.5))
    }
}
