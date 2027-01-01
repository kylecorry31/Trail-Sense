package com.kylecorry.trail_sense.shared.data

import com.kylecorry.sol.math.Vector2
import com.kylecorry.sol.math.filters.LoessFilter2D
import com.kylecorry.sol.units.Reading
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.Duration
import java.time.Instant
import java.util.Random
import kotlin.math.pow

class DataUtilsTest {

    @Test
    fun `smoothing preserves a straight line`() {
        val data = List(20) { Vector2(it.toFloat(), 2f * it + 5f) }

        val smoothed = DataUtils.smooth(data)

        assertEquals(data.size, smoothed.size)
        data.zip(smoothed).forEach { (original, result) ->
            assertEquals(original.y, result.y, 0.01f)
        }
    }

    @Test
    fun `smoothing pulls a spike toward its neighbors`() {
        val data = List(20) { Vector2(it.toFloat(), if (it == 10) 100f else 0f) }

        val smoothed = DataUtils.smooth(data, 0.3f)

        assertTrue(
            smoothed[10].y < 50f,
            "The spike should be reduced, was ${smoothed[10].y}"
        )
        assertTrue(
            smoothed.all { it.y.isFinite() && it.y < 100f },
            "No point should exceed the original spike"
        )
    }

    @Test
    fun `zero smoothing leaves all points unchanged`() {
        val data = List(20) { Vector2(it.toFloat(), if (it == 10) 100f else 0f) }

        val smoothed = DataUtils.smooth(data, 0f)

        assertEquals(data, smoothed)
    }

    @Test
    fun `smoothing an empty list returns an empty list`() {
        assertEquals(emptyList<Vector2>(), DataUtils.smooth(emptyList()))
    }

    @Test
    fun `smoothing can extract and merge values from other types`() {
        val data = List(20) { it }

        val smoothed = DataUtils.smooth(
            data,
            0.1f,
            null,
            { index, value -> Vector2(index.toFloat(), value.toFloat()) }
        ) { _, vector -> vector.y.toInt() }

        assertEquals(data, smoothed)
    }

    @Test
    fun `temporal smoothing reduces a spike`() {
        val start = Instant.ofEpochSecond(1704110400)
        val data = List(20) {
            Reading(if (it == 10) 100f else 0f, start.plus(Duration.ofMinutes(it.toLong())))
        }

        val smoothed = DataUtils.smoothTemporal(data, 0.3f)

        assertTrue(smoothed[10].value < 100f, "The spike should be reduced")
    }

    @Test
    fun `a reading far in the future has little influence on earlier readings`() {
        val start = Instant.ofEpochSecond(1704110400)
        // The last reading is far away in time, so it should barely influence the others
        val times = (0 until 19).map { it.toLong() } + 10_000L
        val data = times.mapIndexed { index, minutes ->
            Reading(
                if (index == times.lastIndex) 1000f else 0f,
                start.plus(Duration.ofMinutes(minutes))
            )
        }

        val smoothed = DataUtils.smoothTemporal(data, 0.3f)

        assertEquals(0f, smoothed[0].value, 1f)
        assertEquals(0f, smoothed[9].value, 1f)
    }

    private val options = DataUtils.AutomaticSmoothingOptions(
        targetNoise = 0.1f,
        minimumSpan = 1f,
        maximumSpan = 50f,
        spanStep = 1f
    )

    private fun gaussian(count: Int, scale: Float = 1f): List<Float> {
        val random = Random(1)
        return List(count) { scale * random.nextGaussian().toFloat() }
    }

    private fun energy(points: List<Vector2>) = points.sumOf { it.y.toDouble().pow(2) }

    private fun points(ys: List<Float>) = ys.mapIndexed { index, y -> Vector2(index.toFloat(), y) }

    @Test
    fun `automatic smoothing reduces noise and leaves clean data alone`() {
        val clean = points(gaussian(200, 0.05f))
        val noisy = points(gaussian(200, 2f))

        val filteredClean = smoothAutomatically(clean, 0.5f)
        val filteredNoisy = smoothAutomatically(noisy, 0.5f)

        assertEquals(clean.size, filteredClean.size)
        clean.indices.forEach { i ->
            assertEquals(clean[i].y, filteredClean[i].y, 0.0001f, "Sample $i")
        }
        assertEquals(noisy.size, filteredNoisy.size)
        assertTrue(energy(filteredNoisy) < energy(noisy) / 2)
    }

    @Test
    fun `increasing smoothing strength reduces noise`() {
        val data = points(gaussian(200))

        val energies = listOf(0f, 0.25f, 0.5f, 1f).map { smoothing ->
            energy(smoothAutomatically(data, smoothing))
        }

        assertEquals(energies.sortedDescending(), energies, "Was $energies")
        assertTrue(energies.last() < energies.first())
    }

    @Test
    fun `automatic smoothing defaults to half strength`() {
        val data = points(gaussian(100))

        assertEquals(
            smoothAutomatically(data, 0.5f),
            DataUtils.smoothAutomatically(
                data,
                options,
                x = { _, point -> point.x },
                y = { it.y },
                merge = { point, y -> point.copy(y = y) }
            )
        )
    }

    @Test
    fun `smoothing strength scales the window when the noise target cannot be reached`() {
        val data = points(gaussian(200, 5f))
        val unreachableTarget = DataUtils.AutomaticSmoothingOptions(
            targetNoise = 0.0001f,
            minimumSpan = 1f,
            maximumSpan = 50f,
            spanStep = 1f,
            maxSmoothingFactor = 10f
        )

        listOf(0.25f, 0.5f, 1f).forEach { smoothing ->
            val factor = unreachableTarget.maxSmoothingFactor.pow(2 * smoothing - 1)
            val filter = LoessFilter2D(
                (0.25f * factor).coerceAtMost(1f),
                1,
                minimumSpanSize = 10,
                maximumSpanDistance = unreachableTarget.maximumSpan * factor
            )
            val actual = smoothAutomatically(data, smoothing, unreachableTarget)
            assertEquals(filter.filter(data), actual, "Smoothing strength $smoothing")
        }
    }

    @Test
    fun `automatic smoothing skips short series and zero strength`() {
        val data = points(gaussian(20, 5f))

        assertEquals(data, smoothAutomatically(data, 0f))
        assertEquals(data.take(2), smoothAutomatically(data.take(2), 0.5f))
        assertEquals(emptyList<Vector2>(), smoothAutomatically(emptyList(), 0.5f))
    }

    @Test
    fun `automatic smoothing reduces error without shifting the trend in time`() {
        val trend = List(100) { it * 0.5f }
        val noise = gaussian(100, 3f)
        val data = trend.indices.map { Vector2(it.toFloat(), trend[it] + noise[it]) }

        val smoothed = smoothAutomatically(data, 0.5f)

        assertEquals(data.map { it.x }, smoothed.map { it.x })
        val before = squaredError(data, trend)
        val after = squaredError(smoothed, trend)
        assertTrue(after < before / 2, "Error went from $before to $after")
    }

    private fun squaredError(points: List<Vector2>, trend: List<Float>): Double {
        return points.indices.sumOf { index ->
            val error = points[index].y - trend[index]
            (error * error).toDouble()
        }
    }

    @Test
    fun `automatic smoothing tolerates missing values`() {
        val data = List(30) { Vector2(it.toFloat(), 10f) }

        val smoothed = DataUtils.smoothAutomatically(
            data,
            options,
            x = { _, point -> point.x },
            y = { if (it.x == 5f) null else it.y },
            merge = { point, y -> point.copy(y = y) }
        )

        assertEquals(10f, smoothed[20].y, 0.01f)
    }

    @Test
    fun `a smaller window leaves more noise`() {
        val data = points(gaussian(200, 3f))
        val fullWindow = smoothAutomatically(data, 0.5f, windowOptions(spanFraction = 1f))
        val narrowWindow = smoothAutomatically(data, 0.5f, windowOptions(spanFraction = 0.05f))

        assertTrue(energy(narrowWindow) > energy(fullWindow))
    }

    private fun windowOptions(spanFraction: Float) = DataUtils.AutomaticSmoothingOptions(
        targetNoise = 0.0001f,
        minimumSpan = 40f,
        maximumSpan = 50f,
        spanStep = 1f,
        spanFraction = spanFraction
    )

    private fun smoothAutomatically(
        data: List<Vector2>,
        smoothing: Float,
        options: DataUtils.AutomaticSmoothingOptions = this.options
    ): List<Vector2> {
        return DataUtils.smoothAutomatically(
            data,
            options,
            smoothing,
            x = { _, point -> point.x },
            y = { it.y },
            merge = { point, y -> point.copy(y = y) }
        )
    }
}
