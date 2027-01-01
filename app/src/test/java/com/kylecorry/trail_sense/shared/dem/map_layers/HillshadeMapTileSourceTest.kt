package com.kylecorry.trail_sense.shared.dem.map_layers

import com.kylecorry.sol.math.Vector2
import com.kylecorry.trail_sense.shared.dem.getSlopeAngle
import com.kylecorry.trail_sense.shared.dem.getSlopeAspect
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import kotlin.math.cos
import kotlin.math.sin

internal class HillshadeMapTileSourceTest {

    @Test
    fun `single light comes from the azimuth`() {
        assertEquals(listOf(315f), getLightAzimuths(315f, 1, 45f))
    }

    @Test
    fun `multiple lights are centered on the azimuth`() {
        assertEquals(listOf(225f, 270f, 315f, 360f, 405f), getLightAzimuths(315f, 5, 45f))
    }

    @Test
    fun `matches slope and aspect shading`() {
        val zenith = 0.78f
        for (samples in listOf(1, 5)) {
            val angles = getLightAzimuths(135f, samples, 45f).map { Math.toRadians(it.toDouble()).toFloat() }
            val light = HillshadeLight(zenith, angles)
            for (x in -4..4) {
                for (y in -4..4) {
                    val vector = Vector2(x / 4f, y / 4f)
                    val slope = getSlopeAngle(vector.x, vector.y, 3f)
                    val aspect = getSlopeAspect(vector.x, vector.y)
                    val expected = angles.sumOf {
                        (255 * (cos(zenith) * cos(slope) + sin(zenith) * sin(slope) * cos(it - aspect)) / samples).toDouble()
                    }.coerceIn(0.0, 255.0)
                    assertEquals(expected, light.intensity(vector.x * 3, vector.y * 3).toDouble(), 1.001)
                }
            }
        }
    }
}
