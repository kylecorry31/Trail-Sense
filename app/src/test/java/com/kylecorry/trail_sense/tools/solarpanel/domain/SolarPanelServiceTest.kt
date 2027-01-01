package com.kylecorry.trail_sense.tools.solarpanel.domain

import com.kylecorry.andromeda.core.time.IZonedDateTimeProvider
import com.kylecorry.sol.units.Bearing
import com.kylecorry.sol.units.Coordinate
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import java.time.Duration
import java.time.ZonedDateTime

class SolarPanelServiceTest {

    @ParameterizedTest(name = "{0} at ({2}, {3}) for {1}, today only = {4}")
    @CsvSource(
        useHeadersInDisplayName = true,
        value = [
            "Start                    , Duration, Latitude, Longitude, Today only, Tilt °, Azimuth °, kWh/m²",
            "2024-02-11T00:00:00-05:00, PT24H   , 42.0    , -72.0    , true      , 59.0  , 180.0    , 5.2",
            "2024-02-11T00:00:00-05:00, PT48H   , 42.0    , -72.0    , true      , 59.0  , 180.0    , 5.2",
            "2024-02-11T00:00:00-05:00, PT48H   , 42.0    , -72.0    , false     , 58.9  , 180.0    , 10.5",
            "2024-07-01T00:00:00-05:00, PT24H   , 42.0    , -72.0    , true      , 7.0   , 180.0    , 7.2",
            "2024-07-01T12:00:00-05:00, PT24H   , 42.0    , -72.0    , true      , 42.0  , 263.0    , 4.7",
            "2024-02-11T20:00:00-05:00, PT24H   , 42.0    , -72.0    , true      , 79.0  , 108.0    , 0.0",
            "2024-02-11T20:00:00-05:00, PT24H   , 42.0    , -72.0    , false     , 58.7  , 180.1    , 5.2",
            "2024-07-01T00:00:00-05:00, PT24H   , -42.0   , 72.0     , true      , 68.0  , 359.9    , 4.0",
            "2024-07-01T12:00:00-05:00, PT24H   , -42.0   , 72.0     , true      , 78.0  , 41.9     , 0.8",
            "2024-07-01T12:00:00-05:00, PT48H   , -42.0   , 72.0     , false     , 68.3  , 359.9    , 8.0",
            "2024-02-11T00:00:00-05:00, PT24H   , -42.0   , 72.0     , true      , 21.0  , 359.9    , 7.0",
            "2024-02-11T00:00:00-05:00, PT48H   , -42.0   , 72.0     , true      , 21.0  , 359.9    , 7.0",
            "2024-02-11T00:00:00-05:00, PT48H   , -42.0   , 72.0     , false     , 21.5  , 359.9    , 13.9",
            "2024-07-01T20:00:00-05:00, PT24H   , -42.0   , 72.0     , true      , 78.0  , 41.9     , 0.8",
            "2024-07-01T20:00:00-05:00, PT24H   , -42.0   , 72.0     , false     , 68.3  , 359.9    , 4.0"
        ]
    )
    fun `panel position and energy match the reference values`(
        start: String,
        duration: Duration,
        latitude: Double,
        longitude: Double,
        restrictToToday: Boolean,
        expectedTilt: Float,
        expectedAzimuth: Float,
        expectedEnergy: Float
    ) {
        val service = serviceAt(start)
        val location = Coordinate(latitude, longitude)
        val (tilt, azimuth) = service.getBestPosition(location, duration, restrictToToday)
        val energy = service.getSolarEnergy(
            location, expectedTilt, Bearing.from(expectedAzimuth), duration, restrictToToday
        )

        assertEquals(expectedTilt, tilt, 1f, "Tilt in degrees")
        assertEquals(expectedAzimuth, azimuth.value, 1f, "Azimuth in degrees")
        assertEquals(expectedEnergy, energy, 0.1f, "Energy in kWh/m²")
    }

    @Test
    fun `the best near-flat panel captures the expected energy regardless of azimuth`() {
        val service = serviceAt("2024-07-01T12:00:00-05:00")
        val location = Coordinate(42.0, -72.0)
        val duration = Duration.ofDays(2)

        val (tilt, azimuth) = service.getBestPosition(location, duration)

        // WHY: The azimuth barely changes the energy of an almost flat panel. The expected values are from summing
        // the energy with the sun at its positions from JPL Horizons, which is the most at 7.1 degrees facing south.
        assertEquals(7.1f, tilt, 1f)
        assertEquals(14.43f, service.getSolarEnergy(location, tilt, azimuth, duration), 0.05f)
    }

    @Test
    fun `an almost flat panel still collects energy when facing southeast`() {
        val service = serviceAt("2024-07-01T12:00:00-05:00")
        val energy = service.getSolarEnergy(Coordinate(42.0, -72.0), 4.4f, Bearing.from(129.6f), Duration.ofDays(2))
        assertEquals(14.4f, energy, 0.1f)
    }

    private fun serviceAt(start: String): SolarPanelService {
        val time = ZonedDateTime.parse(start)
        return SolarPanelService(object : IZonedDateTimeProvider {
            override fun getTime() = time
        })
    }
}
