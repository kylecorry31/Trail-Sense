package com.kylecorry.trail_sense.tools.tides

import androidx.test.platform.app.InstrumentationRegistry
import com.kylecorry.andromeda.core.cache.DependencyRegistry
import com.kylecorry.sol.math.optimization.GoldenSearchExtremaFinder
import com.kylecorry.sol.science.oceanography.Oceanography
import com.kylecorry.sol.science.oceanography.waterlevel.HarmonicWaterLevelCalculator
import com.kylecorry.sol.math.statistics.Statistics
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.shared.io.FileSubsystem
import com.kylecorry.trail_sense.tools.tides.infrastructure.model.TideModel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.LocalDateTime
import java.time.ZonedDateTime
import java.time.ZoneOffset
import kotlin.math.absoluteValue
import kotlin.math.sqrt

/**
 * Scores the model against official high and low tides. Station fixtures are rows of: station ID, latitude, longitude,
 * H (high) or L (low), time (UTC), and height in meters above the station's datum (blank when unknown).
 *
 * Time is scored per tide, matching each official tide to the closest predicted tide of the same type. Height is the
 * model's water level at the official time, compared with the official height after removing one offset per station,
 * because the model's zero is mean sea level while each publisher uses its own datum. Stations whose tide is under
 * [MIN_TIMED_RANGE] meters are left out of the time scores and the relative height scores: their high and low times
 * move by hours with centimeters of noise, and an error as a fraction of a near-zero range means nothing.
 */
class TideModelTest {

    /**
     * Compares the model against the high and low tide times NOAA predicts (March 15-17 of 2020, 2025 and 2030, GMT)
     * at 70 harmonic reference stations spread across the US coasts, Alaska, Hawaii, and the Pacific. Many of the
     * stations are in bays and estuaries, where a global model is least accurate.
     */
    @Test
    fun matchesNoaaPredictions() = checkAgainstStations("noaa_tide_predictions.csv", NOAA_LIMITS)

    @Test
    fun matchesNoaaPredictions2020() = checkAgainstStations("noaa_tide_predictions_2020.csv", NOAA_LIMITS)

    @Test
    fun matchesNoaaPredictions2030() = checkAgainstStations("noaa_tide_predictions_2030.csv", NOAA_LIMITS)

    /**
     * Compares the model against official high and low tide times (March 15-17, 2025, UTC) at stations that are at
     * least 20 km from every coastal gauge the model was built from: NOAA subordinate stations (Pacific islands, Alaska, the
     * Caribbean, and the Galapagos), Canadian Hydrographic Service stations (Arctic, Atlantic, and the British
     * Columbia coast), and Norwegian Mapping Authority points along the Norwegian coast. Their publishers predict
     * them from nearby reference stations, so they test the model's interpolation rather than its gauges. Some tidal
     * river stations (Hartford, Indian Head, Quantico, Cambridge Narrows) have a river gauge in the model within 20 km.
     * Inner fjords and rivers without a gauge are included too, so the limits are looser than for the NOAA reference
     * stations. It also holds tide times from local forecasts at a
     * variety of tide types, locations, and moon phases.
     */
    @Test
    fun matchesGlobalPredictions() =
        checkAgainstStations("global_tide_predictions.csv", GLOBAL_LIMITS)

    /** Hourly water levels NOAA predicts on March 15 of 2020, 2025 and 2030 (UTC) at the same reference stations. */
    @Test
    fun matchesNoaaWaterLevels() = checkWaterLevels("noaa_water_levels.csv", NOAA_LEVEL_LIMITS)

    /** Hourly water levels the Canadian Hydrographic Service predicts on March 15, 2025 (UTC) at the global stations. */
    @Test
    fun matchesGlobalWaterLevels() = checkWaterLevels("global_water_levels.csv", GLOBAL_LEVEL_LIMITS)

    private class Limits(
        val timeMedian: Float,
        val timeQuantile90: Float,
        val within30: Float,
        val within60: Float,
        val timeBias: Float,
        val badTimeStations: Float,
        val tideCountMismatches: Float,
        val heightMedianFraction: Float,
        val heightQuantile90Fraction: Float,
        val heightWithin10Percent: Float,
        val heightQuantile90Meters: Float
    )

    private class LevelLimits(
        val medianFraction: Float,
        val quantile90Fraction: Float,
        val quantile90Meters: Float,
        val poorlyCorrelatedStations: Float
    )

    private class LevelStation(val id: String, val location: Coordinate, val levels: List<Pair<ZonedDateTime, Float>>) {
        val range = levels.maxOf { it.second } - levels.minOf { it.second }
    }

    private class OfficialTide(val isHigh: Boolean, val time: ZonedDateTime, val height: Float?)

    private class Station(val id: String, val location: Coordinate, val tides: List<OfficialTide>) {
        val meanRange = tides.mapNotNull { it.height }.zipWithNext { a, b -> (a - b).absoluteValue }
            .takeIf { it.isNotEmpty() }?.average()?.toFloat()
        val isTimed = meanRange == null || meanRange >= MIN_TIMED_RANGE
    }

    private class StationResult(
        val station: Station,
        val timeErrors: List<Float>,
        val tideCountMatches: Boolean,
        val heightErrors: List<Float>
    )

    private fun checkAgainstStations(fixture: String, limits: Limits) = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        DependencyRegistry.addSingleton(FileSubsystem.getInstance(instrumentation.targetContext))
        val stations =
            loadStations(instrumentation.context.assets.open(fixture).bufferedReader().readLines())

        val results = stations.map { score(it) }
        results.forEach {
            println(
                "Station ${it.station.id} ${it.station.location} range ${it.station.meanRange}: " +
                    "time ${it.timeErrors.map { delta -> delta.toInt() }} " +
                    "height ${it.heightErrors.map { delta -> (delta * 100).toInt() }}"
            )
        }

        val timed = results.filter { it.station.isTimed }
        val timeErrors = timed.flatMap { it.timeErrors }
        val missing = results.sumOf { r -> r.timeErrors.count { it == NO_PREDICTION_MINUTES } }
        val stationBias = median(timed.map { it.timeErrors.average().toFloat() })
        val badStations = timed.count { median(it.timeErrors.map(Float::absoluteValue)) > BAD_STATION_MINUTES }
        val countMismatches = timed.count { !it.tideCountMatches }

        val ranged = results.filter { (it.station.meanRange ?: 0f) >= MIN_TIMED_RANGE && it.heightErrors.isNotEmpty() }
        val heightFractions = ranged.flatMap { r -> r.heightErrors.map { it.absoluteValue / r.station.meanRange!! } }
        val heightMeters = results.flatMap { r -> r.heightErrors.map { it.absoluteValue } }

        val summary = mapOf(
            "stations" to results.size,
            "timed stations" to timed.size,
            "tides" to timeErrors.size,
            "missing" to missing,
            "time median" to median(timeErrors.map { it.absoluteValue }),
            "time p90" to quantile(timeErrors.map { it.absoluteValue }, 0.9f),
            "time within 30" to timeErrors.fractionWithin(30f),
            "time within 60" to timeErrors.fractionWithin(60f),
            "time bias" to stationBias,
            "bad time stations" to badStations / timed.size.toFloat(),
            "tide count mismatches" to countMismatches / timed.size.toFloat(),
            "height median fraction" to median(heightFractions),
            "height p90 fraction" to quantile(heightFractions, 0.9f),
            "height within 10%" to heightFractions.fractionWithin(0.1f),
            "height p90 meters" to quantile(heightMeters, 0.9f)
        )
        summary.forEach { println("Tide ${it.key}: ${it.value}") }

        assertEquals("Missing predictions", 0, missing)
        assertAtMost("time median", median(timeErrors.map { it.absoluteValue }), limits.timeMedian)
        assertAtMost("time p90", quantile(timeErrors.map { it.absoluteValue }, 0.9f), limits.timeQuantile90)
        assertAtLeast("time within 30", timeErrors.fractionWithin(30f), limits.within30)
        assertAtLeast("time within 60", timeErrors.fractionWithin(60f), limits.within60)
        assertAtMost("time bias", stationBias.absoluteValue, limits.timeBias)
        assertAtMost("bad time stations", badStations / timed.size.toFloat(), limits.badTimeStations)
        assertAtMost("tide count mismatches", countMismatches / timed.size.toFloat(), limits.tideCountMismatches)
        if (heightFractions.isNotEmpty()) {
            assertAtMost("height median fraction", median(heightFractions), limits.heightMedianFraction)
            assertAtMost("height p90 fraction", quantile(heightFractions, 0.9f), limits.heightQuantile90Fraction)
            assertAtLeast("height within 10%", heightFractions.fractionWithin(0.1f), limits.heightWithin10Percent)
            assertAtMost("height p90 meters", quantile(heightMeters, 0.9f), limits.heightQuantile90Meters)
        }
    }

    private suspend fun score(station: Station): StationResult {
        val harmonics = TideModel.getHarmonics(station.location)?.harmonics
        if (harmonics == null) {
            return StationResult(station, station.tides.map { NO_PREDICTION_MINUTES }, false, emptyList())
        }
        val calculator = HarmonicWaterLevelCalculator(harmonics)
        val times = station.tides.map { it.time }
        val predicted = Oceanography.getTides(
            calculator,
            times.first().minusHours(12),
            times.last().plusHours(12),
            GoldenSearchExtremaFinder(30.0, 1.0)
        )

        val timeErrors = station.tides.map { official ->
            val closest = predicted.filter { it.isHigh == official.isHigh }
                .minByOrNull { Duration.between(it.time, official.time).abs() }
            closest?.let { Duration.between(it.time, official.time).seconds / 60f } ?: NO_PREDICTION_MINUTES
        }

        val window = Duration.ofMinutes(COUNT_WINDOW_MINUTES)
        val predictedCount = predicted.count { it.time >= times.first() - window && it.time <= times.last() + window }

        return StationResult(station, timeErrors, predictedCount == station.tides.size, heightErrors(station, calculator))
    }

    /** Errors in meters, after removing the station's datum offset (the median difference). */
    private fun heightErrors(station: Station, calculator: HarmonicWaterLevelCalculator): List<Float> {
        if (station.tides.any { it.height == null }) {
            return emptyList()
        }
        val differences = station.tides.map { it.height!! - calculator.calculate(it.time) }
        val datumOffset = median(differences)
        return differences.map { it - datumOffset }
    }

    private fun loadStations(lines: List<String>): List<Station> {
        return lines.filter { it.isNotBlank() }
            .map { it.split(",") }
            .groupBy { it[0] }
            .map { (id, rows) ->
                Station(
                    id,
                    Coordinate(rows[0][1].toDouble(), rows[0][2].toDouble()),
                    rows.map {
                        OfficialTide(
                            it[3] == "H",
                            LocalDateTime.parse(it[4]).atZone(ZoneOffset.UTC),
                            it.getOrNull(5)?.toFloatOrNull()
                        )
                    }
                )
            }
    }

    /**
     * Compares the model's water level curve with the official one. Highs and lows are where the curve is flattest, so
     * timing and shape errors show up here as height errors near mid-tide that the tide checks miss.
     */
    private fun checkWaterLevels(fixture: String, limits: LevelLimits) = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        DependencyRegistry.addSingleton(FileSubsystem.getInstance(instrumentation.targetContext))
        val stations = loadLevelStations(instrumentation.context.assets.open(fixture).bufferedReader().readLines())

        val results = stations.map { station ->
            val harmonics = TideModel.getHarmonics(station.location)?.harmonics
            assertTrue("Missing prediction for ${station.id}", harmonics != null)
            val calculator = HarmonicWaterLevelCalculator(harmonics!!)
            val official = station.levels.map { it.second }
            val modeled = station.levels.map { calculator.calculate(it.first) }
            val datumOffset = official.zip(modeled) { o, m -> o - m }.average().toFloat()
            val errors = official.zip(modeled) { o, m -> o - m - datumOffset }
            val correlation = correlation(official, modeled)
            println(
                "Levels ${station.id} ${station.location} range ${station.range}: correlation $correlation, " +
                    "errors ${errors.map { (it * 100).toInt() }}"
            )
            Triple(station, errors, correlation)
        }

        val ranged = results.filter { it.first.range >= MIN_TIMED_RANGE }
        val fractions = ranged.flatMap { (station, errors) -> errors.map { it.absoluteValue / station.range } }
        val meters = results.flatMap { (_, errors) -> errors.map { it.absoluteValue } }
        val poorlyCorrelated = ranged.count { it.third < MIN_CORRELATION } / ranged.size.toFloat()

        println("Levels stations: ${results.size}, ranged: ${ranged.size}")
        println("Levels median fraction: ${median(fractions)}")
        println("Levels p90 fraction: ${quantile(fractions, 0.9f)}")
        println("Levels p90 meters: ${quantile(meters, 0.9f)}")
        println("Levels poorly correlated stations: $poorlyCorrelated")

        assertAtMost("level median fraction", median(fractions), limits.medianFraction)
        assertAtMost("level p90 fraction", quantile(fractions, 0.9f), limits.quantile90Fraction)
        assertAtMost("level p90 meters", quantile(meters, 0.9f), limits.quantile90Meters)
        assertAtMost("poorly correlated stations", poorlyCorrelated, limits.poorlyCorrelatedStations)
    }

    // WHY: Each water level fixture row is: station ID, latitude, longitude, time (UTC), height in meters
    private fun loadLevelStations(lines: List<String>): List<LevelStation> {
        return lines.filter { it.isNotBlank() }
            .map { it.split(",") }
            .groupBy { it[0] }
            .map { (id, rows) ->
                LevelStation(
                    id,
                    Coordinate(rows[0][1].toDouble(), rows[0][2].toDouble()),
                    rows.map { LocalDateTime.parse(it[3]).atZone(ZoneOffset.UTC) to it[4].toFloat() }
                )
            }
    }

    private fun correlation(a: List<Float>, b: List<Float>): Float {
        val meanA = a.average()
        val meanB = b.average()
        val covariance = a.zip(b) { x, y -> (x - meanA) * (y - meanB) }.sum()
        val varianceA = a.sumOf { (it - meanA) * (it - meanA) }
        val varianceB = b.sumOf { (it - meanB) * (it - meanB) }
        return (covariance / sqrt(varianceA * varianceB)).toFloat()
    }

    private fun median(values: List<Float>) = quantile(values, 0.5f)

    private fun quantile(values: List<Float>, quantile: Float) = Statistics.quantile(values, quantile)

    private fun List<Float>.fractionWithin(limit: Float) = count { it.absoluteValue <= limit } / size.toFloat()

    private fun assertAtMost(name: String, value: Float, limit: Float) {
        assertTrue("$name $value exceeds $limit", value <= limit)
    }

    private fun assertAtLeast(name: String, value: Float, limit: Float) {
        assertTrue("$name $value is below $limit", value >= limit)
    }

    private companion object {
        const val NO_PREDICTION_MINUTES = 360f
        const val MIN_TIMED_RANGE = 0.3f
        const val BAD_STATION_MINUTES = 30f
        const val COUNT_WINDOW_MINUTES = 45L
        const val MIN_CORRELATION = 0.9f
        val NOAA_LEVEL_LIMITS = LevelLimits(
            medianFraction = 0.017f, quantile90Fraction = 0.062f, quantile90Meters = 0.085f,
            poorlyCorrelatedStations = 0.06f
        )
        val GLOBAL_LEVEL_LIMITS = LevelLimits(
            medianFraction = 0.042f, quantile90Fraction = 0.27f, quantile90Meters = 0.52f,
            poorlyCorrelatedStations = 0.25f
        )
        val NOAA_LIMITS = Limits(
            timeMedian = 5f, timeQuantile90 = 25f, within30 = 0.9f, within60 = 0.94f, timeBias = 3f,
            badTimeStations = 0.1f, tideCountMismatches = 0.15f,
            heightMedianFraction = 0.025f, heightQuantile90Fraction = 0.09f, heightWithin10Percent = 0.93f,
            heightQuantile90Meters = 0.1f
        )
        val GLOBAL_LIMITS = Limits(
            timeMedian = 13f, timeQuantile90 = 80f, within30 = 0.74f, within60 = 0.86f, timeBias = 6f,
            badTimeStations = 0.2f, tideCountMismatches = 0.11f,
            heightMedianFraction = 0.06f, heightQuantile90Fraction = 0.28f, heightWithin10Percent = 0.72f,
            heightQuantile90Meters = 0.36f
        )
    }
}
