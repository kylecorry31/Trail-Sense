package com.kylecorry.trail_sense.shared.dem.map_layers

import com.kylecorry.sol.math.MathExtensions.toDegrees
import com.kylecorry.sol.math.Vector2
import com.kylecorry.trail_sense.shared.dem.SlopeThreshold
import com.kylecorry.trail_sense.shared.dem.getSlopeAngle
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import kotlin.math.tan

class SlopeMapTileSourceTest {
    @Test
    fun `preserves color bands at thresholds`() {
        val thresholds = listOf(10, 20, 30, 45)
        for (angle in listOf(1, 5) + thresholds) {
            val limit = SlopeThreshold(angle.toFloat())
            for (step in -100..100) {
                val slope = tan(Math.toRadians(angle + step * 0.000001)).toFloat()
                for (vector in listOf(Vector2(slope, 0f), Vector2(-0.6f * slope, 0.8f * slope))) {
                    val degrees = getSlopeAngle(vector.x, vector.y).toDegrees()
                    val expected = thresholds.count { degrees > it }
                    val squared = vector.x * vector.x + vector.y * vector.y
                    assertEquals(degrees.compareTo(angle.toFloat()), limit.compare(vector.x, vector.y, squared))
                    assertEquals(expected, SlopeMapTileSource.slopeBand(vector.x, vector.y, squared))
                }
            }
        }
    }
}
