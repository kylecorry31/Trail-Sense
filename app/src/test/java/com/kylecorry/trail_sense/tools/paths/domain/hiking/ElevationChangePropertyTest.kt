package com.kylecorry.trail_sense.tools.paths.domain.hiking

import com.kylecorry.lynx.anyFloat
import com.kylecorry.lynx.anyInt
import com.kylecorry.lynx.anyOrNull
import com.kylecorry.lynx.anyPair
import com.kylecorry.lynx.anyValue
import com.kylecorry.lynx.checkThat
import com.kylecorry.lynx.value
import com.kylecorry.sol.math.arithmetic.Arithmetic
import com.kylecorry.trail_sense.test_utils.anyCoordinate
import com.kylecorry.trail_sense.test_utils.anyTrackStep
import com.kylecorry.trail_sense.tools.paths.domain.PathPoint
import org.junit.jupiter.api.Test

/**
 * The climb and descent shown for a path, and the smoothing of its elevations.
 * Generated: paths of 0 to 40 points, many without an elevation and some at the same location.
 */
class ElevationChangePropertyTest {

    private fun anyPath() = anyValue {
        var last = anyCoordinate(maxLatitude = 80.0).value
        List(anyInt(0, 40).value) {
            last = anyTrackStep(last, 0.001).value
            PathPoint(it.toLong(), 1, last, anyOrNull(anyFloat(-400f, 8000f)).value)
        }
    }

    private fun lossAndGain(path: List<PathPoint>): Pair<Float, Float> {
        val (loss, gain) = HikingService.getElevationLossGain(path)
        return loss.meters().value to gain.meters().value
    }

    // Floats lose precision as they add up over many large climbs
    private fun isClose(a: Float, b: Float) = Arithmetic.isApproximatelyEqual(a, b, tolerance = 0.5f)

    // Loss is negative here, so the two are added
    @Test
    fun `gain and loss add up to the change in elevation`() {
        checkThat(anyPath()).satisfies { path ->
            val known = path.mapNotNull { it.elevation }
            val change = if (known.isEmpty()) 0f else known.last() - known.first()
            val (loss, gain) = lossAndGain(path)
            gain >= 0f && loss <= 0f && isClose(gain + loss, change)
        }
    }

    @Test
    fun `points without an elevation do not change the gain or loss`() {
        checkThat(anyPath()).satisfies { path ->
            val (loss, gain) = lossAndGain(path)
            val (knownLoss, knownGain) = lossAndGain(path.filter { it.elevation != null })
            isClose(loss, knownLoss) && isClose(gain, knownGain)
        }
    }

    @Test
    fun `smoothing keeps the same points`() {
        checkThat(anyPair(anyPath(), anyFloat(0f, 1f))).satisfies { path, smoothing ->
            val smoothed = HikingService.correctElevations(path, smoothing)
            smoothed.map { it.copy(elevation = null) } == path.map { it.copy(elevation = null) }
        }
    }

    @Test
    fun `smoothing does not invent or break elevations`() {
        checkThat(anyPair(anyPath(), anyFloat(0f, 1f))).satisfies { path, smoothing ->
            HikingService.correctElevations(path, smoothing).zip(path).all { (after, before) ->
                if (before.elevation == null) after.elevation == null else after.elevation!!.isFinite()
            }
        }
    }
}
