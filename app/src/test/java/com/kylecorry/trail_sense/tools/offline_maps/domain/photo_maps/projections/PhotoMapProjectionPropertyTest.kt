package com.kylecorry.trail_sense.tools.offline_maps.domain.photo_maps.projections

import com.kylecorry.andromeda.core.units.PercentCoordinate
import com.kylecorry.lynx.anyDouble
import com.kylecorry.lynx.anyElement
import com.kylecorry.lynx.anyFloat
import com.kylecorry.lynx.anyInt
import com.kylecorry.lynx.anyValue
import com.kylecorry.lynx.checkThat
import com.kylecorry.lynx.value
import com.kylecorry.sol.math.Vector2
import com.kylecorry.sol.math.geometry.Size
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.test_utils.Approximately
import com.kylecorry.trail_sense.tools.offline_maps.domain.OfflineMapFile
import com.kylecorry.trail_sense.tools.offline_maps.domain.photo_maps.PhotoMap
import com.kylecorry.trail_sense.tools.offline_maps.domain.photo_maps.PhotoMapGeoreference
import com.kylecorry.trail_sense.tools.offline_maps.domain.photo_maps.calibration.MapCalibrationPoint
import org.junit.jupiter.api.Test

/**
 * Converting between pixels on a calibrated photo map and locations.
 * Generated: calibrations in every projection type, rotated to any quarter turn and then tilted by up to
 * 10 degrees (a slightly crooked photo), and pixels on the image.
 */
class PhotoMapProjectionPropertyTest {

    // The image size in pixels
    private val size = Size(1000f, 800f)

    private data class MapPixel(val map: PhotoMap, val pixel: Vector2)

    /**
     * Longitudes stay well away from 180, so image corners outside the calibration points do not wrap around.
     * The calibration points are at least 0.1 degrees apart, which keeps rounding error under a pixel.
     */
    private fun anyPhotoMap() = anyValue {
        val west = anyDouble(-150.0, 140.0).value
        val north = anyDouble(-50.0, 60.0).value
        val corners = listOf(
            MapCalibrationPoint(Coordinate(north, west), PercentCoordinate(0f, 0f)),
            MapCalibrationPoint(
                Coordinate(north - anyDouble(0.1, 10.0).value, west + anyDouble(0.1, 10.0).value),
                PercentCoordinate(1f, 1f)
            )
        )
        val georeference = PhotoMapGeoreference(
            size,
            projectionType = anyElement(MapProjectionType.entries).value,
            rotation = 90f * anyInt(0, 3).value + anyFloat(-10f, 10f).value,
            calibrationPoints = corners
        )
        val image = OfflineMapFile("maps/test.webp", 0, PhotoMap.FILE_ROLE_IMAGE)
        PhotoMap(0, "Test", listOf(image), georeference)
    }

    private fun anyMapPixel() = anyValue {
        MapPixel(anyPhotoMap().value, Vector2(anyFloat(0f, size.width).value, anyFloat(0f, size.height).value))
    }

    // Within 1 pixel
    @Test
    fun `a pixel converted to a location converts back to the same pixel`() {
        checkThat(anyMapPixel()).satisfies { (map, pixel) ->
            val projection = PhotoMapProjection(map)
            val location = projection.toCoordinate(pixel)
            Approximately.equal(pixel, projection.toPixels(location), tolerance = 1f)
        }
    }
}
