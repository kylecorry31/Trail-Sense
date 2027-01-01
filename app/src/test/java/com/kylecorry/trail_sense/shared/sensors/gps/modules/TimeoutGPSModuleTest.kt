package com.kylecorry.trail_sense.shared.sensors.gps.modules

import com.kylecorry.andromeda.core.time.TimeProvider
import com.kylecorry.luna.time.ITimer
import com.kylecorry.trail_sense.shared.sensors.SensorService
import com.kylecorry.trail_sense.shared.sensors.gps.ModularGPSData
import java.time.Instant
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.times
import org.mockito.kotlin.verify

class TimeoutGPSModuleTest {
    private val timeProvider = object : TimeProvider {
        override fun elapsedRealtime() = 0L
        override fun currentTimeMillis() = 0L
    }
    private val timer = mock<ITimer>()
    private lateinit var fireTimeout: suspend () -> Unit
    private val data = ModularGPSData(eventTime = Instant.EPOCH)
    private val notifications = mutableListOf<Boolean>()
    private val module: TimeoutGPSModule = TimeoutGPSModule(
        onTimeout = { acceptTimeout ->
            if (acceptTimeout()) {
                data.isTimedOut = true
                notifications.add(timedOut())
            }
        },
        logger = mock(),
        timerFactory = { fireTimeout = it; timer },
        timeProvider = timeProvider
    )

    private fun timedOut() = data.isTimedOut

    private suspend fun accept(candidate: ModularGPSData): Boolean {
        val accepted = module.update(data, candidate)
        if (accepted) {
            candidate.copyInto(data)
        }
        return accepted
    }

    @Test
    fun `start schedules timeout and stop ignores pending callback`() = runBlocking<Unit> {
        module.start(data)
        verify(timer).once(SensorService.GPS_READ_TIMEOUT)
        module.stop(data)
        verify(timer).stop()
        fireTimeout()
        assertTrue(notifications.isEmpty())
    }

    @Test
    fun `timeout leaves state change to the callback`() = runBlocking<Unit> {
        var accepted = false
        val timeoutModule = TimeoutGPSModule(
            onTimeout = { acceptTimeout -> accepted = acceptTimeout() },
            logger = mock(),
            timerFactory = { fireTimeout = it; timer },
            timeProvider = timeProvider
        )
        timeoutModule.start(data)
        fireTimeout()
        assertTrue(accepted)
        assertFalse(data.isTimedOut)
        timeoutModule.stop(data)
    }

    @Test
    fun `marks timed out before notifying without rearming`() = runBlocking<Unit> {
        module.start(data)
        fireTimeout()
        assertTrue(data.isTimedOut)
        assertEquals(listOf(true), notifications)
        verify(timer).once(SensorService.GPS_READ_TIMEOUT)
    }

    @Test
    fun `accepted update clears timeout and reschedules while started`() = runBlocking<Unit> {
        module.start(data)
        fireTimeout()
        assertTrue(accept(ModularGPSData(eventTimeElapsedNanos = 1L)))
        assertFalse(data.isTimedOut)
        verify(timer, times(2)).once(SensorService.GPS_READ_TIMEOUT)
        assertEquals(1, notifications.size)
    }

    @Test
    fun `updates while stopped do not schedule timer`() = runBlocking<Unit> {
        assertTrue(accept(ModularGPSData()))
        assertFalse(data.isTimedOut)
        verify(timer, never()).once(SensorService.GPS_READ_TIMEOUT)
    }

    @Test
    fun `secondary updates do not postpone timeout or clear timed out state`() = runBlocking<Unit> {
        module.start(data)
        val duplicate = ModularGPSData(eventTimeElapsedNanos = data.eventTimeElapsedNanos)
        repeat(20) {
            assertTrue(accept(duplicate))
        }
        verify(timer).once(SensorService.GPS_READ_TIMEOUT)

        fireTimeout()
        assertTrue(data.isTimedOut)
        assertTrue(accept(duplicate))
        assertTrue(data.isTimedOut)
        verify(timer).once(SensorService.GPS_READ_TIMEOUT)

        accept(ModularGPSData(eventTimeElapsedNanos = data.eventTimeElapsedNanos + 1_000_000_000))
        assertFalse(data.isTimedOut)
        verify(timer, times(2)).once(SensorService.GPS_READ_TIMEOUT)
    }

    @Test
    fun `callbacks from before restart cannot timeout the new session`() = runBlocking<Unit> {
        module.start(data)
        val oldTimeout = fireTimeout
        module.stop(data)
        module.start(data)
        oldTimeout()
        assertFalse(data.isTimedOut)
        assertTrue(notifications.isEmpty())
        fireTimeout()
        assertTrue(data.isTimedOut)
    }

    @Test
    fun `superseded callback cannot expire a new fix`() = runBlocking<Unit> {
        module.start(data)
        val oldTimeout = fireTimeout
        assertTrue(accept(ModularGPSData(eventTimeElapsedNanos = 1_000_000_000)))
        oldTimeout()
        assertFalse(data.isTimedOut)
        assertTrue(notifications.isEmpty())
        fireTimeout()
        assertTrue(data.isTimedOut)
        assertEquals(listOf(true), notifications)
    }

    @Test
    fun `timeout can only be accepted once`() = runBlocking<Unit> {
        module.start(data)
        repeat(3) { fireTimeout() }
        assertEquals(listOf(true), notifications)
        verify(timer).once(SensorService.GPS_READ_TIMEOUT)
    }

    @Test
    fun `restart schedules timeout again and clears timed out state`() = runBlocking<Unit> {
        module.start(data)
        fireTimeout()
        module.stop(data)
        assertTrue(data.isTimedOut)
        module.start(data)
        assertFalse(data.isTimedOut)
        verify(timer, times(2)).once(SensorService.GPS_READ_TIMEOUT)
        fireTimeout()
        assertTrue(data.isTimedOut)
    }
}
