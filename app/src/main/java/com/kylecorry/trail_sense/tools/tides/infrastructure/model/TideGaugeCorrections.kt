package com.kylecorry.trail_sense.tools.tides.infrastructure.model

import com.kylecorry.sol.math.ComplexNumber
import com.kylecorry.sol.math.MathExtensions.toDegrees
import com.kylecorry.sol.science.oceanography.TidalHarmonic
import com.kylecorry.sol.science.oceanography.TideConstituent
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.shared.andromeda_temp.geopoint.NearbyGeoPoint
import com.kylecorry.trail_sense.shared.andromeda_temp.geopoint.getNearbyPoints
import com.kylecorry.trail_sense.shared.data.AssetGeoPointFile
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt

internal object TideGaugeCorrections {

    private const val HOURS_PER_DAY = 24
    private const val DEGREES_PER_CYCLE = 360

    // WHY: Beyond this many tapers, under 2% of a correction is left
    private const val SEARCH_TAPERS = 2.0

    // WHY: Gauge positions are only stored to about 1 km, so closer distances are not meaningful
    private const val MIN_GAUGE_METERS = 200f

    private val correctedConstituents = listOf(
        TideConstituent.M2,
        TideConstituent.K1,
        TideConstituent.S2,
        TideConstituent.N2,
        TideConstituent.O1,
        TideConstituent.K2
    )

    private class Overtide(val constituent: TideConstituent, val m2Multiple: Int, val k1Multiple: Int)

    private val overtides = listOf(
        Overtide(TideConstituent.M4, 2, 0),
        Overtide(TideConstituent.MS4, 2, 0),
        Overtide(TideConstituent.MN4, 2, 0),
        Overtide(TideConstituent.M6, 3, 0),
        Overtide(TideConstituent.MK3, 1, 1)
    )

    /**
     * @param ratios the gauge's tide divided by the model's
     * @param relativeOvertides the gauge's overtides, with amplitudes relative to its M2 and phases relative to the
     * multiples of its M2 and K1 phases
     */
    private class Gauge(
        val distance: Float,
        val ratios: Map<TideConstituent, ComplexNumber>,
        val relativeOvertides: Map<TideConstituent, ComplexNumber>
    )

    private val corrections = AssetGeoPointFile("tides/tide-corrections.tsgeo", "tide_corrections")

    suspend fun correct(harmonics: List<TidalHarmonic>, location: Coordinate): List<TidalHarmonic> {
        val file = corrections.get() ?: return harmonics
        val taperMeters = (file.getNumberProperty("taper_km") ?: return harmonics) * 1000
        val neighbors = file.getNumberProperty("neighbors")?.toInt() ?: return harmonics

        val gauges = file.getNearbyPoints(location, taperMeters * SEARCH_TAPERS)
            .take(neighbors)
            .mapNotNull { toGauge(it) }
        if (gauges.isEmpty()) {
            return harmonics
        }

        val strength = exp(-(gauges.first().distance / taperMeters).pow(2)).toFloat()
        val weights = gauges.map { 1f / max(it.distance, MIN_GAUGE_METERS).pow(2) }
        val ratios = correctedConstituents.associateWith { constituent ->
            val average = weightedAverage(gauges.map { it.ratios.getValue(constituent) }, weights)
            ComplexNumber(1f, 0f) + (average - ComplexNumber(1f, 0f)) * strength
        }

        val corrected = harmonics.map { scale(it, ratios) }
        return addOvertides(corrected, gauges, weights, strength)
    }

    private fun scale(harmonic: TidalHarmonic, ratios: Map<TideConstituent, ComplexNumber>): TidalHarmonic {
        val m2 = ratios.getValue(TideConstituent.M2)
        val ratio = ratios[harmonic.constituent] ?: when (cyclesPerDay(harmonic.constituent)) {
            1 -> ratios.getValue(TideConstituent.K1)
            2 -> m2
            4 -> m2 * m2
            else -> return harmonic
        }
        return (harmonic.toPhasor() * ratio).toHarmonic(harmonic.constituent)
    }

    private fun addOvertides(
        harmonics: List<TidalHarmonic>,
        gauges: List<Gauge>,
        weights: List<Float>,
        strength: Float
    ): List<TidalHarmonic> {
        val byConstituent = harmonics.associateBy { it.constituent }.toMutableMap()
        val m2 = byConstituent[TideConstituent.M2] ?: return harmonics
        val k1 = byConstituent[TideConstituent.K1] ?: return harmonics

        for (overtide in overtides) {
            val relative = weightedAverage(gauges.map { it.relativeOvertides.getValue(overtide.constituent) }, weights)
            val gaugeTide = tidePhasor(
                relative.magnitude * m2.amplitude,
                relative.phase.toDegrees() + overtide.m2Multiple * m2.phase + overtide.k1Multiple * k1.phase
            )
            val modelTide = byConstituent[overtide.constituent]?.toPhasor() ?: ComplexNumber(0f, 0f)
            val blended = modelTide + (gaugeTide - modelTide) * strength
            byConstituent[overtide.constituent] = blended.toHarmonic(overtide.constituent)
        }

        return byConstituent.values.toList()
    }

    private fun cyclesPerDay(constituent: TideConstituent): Int {
        return (constituent.speed * HOURS_PER_DAY / DEGREES_PER_CYCLE).roundToInt()
    }

    private fun weightedAverage(values: List<ComplexNumber>, weights: List<Float>): ComplexNumber {
        val totalWeight = weights.sum()
        var average = ComplexNumber(0f, 0f)
        for (i in values.indices) {
            average += values[i] * (weights[i] / totalWeight)
        }
        return average
    }

    private fun toGauge(point: NearbyGeoPoint): Gauge? {
        val ratios = correctedConstituents.associateWith {
            val logAmplitude = point.getValue("${fieldName(it)}_log_amplitude") ?: return null
            val phaseDegrees = point.getValue("${fieldName(it)}_phase") ?: return null
            tidePhasor(exp(logAmplitude), phaseDegrees)
        }
        val relativeOvertides = overtides.associate {
            val rootAmplitude = point.getValue("${fieldName(it.constituent)}_root_amplitude") ?: return null
            val phaseDegrees = point.getValue("${fieldName(it.constituent)}_phase") ?: return null
            it.constituent to tidePhasor(rootAmplitude.pow(2), phaseDegrees)
        }
        return Gauge(point.distanceMeters, ratios, relativeOvertides)
    }

    private fun fieldName(constituent: TideConstituent): String {
        return constituent.name.lowercase()
    }
}
