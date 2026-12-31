package com.kylecorry.trail_sense.tools.paths.domain.hiking

import com.kylecorry.lynx.checkThat
import com.kylecorry.lynx.edgeCaseFloat
import com.kylecorry.lynx.edgeCaseInt
import com.kylecorry.lynx.everySample
import com.kylecorry.lynx.orNull
import com.kylecorry.sol.math.arithmetic.Arithmetic
import com.kylecorry.trail_sense.test_utils.coordinate
import com.kylecorry.trail_sense.test_utils.coordinateNear
import com.kylecorry.trail_sense.tools.paths.domain.PathPoint
import kotlin.random.Random
import org.junit.jupiter.api.Test

/**
 * The climb and descent shown for a path, and the smoothing of its elevations.
 * Generated: paths of 0 to 40 points, many without an elevation and some at the same location.
 */
class ElevationChangePropertyTest {

    private fun Random.path(): List<PathPoint> {
        var last = coordinate(maxLatitude = 80.0)
        return List(edgeCaseInt(0..40)) {
            last = if (nextInt(5) == 0) last else coordinateNear(last, 0.001)
            PathPoint(it.toLong(), 1, last, orNull { edgeCaseFloat(-400f, 8000f) })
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
        checkThat(everySample { path() }).satisfies { path ->
            val known = path.mapNotNull { it.elevation }
            val change = if (known.isEmpty()) 0f else known.last() - known.first()
            val (loss, gain) = lossAndGain(path)
            gain >= 0f && loss <= 0f && isClose(gain + loss, change)
        }
    }

    @Test
    fun `points without an elevation do not change the gain or loss`() {
        checkThat(everySample { path() }).satisfies { path ->
            val (loss, gain) = lossAndGain(path)
            val (knownLoss, knownGain) = lossAndGain(path.filter { it.elevation != null })
            isClose(loss, knownLoss) && isClose(gain, knownGain)
        }
    }

    @Test
    fun `smoothing keeps the same points`() {
        checkThat(everySample { path() to edgeCaseFloat(0f, 1f) }).satisfies { (path, smoothing) ->
            val smoothed = HikingService.correctElevations(path, smoothing)
            smoothed.map { it.copy(elevation = null) } == path.map { it.copy(elevation = null) }
        }
    }

    @Test
    fun `smoothing does not invent or break elevations`() {
        checkThat(everySample { path() to edgeCaseFloat(0f, 1f) }).satisfies { (path, smoothing) ->
            HikingService.correctElevations(path, smoothing).zip(path).all { (after, before) ->
                if (before.elevation == null) after.elevation == null else after.elevation!!.isFinite()
            }
        }
    }
}
