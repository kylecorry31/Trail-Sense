package com.kylecorry.trail_sense.tools.tides.infrastructure.model

import com.kylecorry.luna.concurrency.onIO
import com.kylecorry.sol.math.ComplexNumber
import com.kylecorry.sol.science.oceanography.TideConstituent
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.shared.andromeda_temp.geopoint.NearbyGeoPoint
import com.kylecorry.trail_sense.shared.andromeda_temp.geopoint.getNearbyPoints
import com.kylecorry.trail_sense.shared.data.AssetGeoPointFile
import kotlin.math.max
import kotlin.math.pow

object TideModel {

    private const val CENTIMETERS_PER_METER = 100f
    private const val METERS_PER_KILOMETER = 1000

    // WHY: Point positions are only stored to about 1 km, so closer distances are not meaningful
    private const val MIN_POINT_METERS = 200f

    private val model = AssetGeoPointFile("tides/tide-model.tsgeo", "tide_model", cachedBlocks = 2)

    /**
     * @param maximum the amplitude (cm) of the top level, or for a constituent with a reference, the ratio of its
     * amplitude to the reference's
     * @param reference the constituent whose amplitude and phase this constituent's are relative to
     */
    private class StoredConstituent(
        val constituent: TideConstituent,
        val maximum: Double,
        val reference: TideConstituent? = null
    ) {
        private val name = constituent.name.lowercase()

        fun read(point: NearbyGeoPoint): ComplexNumber? {
            val fraction = point.getValue("${name}_amplitude") ?: return null
            val phase = point.getValue("${name}_phase") ?: return null
            return tidePhasor((fraction * fraction * maximum).toFloat(), phase)
        }
    }

    private val storedConstituents = listOf(
        StoredConstituent(TideConstituent.M2, 498.973588),
        StoredConstituent(TideConstituent.S2, 187.47289309608627),
        StoredConstituent(TideConstituent.N2, 4.0, reference = TideConstituent.M2),
        StoredConstituent(TideConstituent.K2, 4.0, reference = TideConstituent.S2),
        StoredConstituent(TideConstituent.K1, 293.31132658548455),
        StoredConstituent(TideConstituent.O1, 163.9411506321465),
        StoredConstituent(TideConstituent.Q1, 4.0, reference = TideConstituent.O1),
        StoredConstituent(TideConstituent.J1, 4.0, reference = TideConstituent.K1),
        StoredConstituent(TideConstituent.M4, 136.47406850713315),
        StoredConstituent(TideConstituent.MS4, 26.736041999999998),
        StoredConstituent(TideConstituent.MN4, 13.468864),
        StoredConstituent(TideConstituent.M6, 24.3),
        StoredConstituent(TideConstituent.MK3, 8.200000000000001),
        StoredConstituent(TideConstituent.MF, 22.892971338388346),
        StoredConstituent(TideConstituent.MM, 16.035367287535355),
        StoredConstituent(TideConstituent.SA, 123.259248),
        StoredConstituent(TideConstituent.SSA, 82.96134099999999),
    )

    private val storedByConstituent = storedConstituents.associateBy { it.constituent }

    /**
     * @return the harmonics interpolated from the closest tide gauges and ocean model points, or null if there are
     * none near the location
     */
    suspend fun getHarmonics(location: Coordinate): TideModelResult? = onIO {
        val file = model.get() ?: return@onIO null
        val neighbors = file.getNumberProperty("neighbors")?.toInt() ?: return@onIO null
        val power = file.getNumberProperty("distance_power")?.toFloat() ?: return@onIO null
        val searchMeters = (file.getNumberProperty("search_km") ?: return@onIO null) * METERS_PER_KILOMETER
        val riverReachMeters = ((file.getNumberProperty("river_reach_km") ?: 0.0) * METERS_PER_KILOMETER).toFloat()

        val points = file.getNearbyPoints(location, searchMeters)
            .filter { !it.isRiver() || it.distanceMeters <= riverReachMeters }
            .take(neighbors)
        val closest = points.firstOrNull() ?: return@onIO null

        val weights = points.map { 1f / max(it.distanceMeters, MIN_POINT_METERS).pow(power) }
        val totalWeight = weights.sum()
        val readPoints = points.map { read(it) }

        val harmonics = storedConstituents.mapNotNull { stored ->
            var average = ComplexNumber(0f, 0f)
            for (i in points.indices) {
                average += (readPoints[i][stored.constituent] ?: return@mapNotNull null) * (weights[i] / totalWeight)
            }
            (average * (1 / CENTIMETERS_PER_METER)).toHarmonic(stored.constituent)
        }
        TideModelResult(closest.location, MinorTideInference.infer(harmonics))
    }

    suspend fun clearCache() {
        model.clearCache()
    }

    private fun NearbyGeoPoint.isRiver(): Boolean {
        return (getValue("river") ?: 0f) > 0f
    }

    private fun read(point: NearbyGeoPoint): Map<TideConstituent, ComplexNumber> {
        val stored = storedConstituents.mapNotNull { constituent ->
            constituent.read(point)?.let { constituent.constituent to it }
        }.toMap()
        return stored.mapValues { (constituent, phasor) ->
            val reference = storedByConstituent.getValue(constituent).reference
            if (reference == null) phasor else phasor * stored.getValue(reference)
        }
    }

}
