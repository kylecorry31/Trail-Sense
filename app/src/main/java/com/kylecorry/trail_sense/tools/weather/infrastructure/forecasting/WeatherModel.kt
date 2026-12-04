package com.kylecorry.trail_sense.tools.weather.infrastructure.forecasting

import com.kylecorry.sol.science.meteorology.clouds.CloudGenus
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.sol.units.Distance
import com.kylecorry.sol.units.Pressure
import com.kylecorry.sol.units.Reading
import com.kylecorry.trail_sense.tools.weather.domain.ForecastSensitivity
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.ForecastCondition
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.ForecastPeriod
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.LocalClimate
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.PressureTendencyCalculator.getPressureDifference
import com.kylecorry.trail_sense.tools.weather.domain.forecasting.WeatherCondition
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
        val stormAlert = chances.getValue("storm_alert")
        return WeatherModelPrediction(
            time,
            WINDOWS.map { getPeriod(chances, it, time) },
            stormAlert.chance.takeIf { isPredicted(stormAlert, stormSensitivity) }
        )
    }

    private fun loadNetworksAndPredict(features: List<Float>, isSkyLogged: Boolean): Map<String, ModelChance> {
        return NETWORKS.flatMap { name ->
            val network = networks.open(name).use { WeatherNetwork.read(it) }
            network.predict(features, location.latitude, isSkyLogged).toList()
        }.toMap()
    }

    private fun getPeriod(chances: Map<String, ModelChance>, window: ModelWindow, time: Instant): ForecastPeriod {
        val sky = if (window.hasSky) getSkyCondition(chances, window) else null
        val events = EVENTS.filter { window in it.windows }.mapNotNull { getCondition(chances, it, window) }
        return ForecastPeriod(time.plus(window.start), time.plus(window.end), listOfNotNull(sky) + events)
    }

    private fun getCondition(
        chances: Map<String, ModelChance>,
        event: ModelEvent,
        window: ModelWindow
    ): ForecastCondition? {
        val chance = chances.getValue(event.output(window.name))
        if (!isPredicted(chance)) {
            return null
        }
        val alternative = event.alternative
        val isAlternative = alternative != null && isPredicted(chances.getValue(alternative.output(window.name)))
        val condition = if (isAlternative) alternative.condition else event.condition
        return ForecastCondition(condition, chance.chance)
    }

    private fun getSkyCondition(chances: Map<String, ModelChance>, window: ModelWindow): ForecastCondition {
        val atLeast = CLOUD_BINS.runningFold(1f) { previous, bin ->
            min(previous, chances.getValue("cloud_${window.name}_bin$bin").chance)
        }
        val exactly = atLeast.zipWithNext { cover, more -> cover - more } + atLeast.last()
        val (condition, chance) = SKY_CONDITIONS.zip(exactly).maxBy { it.second }
        return ForecastCondition(condition, chance)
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
        private val SKY_CONDITIONS = listOf(
            WeatherCondition.Clear,
            WeatherCondition.PartlyCloudy,
            WeatherCondition.MostlyCloudy,
            WeatherCondition.Overcast
        )
        private val SOON = ModelWindow("0_3h", Duration.ZERO, Duration.ofHours(3), hasSky = true)
        private val LATER = ModelWindow("3_12h", Duration.ofHours(3), Duration.ofHours(12), hasSky = false)
        private val DISTANT = ModelWindow("12_24h", Duration.ofHours(12), Duration.ofHours(24), hasSky = true)
        private val WINDOWS = listOf(SOON, LATER, DISTANT)
        private val NEXT_12_HOURS = listOf(SOON, LATER)
        private val EVENTS = listOf(
            ModelEvent(
                WeatherCondition.Rain,
                WINDOWS,
                ModelAlternative(WeatherCondition.Snow) { "snow_$it" }
            ) { "wet_$it" },
            ModelEvent(WeatherCondition.Wind, NEXT_12_HOURS) { "wind_${it}_bin1" },
            ModelEvent(WeatherCondition.Thunder, NEXT_12_HOURS) { "thunder_$it" }
        )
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
    }

    /**
     * @param name the window's output suffix, such as "0_3h"
     * @param start the offset from the time the forecast is made
     */
    private data class ModelWindow(val name: String, val start: Duration, val end: Duration, val hasSky: Boolean)

    /**
     * @param windows the windows the network has an output for
     */
    private class ModelEvent(
        val condition: WeatherCondition,
        val windows: List<ModelWindow>,
        val alternative: ModelAlternative? = null,
        val output: (String) -> String
    )

    /**
     * @param condition what the event is instead when this output is predicted for the window
     */
    private class ModelAlternative(val condition: WeatherCondition, val output: (String) -> String)
}
