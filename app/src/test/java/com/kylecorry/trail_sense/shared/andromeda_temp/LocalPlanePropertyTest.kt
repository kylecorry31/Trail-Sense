package com.kylecorry.trail_sense.shared.andromeda_temp

import com.kylecorry.lynx.anyValue
import com.kylecorry.lynx.checkThat
import com.kylecorry.lynx.value
import com.kylecorry.trail_sense.test_utils.anyCoordinate
import com.kylecorry.trail_sense.test_utils.anyCoordinateNear
import org.junit.jupiter.api.Test

/** Local map projections around the world, including points across the antimeridian. */
class LocalPlanePropertyTest {

    // Stay clear of the poles where longitude has no unique inverse.
    private fun anyLocalPoint() = anyValue {
        val origin = anyCoordinate(maxLatitude = 89.0).value
        origin to anyCoordinateNear(origin, 0.1).value
    }

    // A centimeter allows for rounding when meter offsets are stored as floats.
    @Test
    fun `converting a nearby point to meters and back preserves its location`() {
        checkThat(anyLocalPoint()).satisfies { (origin, point) ->
            val plane = LocalPlane(origin)
            val restored = plane.toCoordinate(plane.toMeters(point))
            restored.distanceTo(point) < 0.01f
        }
    }
}
