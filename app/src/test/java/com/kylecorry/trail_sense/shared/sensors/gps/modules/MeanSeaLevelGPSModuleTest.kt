package com.kylecorry.trail_sense.shared.sensors.gps.modules

import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.shared.GeoidService
import com.kylecorry.trail_sense.shared.sensors.gps.ModularGPSData
import java.time.Instant
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.Timeout

class MeanSeaLevelGPSModuleTest {
    private val lookups = mutableListOf<Coordinate>()
    private val module = MeanSeaLevelGPSModule(
        geoidService = object : GeoidService {
            override suspend fun getGeoid(location: Coordinate): Float {
                lookups.add(location)
                return 25f
            }

            override fun isSameGeoid(location1: Coordinate, location2: Coordinate): Boolean {
                return true
            }
        }
    )
    private val previous = ModularGPSData(altitude = 50f, eventTime = Instant.EPOCH)

    private fun reading() = ModularGPSData(
        location = Coordinate(42.0, -72.0),
        altitude = 100f,
        hasAltitude = true,
        eventTime = Instant.EPOCH.plusSeconds(1),
        eventTimeElapsedNanos = 1_000_000_000
    )

    @Test
    @Timeout(5)
    fun `awaits geoid for new cell before applying altitude`() = runBlocking<Unit> {
        val requested = kotlinx.coroutines.CompletableDeferred<Unit>()
        val offset = kotlinx.coroutines.CompletableDeferred<Float>()
        val module = MeanSeaLevelGPSModule(object : GeoidService {
            override suspend fun getGeoid(location: Coordinate): Float {
                if (location.longitude == -72.0) return 25f
                requested.complete(Unit)
                return offset.await()
            }

            override fun isSameGeoid(location1: Coordinate, location2: Coordinate) =
                location1 == location2
        })
        module.update(previous, reading())
        val candidate = reading().apply { location = Coordinate(42.0, -73.0) }
        val update = async {
            module.update(previous, candidate)
        }
        requested.await()
        assertFalse(update.isCompleted)
        assertEquals(100f, candidate.altitude)
        offset.complete(40f)
        assertTrue(update.await())
        assertEquals(60f, candidate.altitude)
    }

    @Test
    fun `corrects altitude using geoid without changing previous reading`() = runBlocking<Unit> {
        val candidate = reading()
        assertTrue(module.update(previous, candidate))
        assertEquals(75f, candidate.altitude)
        assertEquals(50f, previous.altitude)
        assertEquals(listOf(candidate.location), lookups)
    }

    @Test
    fun `reuses geoid within same cell`() = runBlocking<Unit> {
        module.update(previous, reading())
        val candidate = reading().apply { location = Coordinate(42.00001, -72.0) }
        module.update(previous, candidate)
        assertEquals(75f, candidate.altitude)
        assertEquals(1, lookups.size)
    }

    @Test
    fun `does not correct the altitude of a repeated fix`() = runBlocking<Unit> {
        val candidate = reading().apply { eventTimeElapsedNanos = previous.eventTimeElapsedNanos }
        assertTrue(module.update(previous, candidate))
        assertEquals(100f, candidate.altitude)
        assertTrue(lookups.isEmpty())
    }

    @Test
    fun `does not correct a missing altitude`() = runBlocking<Unit> {
        val candidate = reading().apply {
            altitude = 0f
            hasAltitude = false
        }
        assertTrue(module.update(previous, candidate))
        assertEquals(0f, candidate.altitude)
        assertFalse(candidate.hasAltitude)
        assertTrue(lookups.isEmpty())
    }
}
