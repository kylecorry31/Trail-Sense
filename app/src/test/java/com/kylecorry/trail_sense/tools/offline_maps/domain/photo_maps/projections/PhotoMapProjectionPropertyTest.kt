package com.kylecorry.trail_sense.tools.offline_maps.domain.photo_maps.projections

import com.kylecorry.andromeda.core.units.PercentCoordinate
import com.kylecorry.lynx.checkThat
import com.kylecorry.lynx.edgeCaseDouble
import com.kylecorry.lynx.edgeCaseFloat
import com.kylecorry.lynx.edgeCaseInt
import com.kylecorry.lynx.everySample
import com.kylecorry.sol.math.Vector2
import com.kylecorry.sol.math.geometry.Size
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.test_utils.Approximately
import com.kylecorry.trail_sense.tools.offline_maps.domain.OfflineMapFile
import com.kylecorry.trail_sense.tools.offline_maps.domain.photo_maps.PhotoMap
import com.kylecorry.trail_sense.tools.offline_maps.domain.photo_maps.PhotoMapGeoreference
import com.kylecorry.trail_sense.tools.offline_maps.domain.photo_maps.calibration.MapCalibrationPoint
import kotlin.random.Random
import org.junit.jupiter.api.Test

/**
 * Converting between pixels on a calibrated photo map and locations.
 * Generated: calibrations in every projection type, rotated to any quarter turn and then tilted by up to
 * 10 degrees (a slightly crooked photo), and pixels on the image.
 */
class PhotoMapProjectionPropertyTest {

    // The image size in pixels
    private val size = Size(1000f, 800f)

    private data class Case(val map: PhotoMap, val pixel: Vector2)

    /**
     * Longitudes stay well away from 180, so image corners outside the calibration points do not wrap around.
     * The calibration points are at least 0.1 degrees apart, which keeps rounding error under a pixel.
     */
    private fun Random.photoMap(): PhotoMap {
        val west = edgeCaseDouble(-150.0, 140.0)
        val north = edgeCaseDouble(-50.0, 60.0)
        val corners = listOf(
            MapCalibrationPoint(Coordinate(north, west), PercentCoordinate(0f, 0f)),
            MapCalibrationPoint(
                Coordinate(north - edgeCaseDouble(0.1, 10.0), west + edgeCaseDouble(0.1, 10.0)),
                PercentCoordinate(1f, 1f)
            )
        )
        val georeference = PhotoMapGeoreference(
            size,
            projectionType = MapProjectionType.entries.random(this),
            rotation = 90f * edgeCaseInt(0..3) + edgeCaseFloat(-10f, 10f),
            calibrationPoints = corners
        )
        val image = OfflineMapFile("maps/test.webp", 0, PhotoMap.FILE_ROLE_IMAGE)
        return PhotoMap(0, "Test", listOf(image), georeference)
    }

    private fun Random.case(): Case {
        return Case(photoMap(), Vector2(edgeCaseFloat(0f, size.width), edgeCaseFloat(0f, size.height)))
    }

    // Within 1 pixel
    @Test
    fun `a pixel converted to a location converts back to the same pixel`() {
        checkThat(everySample { case() }).satisfies { (map, pixel) ->
            val projection = PhotoMapProjection(map)
            val location = projection.toCoordinate(pixel)
            Approximately.equal(pixel, projection.toPixels(location), tolerance = 1f)
        }
    }
}
