package com.kylecorry.trail_sense.shared.sensors.gps.modules

import com.kylecorry.lynx.checkThat
import com.kylecorry.lynx.edgeCaseFloat
import com.kylecorry.lynx.edgeCaseInt
import com.kylecorry.lynx.edgeCaseLong
import com.kylecorry.lynx.everySample
import com.kylecorry.lynx.orNull
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.settings.infrastructure.IGPSPreferences
import com.kylecorry.trail_sense.shared.sensors.gps.ModularGPSData
import com.kylecorry.trail_sense.shared.sensors.gps.SpeedSource
import com.kylecorry.trail_sense.test_utils.coordinate
import com.kylecorry.trail_sense.test_utils.coordinateNear
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Test
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import java.time.Instant
import kotlin.random.Random

/**
 * The Kalman filter which smooths GPS positions.
 * Generated: 1 to 30 fixes with any accuracy or none, sometimes at the same moment and sometimes
 * minutes apart, with any smoothing setting.
 */
class GPSModulePropertyTest {

    // One raw GPS reading. Seconds since the start; accuracy in meters.
    private data class Fix(val seconds: Long, val location: Coordinate, val accuracy: Float?) {
        fun toReading() = ModularGPSData(
            location = location,
            horizontalAccuracy = accuracy,
            eventTime = Instant.EPOCH.plusSeconds(seconds),
            eventTimeElapsedNanos = seconds * 1_000_000_000
        ).apply { speedSource = SpeedSource.Provider }
    }

    private data class Track(val smoothing: Int, val fixes: List<Fix>)

    // Fixes scattered up to about 1 km around one place
    private fun Random.track(): Track {
        val start = coordinate(maxLatitude = 80.0)
        var seconds = 1L
        val fixes = List(edgeCaseInt(1..30)) {
            // Includes repeated times and long gaps
            seconds += edgeCaseLong(0L..600L)
            Fix(seconds, coordinateNear(start, 0.01), orNull { edgeCaseFloat(0f, 1000f) })
        }
        return Track(edgeCaseInt(0..100), fixes)
    }

    // One for each smoothing setting
    private val preferences = mutableMapOf<Int, IGPSPreferences>()

    private fun preferences(smoothing: Int): IGPSPreferences {
        return preferences.getOrPut(smoothing) {
            mock<IGPSPreferences>(stubOnly = true) { on { this.smoothing } doReturn smoothing }
        }
    }

    /** Passes each fix through the Kalman filter, as the GPS pipeline does */
    private fun smooth(track: Track): List<ModularGPSData> {
        val filter = KalmanGPSModule(preferences(track.smoothing), mock(stubOnly = true))
        var previous = ModularGPSData(eventTime = Instant.EPOCH)
        return runBlocking {
            track.fixes.map { fix ->
                val reading = fix.toReading()
                filter.update(previous, reading)
                previous = reading
                reading
            }
        }
    }

    // A real location has no NaN or Infinity
    @Test
    fun `smoothing always gives a real location`() {
        checkThat(everySample { track() }).satisfies { track ->
            smooth(track).all { it.location.latitude.isFinite() && it.location.longitude.isFinite() }
        }
    }
}
