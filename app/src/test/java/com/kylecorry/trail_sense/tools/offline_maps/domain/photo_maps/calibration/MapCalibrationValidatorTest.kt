package com.kylecorry.trail_sense.tools.offline_maps.domain.photo_maps.calibration

import com.kylecorry.andromeda.core.units.PercentCoordinate
import com.kylecorry.sol.math.geometry.Size
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.tools.offline_maps.domain.OfflineMapFile
import com.kylecorry.trail_sense.tools.offline_maps.domain.OfflineMapState
import com.kylecorry.trail_sense.tools.offline_maps.domain.photo_maps.PhotoMap
import com.kylecorry.trail_sense.tools.offline_maps.domain.photo_maps.PhotoMapGeoreference
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

internal class MapCalibrationValidatorTest {

    @Test
    fun `missing calibration points leave the map uncalibrated`() {
        val map = PhotoMap(
            0,
            "",
            listOf(OfflineMapFile("", 0, PhotoMap.FILE_ROLE_IMAGE)),
            PhotoMapGeoreference(Size(1000f, 1000f))
        )

        val result = MapCalibrationValidator.validate(map)

        assertEquals(MapCalibrationValidationResult.Uncalibrated, result)
    }

    @Test
    fun `accepts a realistic map scale`() {
        val map = map(
            firstLocation = Coordinate(0.0, 0.0),
            secondLocation = Coordinate(0.0, 0.001),
            firstImageLocation = PercentCoordinate(0f, 0f),
            secondImageLocation = PercentCoordinate(1f, 1f)
        )

        val result = MapCalibrationValidator.validate(map)

        assertEquals(MapCalibrationValidationResult.Valid, result)
    }

    @Test
    fun `rejects two calibration points at the same pixel`() {
        val map = map(
            firstLocation = Coordinate(0.0, 0.0),
            secondLocation = Coordinate(0.0, 0.001),
            firstImageLocation = PercentCoordinate(0.5f, 0.5f),
            secondImageLocation = PercentCoordinate(0.5f, 0.5f)
        )

        val result = MapCalibrationValidator.validate(map)

        assertEquals(MapCalibrationValidationResult.SamePixel, result)
    }

    @Test
    fun `a map with invalid calibration stays in draft`() {
        val map = map(
            firstLocation = Coordinate(0.0, 0.0),
            secondLocation = Coordinate(0.0, 0.001),
            firstImageLocation = PercentCoordinate(0.5f, 0.5f),
            secondImageLocation = PercentCoordinate(0.5f, 0.5f)
        )

        assertEquals(OfflineMapState.Draft, map.state)
    }

    @Test
    fun `rejects two calibration points at the same location`() {
        val map = map(
            firstLocation = Coordinate(0.0, 0.0),
            secondLocation = Coordinate(0.0, 0.0),
            firstImageLocation = PercentCoordinate(0f, 0f),
            secondImageLocation = PercentCoordinate(1f, 0f)
        )

        val result = MapCalibrationValidator.validate(map)

        assertEquals(MapCalibrationValidationResult.SameLocation, result)
    }

    @Test
    fun `rejects a map scale that is too small`() {
        val map = map(
            firstLocation = Coordinate(0.0, 0.0),
            secondLocation = Coordinate(0.0, 0.000001),
            firstImageLocation = PercentCoordinate(0f, 0f),
            secondImageLocation = PercentCoordinate(1f, 1f)
        )

        val result = MapCalibrationValidator.validate(map)

        assertEquals(MapCalibrationValidationResult.ImplausibleScale, result)
    }

    @Test
    fun `rejects a map scale that is too large`() {
        val map = map(
            firstLocation = Coordinate(0.0, 0.0),
            secondLocation = Coordinate(0.0, 90.0),
            firstImageLocation = PercentCoordinate(0f, 0f),
            secondImageLocation = PercentCoordinate(0.001f, 0.001f)
        )

        val result = MapCalibrationValidator.validate(map)

        assertEquals(MapCalibrationValidationResult.ImplausibleScale, result)
    }

    @Test
    fun `rejects calibration points on the same image row`() {
        val map = map(
            firstLocation = Coordinate(0.0, 0.0),
            secondLocation = Coordinate(0.0, 0.001),
            firstImageLocation = PercentCoordinate(0f, 0.5f),
            secondImageLocation = PercentCoordinate(1f, 0.5f)
        )

        val result = MapCalibrationValidator.validate(map)

        assertEquals(MapCalibrationValidationResult.SameImageAxis, result)
    }

    @Test
    fun `rejects calibration points in the same image column`() {
        val map = map(
            firstLocation = Coordinate(0.0, 0.0),
            secondLocation = Coordinate(0.001, 0.0),
            firstImageLocation = PercentCoordinate(0.5f, 0f),
            secondImageLocation = PercentCoordinate(0.5f, 1f)
        )

        val result = MapCalibrationValidator.validate(map)

        assertEquals(MapCalibrationValidationResult.SameImageAxis, result)
    }

    private fun map(
        firstLocation: Coordinate,
        secondLocation: Coordinate,
        firstImageLocation: PercentCoordinate,
        secondImageLocation: PercentCoordinate
    ): PhotoMap {
        return PhotoMap(
            0,
            "",
            listOf(OfflineMapFile("", 0, PhotoMap.FILE_ROLE_IMAGE)),
            PhotoMapGeoreference(
                Size(1000f, 1000f),
                isWarpingCompleted = true,
                calibrationPoints = listOf(
                    MapCalibrationPoint(firstLocation, firstImageLocation),
                    MapCalibrationPoint(secondLocation, secondImageLocation)
                )
            )
        )
    }
}
