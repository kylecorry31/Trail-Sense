package com.kylecorry.trail_sense.tools.tides.infrastructure.model

import com.kylecorry.sol.math.ComplexNumber
import com.kylecorry.sol.math.MathExtensions.toDegrees
import com.kylecorry.sol.math.MathExtensions.toRadians
import com.kylecorry.sol.math.trigonometry.Trigonometry.cosDegrees
import com.kylecorry.sol.math.trigonometry.Trigonometry.normalizeAngle
import com.kylecorry.sol.science.oceanography.TidalHarmonic
import com.kylecorry.sol.science.oceanography.TideConstituent
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.shared.andromeda_temp.geopoint.GeoPointCell
import com.kylecorry.trail_sense.shared.andromeda_temp.geopoint.GeoPointFile
import com.kylecorry.trail_sense.shared.data.AssetByteRangeReader
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.roundToInt

internal object TideGaugeCorrections {

    private const val PATH = "tides/tide-corrections.tsgeo"
    private const val TYPE = "tide_corrections"
    private const val METERS_PER_DEGREE = 111_000.0
    private const val HOURS_PER_DAY = 24
    private const val DEGREES_PER_CYCLE = 360

    // WHY: Beyond this many tapers, under 2% of a correction is left
    private const val SEARCH_TAPERS = 4.0

    // WHY: Gauge phases of tides this small are mostly noise, so their corrections fade out
    private const val SMALL_TIDE_METERS = 0.05f

    private class Gauge(val distance: Double, val m2: ComplexNumber, val k1: ComplexNumber)

    private val mutex = Mutex()
    private var corrections: GeoPointFile? = null
    private var isUnusable = false

    suspend fun correct(harmonics: List<TidalHarmonic>, location: Coordinate): List<TidalHarmonic> {
        val file = getFile() ?: return harmonics
        val taperMeters = (file.getNumberProperty("taper_km") ?: return harmonics) * 1000
        val neighbors = file.getNumberProperty("neighbors")?.toInt() ?: return harmonics

        val gauges = getClosestGauges(file, location, taperMeters * SEARCH_TAPERS, neighbors)
        if (gauges.isEmpty()) {
            return harmonics
        }

        val strength = exp(-gauges.first().distance / taperMeters).toFloat()
        val weights = gauges.map { exp(-it.distance / taperMeters) }
        val m2 = blend(gauges.map { it.m2 }, weights, strength * significance(harmonics, TideConstituent.M2))
        val k1 = blend(gauges.map { it.k1 }, weights, strength * significance(harmonics, TideConstituent.K1))

        return harmonics.map {
            when (cyclesPerDay(it.constituent)) {
                1 -> scale(it, k1)
                2 -> scale(it, m2)
                4 -> scale(it, m2 * m2)
                else -> it
            }
        }
    }

    private fun cyclesPerDay(constituent: TideConstituent): Int {
        return (constituent.speed * HOURS_PER_DAY / DEGREES_PER_CYCLE).roundToInt()
    }

    private fun significance(harmonics: List<TidalHarmonic>, constituent: TideConstituent): Float {
        val amplitude = harmonics.firstOrNull { it.constituent == constituent }?.amplitude ?: return 0f
        return amplitude * amplitude / (amplitude * amplitude + SMALL_TIDE_METERS * SMALL_TIDE_METERS)
    }

    private fun blend(ratios: List<ComplexNumber>, weights: List<Double>, strength: Float): ComplexNumber {
        val totalWeight = weights.sum()
        var average = ComplexNumber(0f, 0f)
        for (i in ratios.indices) {
            average += ratios[i] * (weights[i] / totalWeight).toFloat()
        }
        return ComplexNumber(1f, 0f) + (average - ComplexNumber(1f, 0f)) * strength
    }

    private fun scale(harmonic: TidalHarmonic, ratio: ComplexNumber): TidalHarmonic {
        return TidalHarmonic(
            harmonic.constituent,
            harmonic.amplitude * ratio.magnitude,
            normalizeAngle(harmonic.phase + ratio.phase.toDegrees())
        )
    }

    private suspend fun getClosestGauges(
        file: GeoPointFile,
        location: Coordinate,
        radiusMeters: Double,
        count: Int
    ): List<Gauge> {
        val latitudeRadius = radiusMeters / METERS_PER_DEGREE
        val longitudeRadius = latitudeRadius / max(cosDegrees(location.latitude), 0.01)
        val cells = file.getCells(
            location.latitude - latitudeRadius,
            location.latitude + latitudeRadius,
            location.longitude - longitudeRadius,
            location.longitude + longitudeRadius
        )
        return cells
            .flatMap { getGauges(it, location) }
            .filter { it.distance <= radiusMeters }
            .sortedBy { it.distance }
            .take(count)
    }

    private fun getGauges(cell: GeoPointCell, location: Coordinate): List<Gauge> {
        val m2Amplitudes = cell.getValues("m2_log_amplitude") ?: return emptyList()
        val m2Phases = cell.getValues("m2_phase") ?: return emptyList()
        val k1Amplitudes = cell.getValues("k1_log_amplitude") ?: return emptyList()
        val k1Phases = cell.getValues("k1_phase") ?: return emptyList()
        return (0 until cell.size).map { i ->
            Gauge(
                location.distanceTo(Coordinate(cell.latitudes[i], cell.longitudes[i])).toDouble(),
                ratio(m2Amplitudes[i], m2Phases[i]),
                ratio(k1Amplitudes[i], k1Phases[i])
            )
        }
    }

    private fun ratio(logAmplitude: Float, phaseDegrees: Float): ComplexNumber {
        return ComplexNumber.exp(phaseDegrees.toRadians()) * exp(logAmplitude)
    }

    @Suppress("SwallowedException")
    private suspend fun getFile(): GeoPointFile? = mutex.withLock {
        corrections?.let { return@withLock it }
        if (isUnusable) {
            return@withLock null
        }
        val file = try {
            GeoPointFile.open(AssetByteRangeReader(PATH))
        } catch (e: IOException) {
            return@withLock null
        }
        if (file?.getStringProperty("type") != TYPE) {
            file?.close()
            isUnusable = true
            return@withLock null
        }
        corrections = file
        file
    }
}
