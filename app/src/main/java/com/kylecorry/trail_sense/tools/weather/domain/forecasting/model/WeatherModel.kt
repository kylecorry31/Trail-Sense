package com.kylecorry.trail_sense.tools.weather.domain.forecasting.model

import com.kylecorry.sol.science.meteorology.PressureCharacteristic
import com.kylecorry.sol.science.meteorology.PressureTendency
import com.kylecorry.trail_sense.tools.weather.domain.WeatherCondition
import com.kylecorry.sol.science.meteorology.clouds.CloudGenus
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.sol.units.Distance
import com.kylecorry.sol.units.Pressure
import com.kylecorry.sol.units.Reading
import com.kylecorry.trail_sense.tools.weather.domain.ForecastCondition
import com.kylecorry.trail_sense.tools.weather.domain.ForecastSensitivity
import com.kylecorry.trail_sense.tools.weather.domain.RelativeArrivalTime
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.LocalClimate
import java.time.Duration
import java.time.Instant
import java.time.ZoneOffset
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.min
import kotlin.math.sin

internal class WeatherModel(
    private val climate: LocalClimate,
    private val location: Coordinate,
    private val networks: WeatherNetworkSource,
    private val forecastSensitivity: ForecastSensitivity = ForecastSensitivity.Medium,
    private val stormSensitivity: ForecastSensitivity = ForecastSensitivity.Medium
) {

    /**
     * @param pressures sea level pressures with the atmospheric tide removed, oldest first
     * @return null when the pressure history is too short and no sky is logged
     */
    fun predict(
        pressures: List<Reading<Pressure>>,
        sky: LoggedSky = LoggedSky.none,
        now: Instant = pressures.lastOrNull()?.time ?: Instant.now()
    ): WeatherModelPrediction? {
        val pressureFeatures = getPressureFeatures(pressures)
        if (pressureFeatures == null && !sky.isLogged) {
            return null
        }
        val time = if (pressureFeatures != null) pressures.last().time else now
        val features = getClimateFeatures(time) + getSkyFeatures(sky) + (pressureFeatures ?: NO_PRESSURE_FEATURES)
        val chances = loadNetworksAndPredict(FEATURES.map { features.getValue(it) }, sky.isLogged)
        return WeatherModelPrediction(
            getConditions(chances),
            RelativeArrivalTime.entries.filter { isPredicted(chances.getValue("snow_${it.window}")) }.toSet(),
            isPredicted(chances.getValue("storm_alert"), stormSensitivity)
        )
    }

    private fun loadNetworksAndPredict(features: List<Float>, isSkyLogged: Boolean): Map<String, ModelChance> {
        return NETWORKS.flatMap { name ->
            val network = networks.open(name).use { WeatherNetwork.read(it) }
            network.predict(features, location.latitude, isSkyLogged).toList()
        }.toMap()
    }

    private fun getConditions(chances: Map<String, ModelChance>): List<ForecastCondition> {
        val skies = SKY_ARRIVALS.map { getSkyCondition(chances, it) }
        val events = RelativeArrivalTime.entries.flatMap { arrival ->
            EVENTS.filter { arrival in it.arrivals }.mapNotNull { getCondition(chances, it, arrival) }
        }
        return skies + events
    }

    private fun getCondition(
        chances: Map<String, ModelChance>,
        event: ModelEvent,
        arrival: RelativeArrivalTime
    ): ForecastCondition? {
        val chance = chances.getValue(event.output(arrival.window))
        if (!isPredicted(chance)) {
            return null
        }
        return ForecastCondition(event.condition, chance.chance, arrival)
    }

    private fun getSkyCondition(chances: Map<String, ModelChance>, arrival: RelativeArrivalTime): ForecastCondition {
        val atLeast = CLOUD_BINS.runningFold(1f) { previous, bin ->
            min(previous, chances.getValue("cloud_${arrival.window}_bin$bin").chance)
        }
        val exactly = atLeast.zipWithNext { cover, more -> cover - more } + atLeast.last()
        val (condition, chance) = SKY_CONDITIONS.zip(exactly).maxBy { it.second }
        return ForecastCondition(condition, chance, arrival)
    }

    private fun isPredicted(chance: ModelChance, sensitivity: ForecastSensitivity = forecastSensitivity): Boolean {
        val threshold = chance.thresholds?.get(sensitivity) ?: return false
        return chance.chance >= threshold
    }

    private fun getPressureFeatures(pressures: List<Reading<Pressure>>): Map<String, Float>? {
        val current = pressures.lastOrNull() ?: return null
        val recent = pressures.filter { Duration.between(it.time, current.time) <= HISTORY_WINDOW }
        val historyHours = Duration.between(recent.first().time, current.time).toMillis() / MILLIS_PER_HOUR
        if (historyHours < MINIMUM_HISTORY_HOURS) {
            return null
        }
        return mapOf(
            "pressure_from_standard" to current.value.hpa().value - STANDARD_PRESSURE_HPA,
            "has_pressure" to 1f,
            "pressure_history_hours" to historyHours
        ) +
                DIFFERENCE_HOURS.associate { "pressure_difference_${it}h" to getPressureDifference(recent, it) }
    }

    private fun getClimateFeatures(now: Instant): Map<String, Float> {
        val time = now.atZone(ZoneOffset.UTC)
        val monthPrecipitation = climate.monthlyPrecipitation[time.month]?.millimeters() ?: 0f
        val solarHour = ((time.hour + time.minute / 60f + location.longitude.toFloat() / 15f) % 24 + 24) % 24
        val seasonDay = time.dayOfYear + if (location.latitude < 0) SOUTHERN_SEASON_OFFSET_DAYS else 0f
        val season = 2 * PI.toFloat() * seasonDay / DAYS_PER_YEAR

        return mapOf(
            "solar_hour_sine" to sin(2 * PI.toFloat() * solarHour / 24),
            "solar_hour_cosine" to cos(2 * PI.toFloat() * solarHour / 24),
            "season_sine" to sin(season),
            "season_cosine" to cos(season),
            "low_temperature" to climate.dailyTemperatures.start.celsius().value,
            "high_temperature" to climate.dailyTemperatures.end.celsius().value,
            "log_monthly_precipitation" to ln(1 + monthPrecipitation),
            "prevailing_wind_east" to climate.prevailingWind.x,
            "prevailing_wind_north" to climate.prevailingWind.y,
            "cloud_cover" to climate.cloudCover
        )
    }

    private fun getSkyFeatures(sky: LoggedSky): Map<String, Float> {
        return getSkyFeatures("recent", sky.recent) + getSkyFeatures("earlier", sky.earlier)
    }

    private fun getSkyFeatures(window: String, clouds: Set<CloudGenus?>): Map<String, Float> {
        return (listOf(null) + CloudGenus.entries).associate {
            "${window}_${it?.name?.lowercase() ?: "clear"}" to if (it in clouds) 1f else 0f
        }
    }

    private fun Distance.millimeters(): Float {
        return meters().value * 1000
    }

    companion object {
        private val NETWORKS = listOf("precipitation", "wind", "cloud", "thunder", "storm")
        private val CLOUD_BINS = 1..3
        private val SKY_CONDITIONS = WeatherCondition.entries.filter { it.isSky }
        private val SKY_ARRIVALS = listOf(RelativeArrivalTime.Soon, RelativeArrivalTime.Distant)
        private val NEXT_12_HOURS = listOf(RelativeArrivalTime.Soon, RelativeArrivalTime.Later)
        private val EVENTS = listOf(
            ModelEvent(WeatherCondition.Precipitation, RelativeArrivalTime.entries) { "wet_$it" },
            ModelEvent(WeatherCondition.Storm, NEXT_12_HOURS) { "storm_$it" },
            ModelEvent(WeatherCondition.Wind, NEXT_12_HOURS) { "wind_${it}_bin1" },
            ModelEvent(WeatherCondition.Thunderstorm, NEXT_12_HOURS) { "thunder_$it" }
        )
        private const val TENDENCY_HOURS = 3
        private const val TENDENCY_CHANGE_HPA = 1.5f
        private const val TENDENCY_FAST_CHANGE_HPA = 3.5f
        private const val STANDARD_PRESSURE_HPA = 1013f
        private val HISTORY_WINDOW = Duration.ofHours(48)
        private const val MINIMUM_HISTORY_HOURS = 2f
        private const val SOUTHERN_SEASON_OFFSET_DAYS = 182.5f
        private const val DAYS_PER_YEAR = 365.25f
        private const val MILLIS_PER_HOUR = 3_600_000f
        private val DIFFERENCE_HOURS = listOf(1, 2, 3, 4, 6, 8, 10, 12, 15, 18, 21, 24, 30, 36, 42, 48)
        private val NO_PRESSURE_FEATURES = mapOf(
            "pressure_from_standard" to 0f,
            "has_pressure" to 0f,
            "pressure_history_hours" to 0f
        ) +
                DIFFERENCE_HOURS.associate { "pressure_difference_${it}h" to 0f }

        /**
         * The network inputs in the order they were trained with
         */
        val FEATURES = listOf("pressure_from_standard") +
                DIFFERENCE_HOURS.map { "pressure_difference_${it}h" } +
                listOf(
                    "has_pressure",
                    "pressure_history_hours",
                    "solar_hour_sine",
                    "solar_hour_cosine",
                    "season_sine",
                    "season_cosine",
                    "low_temperature",
                    "high_temperature",
                    "log_monthly_precipitation",
                    "prevailing_wind_east",
                    "prevailing_wind_north",
                    "cloud_cover"
                ) +
                listOf("recent", "earlier").flatMap { window ->
                    listOf(
                        "clear",
                        "cirrus",
                        "cirrocumulus",
                        "cirrostratus",
                        "altocumulus",
                        "altostratus",
                        "nimbostratus",
                        "stratocumulus",
                        "stratus",
                        "cumulus",
                        "cumulonimbus"
                    ).map { "${window}_$it" }
                }

        /**
         * @param pressures sea level pressures with the atmospheric tide removed, oldest first
         * @return the change over the past 3 hours, measured as the network measures it, or the rate of change over
         * a shorter history scaled to 3 hours
         */
        fun getTendency(pressures: List<Reading<Pressure>>): PressureTendency {
            val current = pressures.lastOrNull() ?: return PressureTendency.zero
            val hours = min(
                TENDENCY_HOURS.toFloat(),
                Duration.between(pressures.first().time, current.time).toMillis() / MILLIS_PER_HOUR
            )
            if (hours <= 0f) {
                return PressureTendency.zero
            }
            val change = getPressureDifference(pressures, TENDENCY_HOURS) * TENDENCY_HOURS / hours
            val characteristic = when {
                change <= -TENDENCY_FAST_CHANGE_HPA -> PressureCharacteristic.FallingFast
                change <= -TENDENCY_CHANGE_HPA -> PressureCharacteristic.Falling
                change >= TENDENCY_FAST_CHANGE_HPA -> PressureCharacteristic.RisingFast
                change >= TENDENCY_CHANGE_HPA -> PressureCharacteristic.Rising
                else -> PressureCharacteristic.Steady
            }
            return PressureTendency(characteristic, change)
        }

        /**
         * @param pressures readings oldest first
         * @return the current pressure minus the pressure [hours] ago, interpolated between readings, or from the
         * oldest reading when the history is shorter
         */
        private fun getPressureDifference(pressures: List<Reading<Pressure>>, hours: Int): Float {
            val current = pressures.last()
            val time = current.time.minus(Duration.ofHours(hours.toLong()))
            val nextIndex = pressures.indexOfFirst { !it.time.isBefore(time) }
            val past = if (nextIndex <= 0) {
                pressures.first().value.hpa().value
            } else {
                val before = pressures[nextIndex - 1]
                val after = pressures[nextIndex]
                val span = Duration.between(before.time, after.time).toMillis().toFloat()
                val fraction = Duration.between(before.time, time).toMillis() / span
                before.value.hpa().value + (after.value.hpa().value - before.value.hpa().value) * fraction
            }
            return current.value.hpa().value - past
        }
    }

    private val RelativeArrivalTime.window: String
        get() = when (this) {
            RelativeArrivalTime.Soon -> "0_3h"
            RelativeArrivalTime.Later -> "3_12h"
            RelativeArrivalTime.Distant -> "12_24h"
        }

    /**
     * @param arrivals the windows the network has an output for
     * @param output the output name for a window, such as "0_3h"
     */
    private class ModelEvent(
        val condition: WeatherCondition,
        val arrivals: List<RelativeArrivalTime>,
        val output: (String) -> String
    )
}
