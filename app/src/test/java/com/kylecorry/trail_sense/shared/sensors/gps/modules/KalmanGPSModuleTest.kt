package com.kylecorry.trail_sense.shared.sensors.gps.modules

import com.kylecorry.sol.units.Bearing
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.sol.units.Distance
import com.kylecorry.sol.units.DistanceUnits
import com.kylecorry.sol.units.Speed
import com.kylecorry.sol.units.TimeUnits
import com.kylecorry.trail_sense.settings.infrastructure.IGPSPreferences
import com.kylecorry.trail_sense.shared.sensors.gps.ModularGPSData
import com.kylecorry.trail_sense.shared.sensors.gps.SpeedSource
import java.time.Instant
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import org.junit.jupiter.params.provider.CsvSource
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

class KalmanGPSModuleTest {
    @Test
    fun `horizontal confidence radius is converted to per axis variance`() = runBlocking<Unit> {
        val first = reading(1)
        module.update(previous, first)
        // A 10 m circle contains 68% of a 2D Gaussian with sigma about 6.624 m.
        val variance = 100.0 / (-2 * kotlin.math.ln(0.32))
        assertEquals(variance, first.kalmanState!!.covariance[0][0].toDouble(), 0.0001)
        assertEquals(variance, first.kalmanState!!.covariance[1][1].toDouble(), 0.0001)
        assertEquals(10f, first.horizontalAccuracy)

        val next = reading(2)
        module.update(first, next)
        val predictedVariance = variance + 9.0 + 0.05 / 3
        val expectedVariance = 1 / (1 / predictedVariance + 1 / variance)
        assertEquals(expectedVariance, next.kalmanState!!.covariance[0][0].toDouble(), 0.0001)
        assertEquals(expectedVariance, next.kalmanState!!.covariance[1][1].toDouble(), 0.0001)
        assertEquals(10f, next.horizontalAccuracy)
    }

    @ParameterizedTest
    @CsvSource("50,1", "100,1", "50,5", "100,5", "50,15", "100,15")
    fun `follows hiking stops restarts and switchbacks`(smoothing: Int, interval: Long) = runBlocking<Unit> {
        whenever(prefs.smoothing).thenReturn(smoothing)
        val origin = Coordinate(1.0, 1.0)
        for (withVelocity in listOf(false, true)) {
            val filter = KalmanGPSModule(prefs, mock())
            var last = previous
            for (seconds in 0L..240L step interval) {
                val east = when {
                    seconds <= 60 -> seconds * 1.4f
                    seconds <= 90 -> 84f
                    seconds <= 150 -> 84f - (seconds - 90) * 1.4f
                    else -> 0f
                }
                val north = if (seconds > 150) (seconds - 150) * 1.4f else 0f
                val truth = origin.plus(Distance.meters(east), Bearing.from(90f))
                    .plus(Distance.meters(north), Bearing.from(0f))
                val next = reading(seconds + 1).apply {
                    location = truth
                    horizontalAccuracy = 20f
                    if (withVelocity) {
                        speed = Speed.from(if (seconds in 60L..89L) 0f else 1.4f,
                            DistanceUnits.Meters, TimeUnits.Seconds)
                        rawBearing = when {
                            seconds < 90 -> 90f
                            seconds < 150 -> 270f
                            else -> 0f
                        }
                        speedAccuracy = 0.3f
                        bearingAccuracy = 15f
                    }
                }
                filter.update(last, next)
                assertTrue(truth.distanceTo(next.location) < 10f,
                    "time: $seconds, velocity: $withVelocity, error: ${truth.distanceTo(next.location)}")
                last = next
            }
        }
    }

    private val prefs = mock<IGPSPreferences> {
        on { smoothing }.thenReturn(100)
    }
    private val module = KalmanGPSModule(prefs, mock())
    private val previous = ModularGPSData(eventTime = Instant.EPOCH)

    private fun reading(seconds: Long, longitude: Double = 1.0) = ModularGPSData(
        location = Coordinate(1.0, longitude),
        eventTime = Instant.EPOCH.plusSeconds(seconds),
        horizontalAccuracy = 10f,
        eventTimeElapsedNanos = seconds * 1_000_000_000
    ).apply { speedSource = SpeedSource.Provider }

    @Test
    fun `zero smoothing bypasses and clears filter state`() = runBlocking<Unit> {
        val first = reading(1)
        module.update(previous, first)
        whenever(prefs.smoothing).thenReturn(0)
        val raw = reading(2, 1.001).apply { kalmanState = first.kalmanState }
        module.update(first, raw)
        assertEquals(Coordinate(1.0, 1.001), raw.location)
        assertEquals(10f, raw.horizontalAccuracy)
        assertNull(raw.kalmanState)

        whenever(prefs.smoothing).thenReturn(100)
        val next = reading(3, 1.002)
        module.update(raw, next)
        val expected = reading(3, 1.002)
        KalmanGPSModule(prefs, mock()).update(raw, expected)
        assertEquals(expected.kalmanState, next.kalmanState)
    }

    @Test
    fun `increasing smoothing reduces response to position jump`() = runBlocking<Unit> {
        var previousError = 0f
        for (smoothing in listOf(1, 5, 10, 20, 25, 50, 75, 100)) {
            whenever(prefs.smoothing).thenReturn(smoothing)
            val filter = KalmanGPSModule(prefs, mock())
            var first = reading(1)
            filter.update(previous, first)
            // Let covariance settle so differences between high smoothing levels
            // are distinguishable from the initial measurement uncertainty.
            repeat(60) { index ->
                val stationary = reading(index + 2L)
                filter.update(first, stationary)
                first = stationary
            }
            val next = reading(62, 1.001)
            val measured = next.location
            filter.update(first, next)
            val error = measured.distanceTo(next.location)
            assertTrue(error > previousError, "smoothing: $smoothing")
            if (smoothing == 1) {
                assertTrue(error < measured.distanceTo(first.location) * 0.1f, "Near-zero error: $error")
            }
            if (smoothing == 100) assertTrue(error > 40f)
            previousError = error
        }
    }

    @Test
    fun `only provider speed contributes velocity`() = runBlocking<Unit> {
        suspend fun run(source: SpeedSource, withBearing: Boolean): ModularGPSData {
            val filter = KalmanGPSModule(prefs, mock())
            val first = reading(1).apply { speedSource = SpeedSource.Unknown }
            filter.update(previous, first)
            return reading(2).apply {
                speed = Speed.from(20f, DistanceUnits.Meters, TimeUnits.Seconds)
                speedSource = source
                rawBearing = if (withBearing) 90f else null
                speedAccuracy = 0.1f
                filter.update(first, this)
            }
        }
        val positionOnly = run(SpeedSource.Provider, false)
        for (source in listOf(SpeedSource.Unknown, SpeedSource.PositionDerived)) {
            val result = run(source, true)
            assertEquals(positionOnly.kalmanState, result.kalmanState)
            assertEquals(20f, result.speed.value)
        }
        assertNotEquals(positionOnly.kalmanState, run(SpeedSource.Provider, true).kalmanState)
    }

    @Test
    fun `invalid speed initializes like missing velocity`() = runBlocking<Unit> {
        for (speed in listOf(-1f, Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY)) {
            val invalid = reading(1).apply {
                this.speed = Speed.from(speed, DistanceUnits.Meters, TimeUnits.Seconds)
                rawBearing = 90f
                speedAccuracy = 0.1f
            }
            val expected = reading(1)
            KalmanGPSModule(prefs, mock()).update(previous, expected)
            KalmanGPSModule(prefs, mock()).update(previous, invalid)
            assertEquals(expected.kalmanState, invalid.kalmanState, "speed: $speed")
        }
    }

    @Test
    fun `invalid speed corrects like missing velocity`() = runBlocking<Unit> {
        suspend fun correct(speed: Float, bearing: Float?): ModularGPSData {
            val filter = KalmanGPSModule(prefs, mock())
            val first = reading(1).apply {
                this.speed = Speed.from(10f, DistanceUnits.Meters, TimeUnits.Seconds)
                rawBearing = 90f
                speedAccuracy = 0.1f
            }
            filter.update(previous, first)
            return reading(2).apply {
                this.speed = Speed.from(speed, DistanceUnits.Meters, TimeUnits.Seconds)
                rawBearing = bearing
                speedAccuracy = 0.1f
                filter.update(first, this)
            }
        }

        val expected = correct(0f, null)
        for (speed in listOf(-1f, Float.NaN, Float.POSITIVE_INFINITY, Float.NEGATIVE_INFINITY)) {
            val invalid = correct(speed, 90f)
            assertEquals(expected.location, invalid.location, "speed: $speed")
            assertEquals(expected.kalmanState, invalid.kalmanState, "speed: $speed")
        }
        // A valid zero speed must still be assimilated as a stationary measurement.
        assertNotEquals(expected.kalmanState, correct(0f, 90f).kalmanState)
    }

    @Test
    fun `predicts using cached velocity in each direction`() = runBlocking<Unit> {
        for (direction in listOf(0f, 90f, 180f, 270f)) {
            val filter = KalmanGPSModule(prefs, mock())
            val cached = reading(1).apply {
                rawBearing = direction
                speed = Speed.from(10f, DistanceUnits.Meters, TimeUnits.Seconds)
            }
            val expected = cached.location.plus(Distance.meters(20f), Bearing.from(direction))
            val next = reading(3).apply { location = expected }
            filter.update(cached, next)
            assertTrue(next.location.distanceTo(expected) < 1f)
        }
    }

    @Test
    fun `missing bearing does not assume northward motion`() = runBlocking<Unit> {
        val cached = reading(1).apply {
            speed = Speed.from(10f, DistanceUnits.Meters, TimeUnits.Seconds)
        }
        val next = reading(2)
        module.update(cached, next)
        assertEquals(cached.location, next.location)
    }

    @Test
    fun `new velocity is used for following fix`() = runBlocking<Unit> {
        val first = reading(1).apply {
            bearing = Bearing.from(90f)
            speed = Speed.from(10f, DistanceUnits.Meters, TimeUnits.Seconds)
        }
        module.update(previous, first)
        val second = reading(2).apply {
            location = first.location.plus(Distance.meters(10f), Bearing.from(90f))
        }
        module.update(first, second)
        val third = reading(3).apply { location = second.location }
        module.update(second, third)
        assertTrue(third.location.distanceTo(second.location) < 10f)
    }

    @Test
    fun `initializes from cached previous reading`() = runBlocking<Unit> {
        val cached = reading(1)
        val next = reading(2, 1.001)
        module.update(cached, next)

        val continuous = KalmanGPSModule(prefs, mock())
        continuous.update(previous, reading(1))
        val expected = reading(2, 1.001)
        continuous.update(previous, expected)
        assertEquals(expected.location, next.location)
        assertEquals(expected.horizontalAccuracy, next.horizontalAccuracy)
        assertEquals(Coordinate(1.0, 1.0), cached.location)
        assertEquals(10f, cached.horizontalAccuracy)
    }

    @Test
    fun `cached fix is not filtered again`() = runBlocking<Unit> {
        val cached = reading(1)
        val duplicate = reading(1, 1.001).apply { eventTime = eventTime.plusNanos(123456) }
        module.update(cached, duplicate)
        assertEquals(cached.location, duplicate.location)
        assertEquals(cached.horizontalAccuracy, duplicate.horizontalAccuracy)
    }

    @Test
    fun `resynchronizes with newer reading from another instance`() = runBlocking<Unit> {
        module.update(previous, reading(1))
        val other = KalmanGPSModule(prefs, mock())
        val cached = reading(2, 1.001)
        other.update(previous, cached)
        val newerCached = reading(3, 1.002)
        other.update(cached, newerCached)

        val next = reading(4, 1.003)
        val expected = reading(4, 1.003)
        KalmanGPSModule(prefs, mock()).update(newerCached, expected)
        module.update(newerCached, next)

        // Restore the internal covariance independently of the reported accuracy.
        assertEquals(expected.location, next.location)
        // Both instances preserve the reported measurement accuracy.
        assertEquals(expected.horizontalAccuracy!!, next.horizontalAccuracy!!, 0.00001f)
    }

    @Test
    fun `restored newer fix is not filtered again`() = runBlocking<Unit> {
        module.update(previous, reading(1))
        val cached = reading(3, 1.002).apply { horizontalAccuracy = 4f }
        val duplicate = reading(3, 1.003).apply { eventTime = eventTime.plusNanos(123456) }
        module.update(cached, duplicate)
        assertEquals(cached.location, duplicate.location)
        assertEquals(cached.horizontalAccuracy, duplicate.horizontalAccuracy)
    }

    @Test
    fun `ignores previous reading from the future`() = runBlocking<Unit> {
        val next = reading(1)
        assertTrue(module.update(reading(2, 1.001), next))
        assertEquals(Coordinate(1.0, 1.0), next.location)
        assertEquals(10f, next.horizontalAccuracy)
    }

    @Test
    fun `smooths position and retains state across restarts`() = runBlocking<Unit> {
        module.update(previous, reading(1))
        module.stop(previous)
        module.start(previous)
        val next = reading(2, 1.001)
        assertTrue(module.update(previous, next))
        assertTrue(next.location.longitude > 1.0 && next.location.longitude < 1.001)
        assertEquals(10f, next.horizontalAccuracy)
        assertEquals(Coordinate.zero, previous.location)
    }

    @Test
    fun `duplicate fix reuses estimate without reducing uncertainty`() = runBlocking<Unit> {
        module.update(previous, reading(1))
        val next = reading(2, 1.001)
        module.update(previous, next)
        repeat(10) {
            val duplicate = reading(2, 1.001)
            module.update(previous, duplicate)
            assertEquals(next.location, duplicate.location)
            assertEquals(next.horizontalAccuracy, duplicate.horizontalAccuracy)
            assertEquals(next.kalmanState, duplicate.kalmanState)
        }
    }

    @Test
    fun `identical coordinates with new fix time are new measurements`() = runBlocking<Unit> {
        val first = reading(1)
        module.update(previous, first)
        val next = reading(2)
        module.update(first, next)
        assertEquals(first.location, next.location)
        assertEquals(10f, next.horizontalAccuracy)
        assertTrue(next.kalmanState!!.covariance[0][0] < first.kalmanState!!.covariance[0][0])
        assertTrue(next.kalmanState!!.covariance[1][1] < first.kalmanState!!.covariance[1][1])
    }

    @Test
    fun `resets for older fixes`() = runBlocking<Unit> {
        module.update(previous, reading(2))
        val next = reading(1, 1.001)
        assertTrue(module.update(previous, next))
        assertEquals(Coordinate(1.0, 1.001), next.location)
        assertEquals(10f, next.horizontalAccuracy)
        val duplicate = reading(1, 1.001)
        module.update(previous, duplicate)
        assertEquals(next.location, duplicate.location)
        assertEquals(next.horizontalAccuracy, duplicate.horizontalAccuracy)
    }

    @Test
    fun `resets when new time precedes previous data`() = runBlocking<Unit> {
        module.update(previous, reading(1))
        val next = reading(2, 1.001)
        module.update(reading(3), next)
        assertEquals(Coordinate(1.0, 1.001), next.location)
        assertEquals(10f, next.horizontalAccuracy)
    }

    @Test
    fun `republished fix reports the accepted reading while running ahead of it`() =
        runBlocking<Unit> {
            val accepted = acceptFirstFix(module)
            // Absorbed, then rejected downstream, so the accepted reading stays behind the filter.
            val absorbed = reading(2, 1.001)
            module.update(accepted, absorbed)

            val republished = reading(1, 1.5)
            assertTrue(module.update(accepted, republished))
            assertEquals(accepted.location, republished.location)
            assertEquals(accepted.horizontalAccuracy, republished.horizontalAccuracy)
            assertEquals(accepted.kalmanState, republished.kalmanState)
            assertNotEquals(absorbed.location, republished.location)
        }

    @Test
    fun `republished fix leaves the filter running ahead unchanged`() = runBlocking<Unit> {
        suspend fun advance(module: KalmanGPSModule, republish: Boolean): ModularGPSData {
            val accepted = acceptFirstFix(module)
            // Absorbed, then rejected downstream, so the accepted reading stays behind the filter.
            module.update(accepted, reading(2, 1.001))
            if (republish) {
                module.update(accepted, reading(1, 1.5))
            }
            return reading(3, 1.002).also { module.update(accepted, it) }
        }

        val withRepublish = advance(KalmanGPSModule(prefs, mock()), true)
        val without = advance(KalmanGPSModule(prefs, mock()), false)
        assertEquals(without.location, withRepublish.location)
        assertEquals(without.horizontalAccuracy, withRepublish.horizontalAccuracy)
    }

    private suspend fun acceptFirstFix(module: KalmanGPSModule): ModularGPSData {
        val accepted = ModularGPSData(eventTime = Instant.EPOCH)
        val published = reading(1)
        module.update(accepted, published)
        published.copyInto(accepted)
        return accepted
    }

    @Test
    fun `predicts using elapsed time when fix time disagrees`() = runBlocking<Unit> {
        fun moving(seconds: Long) = reading(seconds).apply {
            rawBearing = 90f
            speed = Speed.from(10f, DistanceUnits.Meters, TimeUnits.Seconds)
            speedAccuracy = 0.1f
            bearingAccuracy = 1f
        }

        val first = moving(1)
        module.update(previous, first)
        // The fix time jumps forward, but only 2 seconds have elapsed
        val next = moving(3).apply {
            eventTime = eventTime.plusSeconds(60)
            location = first.location.plus(Distance.meters(20f), Bearing.from(90f))
        }
        val expected = moving(3).apply { location = next.location }
        KalmanGPSModule(prefs, mock()).also { it.update(previous, moving(1)) }.update(first, expected)
        module.update(first, next)
        assertEquals(expected.location, next.location)
        assertEquals(expected.kalmanState, next.kalmanState)
    }

    @Test
    fun `repeated fix time with new elapsed time is a new measurement`() = runBlocking<Unit> {
        module.update(previous, reading(1))
        val next = reading(1, 1.001).apply { eventTimeElapsedNanos = 2_000_000_000 }
        module.update(previous, next)
        assertTrue(next.location.longitude > 1.0 && next.location.longitude < 1.001)
    }

    @Test
    fun `uncertainty grows during long pause`() = runBlocking<Unit> {
        module.update(previous, reading(1))
        val next = reading(3601, 1.001)
        module.update(previous, next)
        assertEquals(1.001, next.location.longitude, 0.00001)
    }

    @Test
    fun `fifteen second interval still uses the previous estimate`() = runBlocking<Unit> {
        val first = reading(1)
        module.update(previous, first)
        val next = reading(16, 1.001)
        module.update(first, next)
        assertTrue(next.location.longitude > first.location.longitude)
        assertTrue(next.location.longitude < 1.001)
    }

    @Test
    fun `supports variable backtrack intervals across stops and restarts`() = runBlocking<Unit> {
        val last = reading(1).apply {
            speed = Speed.from(30f, DistanceUnits.Meters, TimeUnits.Seconds)
            rawBearing = 90f
        }
        module.update(previous, last)
        for (interval in listOf(15L, 900L, 1800L, 3600L, 86400L, 1L)) {
            module.stop(last)
            module.start(last)
            val next = reading(last.eventTime.epochSecond + interval, 1.001).apply {
                speed = last.speed
                rawBearing = last.rawBearing
            }
            val measurement = next.location
            module.update(last, next)
            // The old velocity must not drag a sparse fix far from the new measurement.
            assertTrue(next.location.distanceTo(measurement) < 20f, "interval: $interval")
            assertTrue(next.horizontalAccuracy!!.isFinite())
            val duplicate = reading(next.eventTime.epochSecond, 1.001)
            module.update(last, duplicate)
            assertEquals(next.location, duplicate.location)
            next.copyInto(last)
        }
    }

    @Test
    fun `long gap retains measurement uncertainty for following fix`() = runBlocking<Unit> {
        module.update(previous, reading(1))
        val sparse = reading(1 + 365L * 86400, 1.001)
        module.update(previous, sparse)
        val next = reading(sparse.eventTime.epochSecond + 1, 1.002)
        module.update(sparse, next)

        val fresh = KalmanGPSModule(prefs, mock())
        val expected = reading(next.eventTime.epochSecond, 1.002)
        fresh.update(sparse, expected)
        assertTrue(expected.location.distanceTo(next.location) < 0.01f)
    }

    @ParameterizedTest
    @ValueSource(ints = [50, 100])
    fun `reduces stationary noise at one hertz`(smoothing: Int) = runBlocking<Unit> {
        whenever(prefs.smoothing).thenReturn(smoothing)
        val truth = Coordinate(1.0, 1.0)
        val random = java.util.Random(42)
        var rawSquaredError = 0.0
        var filteredSquaredError = 0.0
        val last = ModularGPSData(eventTime = Instant.EPOCH)
        repeat(300) { index ->
            val next = reading(index.toLong() + 1).apply {
                location = noisyLocation(truth, random, 10f)
            }
            val rawError = truth.distanceTo(next.location).toDouble()
            module.update(last, next)
            if (index > 30) {
                rawSquaredError += rawError * rawError
                val filteredError = truth.distanceTo(next.location).toDouble()
                filteredSquaredError += filteredError * filteredError
            }
            next.copyInto(last)
        }
        assertTrue(filteredSquaredError < rawSquaredError * 0.6)
    }

    @Test
    fun `tracks driving at one hertz without accumulating lag`() = runBlocking<Unit> {
        val origin = Coordinate(1.0, 1.0)
        val last = ModularGPSData(eventTime = Instant.EPOCH)
        repeat(120) { index ->
            val truth = origin.plus(Distance.meters(index * 25f), Bearing.from(90f))
            val next = reading(index.toLong() + 1).apply {
                location = truth
                speed = Speed.from(25f, DistanceUnits.Meters, TimeUnits.Seconds)
                rawBearing = 90f
                speedAccuracy = 1f
                bearingAccuracy = 3f
            }
            module.update(last, next)
            val error = truth.distanceTo(next.location)
            assertTrue(error < 3f, "index: $index, error: $error")
            next.copyInto(last)
        }
    }

    @Test
    fun `uncertain velocity trusts position more than precise velocity`() = runBlocking<Unit> {
        suspend fun filtered(error: Float): ModularGPSData {
            val filter = KalmanGPSModule(prefs, mock())
            val first = reading(1).apply {
                speed = Speed.from(20f, DistanceUnits.Meters, TimeUnits.Seconds)
                rawBearing = 90f
                speedAccuracy = error
                bearingAccuracy = 1f
            }
            filter.update(previous, first)
            return reading(2).also { filter.update(first, it) }
        }
        assertTrue(filtered(20f).location.distanceTo(reading(2).location) <
            filtered(1f).location.distanceTo(reading(2).location))
    }

    @Test
    fun `long gap discards old motion and matches fresh filter`() = runBlocking<Unit> {
        for (gap in listOf(120L, 900L, 3600L, 86400L, 365L * 86400)) {
            val filter = KalmanGPSModule(prefs, mock())
            val first = reading(1).apply {
                speed = Speed.from(30f, DistanceUnits.Meters, TimeUnits.Seconds)
                rawBearing = 90f
                speedAccuracy = 0.1f
            }
            filter.update(previous, first)
            val sparse = reading(1 + gap, -75.0).apply { horizontalAccuracy = 250f }
            val fresh = KalmanGPSModule(prefs, mock())
            val expected = reading(1 + gap, -75.0).apply { horizontalAccuracy = 250f }
            fresh.update(previous, expected)
            filter.update(first, sparse)
            assertEquals(expected.location, sparse.location, "gap: $gap")
            assertEquals(expected.kalmanState, sparse.kalmanState, "gap: $gap")
            val next = reading(2 + gap, -74.9999)
            val expectedNext = reading(2 + gap, -74.9999)
            fresh.update(expected, expectedNext)
            filter.update(sparse, next)
            assertEquals(expectedNext.kalmanState, next.kalmanState, "gap: $gap")
        }
    }

    @ParameterizedTest
    @ValueSource(ints = [50, 100])
    fun `tracks noisy walking with irregular fix intervals`(smoothing: Int) = runBlocking<Unit> {
        whenever(prefs.smoothing).thenReturn(smoothing)
        val origin = Coordinate(1.0, 1.0)
        val random = java.util.Random(27)
        var last = previous
        var elapsed = 0.0
        var rawSquaredError = 0.0
        var filteredSquaredError = 0.0
        val intervals = listOf(0.25, 1.0, 2.0, 5.0, 15.0)
        repeat(400) { index ->
            elapsed += intervals[index % intervals.size]
            val truth = origin.plus(Distance.meters((elapsed * 1.4).toFloat()), Bearing.from(70f))
            val next = reading(index + 1L).apply {
                eventTimeElapsedNanos = (elapsed * 1_000_000_000).toLong()
                location = noisyLocation(truth, random, 10f)
                speedSource = SpeedSource.Unknown
            }
            val rawError = truth.distanceTo(next.location).toDouble()
            module.update(last, next)
            if (index > 30) {
                rawSquaredError += rawError * rawError
                val filteredError = truth.distanceTo(next.location).toDouble()
                filteredSquaredError += filteredError * filteredError
            }
            last = next
        }
        assertTrue(filteredSquaredError < rawSquaredError * 0.8,
            "filtered: $filteredSquaredError, raw: $rawSquaredError")
    }

    @ParameterizedTest
    @ValueSource(floats = [Float.MIN_VALUE, Float.MAX_VALUE, 0f, -1f, Float.NaN, Float.POSITIVE_INFINITY])
    fun `extreme position uncertainty does not poison later fixes`(accuracy: Float) = runBlocking<Unit> {
        val first = reading(1).apply { horizontalAccuracy = accuracy }
        module.update(previous, first)
        val next = reading(2, 1.0001).apply { horizontalAccuracy = accuracy }
        module.update(first, next)
        val final = reading(3, 1.0002)
        val measured = final.location
        module.update(next, final)
        assertTrue(final.location.distanceTo(measured) < 20f)
        for (fix in listOf(first, next, final)) {
            assertTrue(fix.location.latitude.isFinite())
            assertTrue(fix.location.longitude.isFinite())
            assertTrue(fix.horizontalAccuracy!! > 0f && fix.horizontalAccuracy!!.isFinite())
            val state = requireNotNull(fix.kalmanState)
            assertTrue(state.state.all { it.isFinite() })
            assertTrue(state.covariance.flatten().all { it.isFinite() })
            for (row in state.covariance.indices) {
                assertTrue(state.covariance[row][row] >= 0f)
                for (column in state.covariance.indices) {
                    assertEquals(state.covariance[row][column], state.covariance[column][row])
                }
            }
        }
    }

    @Test
    fun `overflowing velocity uncertainty is ignored during initialization and correction`() = runBlocking<Unit> {
        val expectedModule = KalmanGPSModule(prefs, mock())
        var last = previous
        var expectedLast = previous
        for (seconds in 1L..3L) {
            val next = reading(seconds).apply {
                speed = Speed.from(10f, DistanceUnits.Meters, TimeUnits.Seconds)
                rawBearing = 90f
                speedAccuracy = Float.MAX_VALUE
            }
            val expected = reading(seconds).apply { speedSource = SpeedSource.Unknown }
            module.update(last, next)
            expectedModule.update(expectedLast, expected)
            assertEquals(expected.location, next.location)
            assertEquals(expected.kalmanState, next.kalmanState)
            last = next
            expectedLast = expected
        }
    }

    @Test
    fun `handles antimeridian and invalid accuracy`() = runBlocking<Unit> {
        module.update(previous, reading(1, 179.999))
        val next = reading(2, -179.999).apply { horizontalAccuracy = Float.NaN }
        module.update(previous, next)
        assertTrue(kotlin.math.abs(next.location.longitude) > 179.99)
        assertTrue(next.horizontalAccuracy!!.isFinite())
    }

    private fun noisyLocation(truth: Coordinate, random: java.util.Random, accuracy: Float): Coordinate {
        val sigma = accuracy / kotlin.math.sqrt(-2 * kotlin.math.ln(0.32))
        val east = random.nextGaussian() * sigma
        val north = random.nextGaussian() * sigma
        return truth.plus(
            Distance.meters(kotlin.math.hypot(east, north).toFloat()),
            Bearing.from(Math.toDegrees(kotlin.math.atan2(east, north)).toFloat())
        )
    }

    @ParameterizedTest
    @CsvSource("50,1", "100,1", "50,5", "100,5", "50,15", "100,15")
    fun `reduces error on noisy hiking route with stops and reversals`(smoothing: Int, interval: Long) = runBlocking<Unit> {
        whenever(prefs.smoothing).thenReturn(smoothing)
        val origin = Coordinate(1.0, 1.0)
        var rawSquaredError = 0.0
        var filteredSquaredError = 0.0
        for (seed in listOf(17L, 42L, 91L)) {
            val random = java.util.Random(seed)
            val filter = KalmanGPSModule(prefs, mock())
            var last = previous
            for (seconds in 0L..1200L step interval) {
                val phase = seconds % 180
                val east = when {
                    phase < 60 -> phase * 1.4f
                    phase < 90 -> 84f
                    phase < 150 -> 84f - (phase - 90) * 1.4f
                    else -> 0f
                }
                val truth = origin.plus(Distance.meters(east), Bearing.from(90f))
                val next = reading(seconds + 1).apply {
                    horizontalAccuracy = 10f
                    location = noisyLocation(truth, random, 10f)
                    speedSource = SpeedSource.Unknown
                }
                val rawError = truth.distanceTo(next.location).toDouble()
                filter.update(last, next)
                if (seconds > 180) {
                    rawSquaredError += rawError * rawError
                    val error = truth.distanceTo(next.location).toDouble()
                    filteredSquaredError += error * error
                }
                last = next
            }
        }
        // Frequent fixes should substantially reduce noise. Sparse fixes should
        // still improve total error without introducing excessive turn lag.
        val maximumRatio = if (interval == 1L) 0.75 else 1.0
        assertTrue(filteredSquaredError < rawSquaredError * maximumRatio,
            "filtered/raw squared error: ${filteredSquaredError / rawSquaredError}")
    }
}
