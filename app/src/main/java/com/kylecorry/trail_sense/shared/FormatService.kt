package com.kylecorry.trail_sense.shared

import android.annotation.SuppressLint
import android.content.Context
import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.annotation.DrawableRes
import com.kylecorry.andromeda.battery.BatteryHealth
import com.kylecorry.andromeda.core.math.DecimalFormatter
import com.kylecorry.andromeda.core.sensors.Quality
import com.kylecorry.andromeda.core.system.ResourceCache
import com.kylecorry.andromeda.signal.CellNetwork
import com.kylecorry.sol.science.astronomy.moon.MoonTruePhase
import com.kylecorry.sol.science.geography.formatting.CoordinateFormat
import com.kylecorry.sol.science.geography.formatting.DecimalDegreesCoordinateFormat
import com.kylecorry.sol.science.geography.formatting.DegreesDecimalMinutesCoordinateFormat
import com.kylecorry.sol.science.geography.formatting.DegreesMinutesSecondsCoordinateFormat
import com.kylecorry.sol.science.geography.formatting.MGRSCoordinateFormat
import com.kylecorry.sol.science.geography.formatting.OSGBCoordinateFormat
import com.kylecorry.sol.science.geography.formatting.USNGCoordinateFormat
import com.kylecorry.sol.science.geography.formatting.UTMCoordinateFormat
import com.kylecorry.sol.science.meteorology.Precipitation
import com.kylecorry.trail_sense.tools.weather.domain.WeatherCondition
import com.kylecorry.sol.science.shared.Season
import com.kylecorry.sol.time.Time.toEpochMillis
import com.kylecorry.sol.time.Time.toZonedDateTime
import com.kylecorry.sol.units.CompassDirection
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.sol.units.Distance
import com.kylecorry.sol.units.DistanceUnits
import com.kylecorry.sol.units.Pressure
import com.kylecorry.sol.units.PressureUnits
import com.kylecorry.sol.units.Temperature
import com.kylecorry.sol.units.TemperatureUnits
import com.kylecorry.sol.units.TimeUnits
import com.kylecorry.sol.units.Volume
import com.kylecorry.sol.units.VolumeUnits
import com.kylecorry.sol.units.Weight
import com.kylecorry.sol.units.WeightUnits
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.domain.BuiltInCoordinateFormat
import com.kylecorry.trail_sense.shared.domain.Probability
import com.kylecorry.trail_sense.tools.paths.domain.hiking.HikingDifficulty
import com.kylecorry.trail_sense.tools.offline_maps.domain.photo_maps.projections.MapProjectionType
import com.kylecorry.trail_sense.tools.weather.domain.ForecastCondition
import com.kylecorry.trail_sense.tools.weather.domain.ForecastLikelihood
import com.kylecorry.trail_sense.tools.weather.domain.RelativeArrivalTime
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.Month
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToLong

class FormatService private constructor(private val context: Context) {

    private val prefs by lazy { UserPreferences(context) }
    private val strings by lazy { ResourceCache(context.resources) }

    @DrawableRes
    fun getWeatherImage(condition: WeatherCondition?): Int {
        return when (condition) {
            WeatherCondition.Clear -> R.drawable.sunny
            WeatherCondition.PartlyCloudy -> R.drawable.partly_cloudy
            WeatherCondition.MostlyCloudy -> R.drawable.mostly_cloudy
            WeatherCondition.Overcast -> R.drawable.cloudy
            WeatherCondition.Precipitation -> R.drawable.ic_precipitation
            WeatherCondition.Storm -> R.drawable.storm
            WeatherCondition.Wind -> R.drawable.wind
            WeatherCondition.Rain -> R.drawable.light_rain
            WeatherCondition.Snow -> R.drawable.ic_precipitation_snow
            WeatherCondition.Thunderstorm -> R.drawable.storm
            null -> R.drawable.steady
        }
    }

    fun formatWeather(condition: WeatherCondition?): String {
        return when (condition) {
            WeatherCondition.Clear -> strings.getString(R.string.weather_clear)
            WeatherCondition.PartlyCloudy -> strings.getString(R.string.weather_partly_cloudy)
            WeatherCondition.MostlyCloudy -> strings.getString(R.string.weather_mostly_cloudy)
            WeatherCondition.Overcast -> strings.getString(R.string.weather_overcast)
            WeatherCondition.Precipitation -> strings.getString(R.string.weather_precipitation)
            WeatherCondition.Storm -> strings.getString(R.string.weather_storm)
            WeatherCondition.Wind -> strings.getString(R.string.weather_wind)
            WeatherCondition.Rain -> strings.getString(R.string.precipitation_rain)
            WeatherCondition.Snow -> strings.getString(R.string.precipitation_snow)
            WeatherCondition.Thunderstorm -> strings.getString(R.string.weather_thunderstorm)
            null -> strings.getString(R.string.weather_no_change)
        }
    }

    fun formatLikelihood(likelihood: ForecastLikelihood?): String {
        return when (likelihood) {
            ForecastLikelihood.SlightChance -> strings.getString(R.string.weather_likelihood_slight_chance)
            ForecastLikelihood.Chance -> strings.getString(R.string.weather_likelihood_possible)
            ForecastLikelihood.Likely -> strings.getString(R.string.weather_likelihood_likely)
            ForecastLikelihood.Expected, null -> ""
        }
    }

    fun formatLikelihoodAndArrival(likelihood: ForecastLikelihood?, arrival: RelativeArrivalTime?): String {
        val likelihoodText = formatLikelihood(likelihood)
        val arrivalText = formatWeatherArrival(arrival)
        return when {
            likelihoodText.isEmpty() -> arrivalText
            arrivalText.isEmpty() -> likelihoodText
            else -> strings.getString(R.string.weather_likelihood_arrival, likelihoodText, arrivalText)
        }
    }

    fun formatForecastCondition(forecast: ForecastCondition): String {
        val likelihoodAndArrival = formatLikelihoodAndArrival(forecast.likelihood, forecast.arrival).lowercase()
        return "${formatWeather(forecast.condition)} $likelihoodAndArrival".trim()
    }

    fun formatWeatherArrival(arrival: RelativeArrivalTime?): String {
        val soonHours = RelativeArrivalTime.SOON_WINDOW.toHours().toInt()
        val laterHours = RelativeArrivalTime.LATER_WINDOW.toHours().toInt()
        return when (arrival) {
            RelativeArrivalTime.Soon -> strings.getString(R.string.weather_within_hours, soonHours)
            RelativeArrivalTime.Later -> strings.getString(R.string.weather_in_hour_range, soonHours, laterHours)
            RelativeArrivalTime.Distant -> strings.getString(
                R.string.weather_in_hour_range,
                laterHours,
                RelativeArrivalTime.DISTANT_WINDOW.toHours().toInt()
            )

            null -> ""
        }
    }

    fun formatProbability(probability: Probability): String {
        return when (probability) {
            Probability.Never -> strings.getString(R.string.never)
            Probability.Low -> strings.getString(R.string.low)
            Probability.Moderate -> strings.getString(R.string.moderate)
            Probability.High -> strings.getString(R.string.high)
            Probability.Always -> strings.getString(R.string.always)
        }
    }

    fun formatRelativeDateTime(
        time: ZonedDateTime,
        abbreviateMonth: Boolean = false,
        includeSeconds: Boolean = true,
        includeMinutes: Boolean = true
    ): String {
        return formatRelativeDate(
            time.toLocalDate(),
            abbreviateMonth
        ) + " " + formatTime(time.toLocalTime(), includeSeconds, includeMinutes)
    }

    fun formatRelativeDate(date: LocalDate, abbreviateMonth: Boolean = false): String {
        val now = LocalDate.now()

        return when (date) {
            now -> {
                strings.getString(R.string.today)
            }

            now.plusDays(1) -> {
                strings.getString(R.string.tomorrow)
            }

            now.minusDays(1) -> {
                strings.getString(R.string.yesterday)
            }

            else -> {
                DateUtils.formatDateTime(
                    context,
                    date.atStartOfDay().toEpochMillis(),
                    DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_RELATIVE or (if (abbreviateMonth) DateUtils.FORMAT_ABBREV_MONTH else 0)
                )
            }
        }
    }

    fun formatTime(
        time: ZonedDateTime,
        includeSeconds: Boolean = true,
        includeMinutes: Boolean = true
    ): String {
        return formatTime(time.toLocalTime(), includeSeconds, includeMinutes)
    }

    fun formatTime(
        time: Instant,
        includeSeconds: Boolean = true,
        includeMinutes: Boolean = true
    ): String {
        return formatTime(time.toZonedDateTime(), includeSeconds, includeMinutes)
    }

    fun formatTime(
        time: LocalTime,
        includeSeconds: Boolean = true,
        includeMinutes: Boolean = true
    ): String {
        val amPm = !prefs.use24HourTime
        val lZero = prefs.addLeadingZeroToTime
        return if (amPm) {
            time.format(DateTimeFormatter.ofPattern("${if (lZero) "h" else ""}h${if (includeMinutes) ":mm" else ""}${if (includeSeconds) ":ss" else ""} a"))
        } else {
            time.format(DateTimeFormatter.ofPattern("${if (lZero) "H" else ""}H${if (includeMinutes) ":mm" else ""}${if (includeSeconds) ":ss" else ""}"))
        }
    }

    fun formatMonth(
        month: Month,
        short: Boolean = false
    ): String {
        return month.getDisplayName(
            if (short) TextStyle.SHORT else TextStyle.FULL,
            Locale.getDefault()
        )
    }

    fun formatDate(
        date: ZonedDateTime,
        includeWeekDay: Boolean = true,
        abbreviateMonth: Boolean = false
    ): String {
        return DateUtils.formatDateTime(
            context,
            date.toEpochSecond() * 1000,
            DateUtils.FORMAT_SHOW_DATE or (if (includeWeekDay) DateUtils.FORMAT_SHOW_WEEKDAY else 0) or DateUtils.FORMAT_SHOW_YEAR or (if (abbreviateMonth) DateUtils.FORMAT_ABBREV_MONTH else 0)
        )
    }

    fun formatDateTime(
        dateTime: ZonedDateTime,
        relative: Boolean = false,
        abbreviateMonth: Boolean = false
    ): String {
        val date = if (relative) formatRelativeDate(
            dateTime.toLocalDate(),
            abbreviateMonth = abbreviateMonth
        ) else formatDate(
            dateTime,
            false,
            abbreviateMonth
        )
        val time = formatTime(dateTime.toLocalTime(), false)
        return "$date $time"
    }

    fun formatTimeSpan(
        start: ZonedDateTime,
        end: ZonedDateTime,
        relative: Boolean = false
    ): String {
        val startTime = start.toLocalTime()
        val endTime = end.toLocalTime()

        val dateFormatFn =
            if (relative) { date: ZonedDateTime ->
                formatRelativeDate(date.toLocalDate())
            } else { date: ZonedDateTime ->
                formatDate(date)
            }

        return if (start.toLocalDate() == end.toLocalDate()) {
            strings.getString(
                R.string.dash_separated_pair, "${dateFormatFn(start)} ${
                    formatTime(
                        startTime,
                        false
                    )
                }", formatTime(endTime, false)
            )
        } else {
            strings.getString(
                R.string.dash_separated_pair, "${dateFormatFn(start)} ${
                    formatTime(
                        startTime,
                        false
                    )
                }", "${dateFormatFn(end)} ${formatTime(endTime, false)}"
            )
        }

    }

    fun formatElevation(distance: Distance): String {
        val baseDistance = distance.convertTo(prefs.baseDistanceUnits)
        return formatDistance(baseDistance, Units.getDecimalPlaces(baseDistance.units))
    }

    fun formatDistance(
        distance: Distance,
        decimalPlaces: Int = 0,
        strict: Boolean = true
    ): String {
        val formatted = DecimalFormatter.format(distance.value, decimalPlaces, strict)
        return when (distance.units) {
            DistanceUnits.Meters -> strings.getString(R.string.precise_meters_format, formatted)
            DistanceUnits.Kilometers -> strings.getString(
                R.string.precise_kilometers_format,
                formatted
            )

            DistanceUnits.Feet -> strings.getString(R.string.precise_feet_format, formatted)
            DistanceUnits.Miles -> strings.getString(R.string.precise_miles_format, formatted)
            DistanceUnits.NauticalMiles -> strings.getString(
                R.string.precise_nautical_miles_format,
                formatted
            )

            DistanceUnits.Inches -> strings.getString(R.string.precise_inches_format, formatted)
            DistanceUnits.Centimeters -> strings.getString(
                R.string.precise_centimeters_format,
                formatted
            )

            DistanceUnits.Yards -> strings.getString(R.string.yards_format, formatted)
            DistanceUnits.Millimeters -> strings.getString(
                R.string.millimeters_format,
                formatted
            )

            DistanceUnits.Caliber -> strings.getString(R.string.caliber_format, formatted)
        }
    }

    fun formatTime(
        amount: Float,
        units: TimeUnits,
        decimalPlaces: Int = 0,
        strict: Boolean = true
    ): String {
        val formatted = DecimalFormatter.format(amount, decimalPlaces, strict)
        return when (units) {
            TimeUnits.Milliseconds -> strings.getString(R.string.milliseconds_format, formatted)
            TimeUnits.Seconds -> strings.getString(R.string.seconds_format, formatted)
            TimeUnits.Minutes -> strings.getString(R.string.minutes_format, formatted)
            TimeUnits.Hours -> strings.getString(R.string.hours_format, formatted)
            TimeUnits.Days -> strings.getString(R.string.days_format, formatted)
        }
    }

    fun formatVolume(volume: Volume, decimalPlaces: Int = 0, strict: Boolean = true): String {
        val formatted = DecimalFormatter.format(volume.value, decimalPlaces, strict)
        return when (volume.units) {
            VolumeUnits.Liters -> strings.getString(R.string.liter_format, formatted)
            VolumeUnits.Milliliter -> strings.getString(R.string.milliliter_format, formatted)
            VolumeUnits.USCups, VolumeUnits.ImperialCups -> strings.getString(
                R.string.cup_format,
                formatted
            )

            VolumeUnits.USPints, VolumeUnits.ImperialPints -> strings.getString(
                R.string.pint_format,
                formatted
            )

            VolumeUnits.USQuarts, VolumeUnits.ImperialQuarts -> strings.getString(
                R.string.quart_format,
                formatted
            )

            VolumeUnits.USOunces, VolumeUnits.ImperialOunces -> strings.getString(
                R.string.ounces_volume_format,
                formatted
            )

            VolumeUnits.USGallons, VolumeUnits.ImperialGallons -> strings.getString(
                R.string.gallon_format,
                formatted
            )

            VolumeUnits.USTeaspoons, VolumeUnits.ImperialTeaspoons -> strings.getString(
                R.string.teaspooon_format,
                formatted
            )

            VolumeUnits.USTablespoons, VolumeUnits.ImperialTablespoons -> strings.getString(
                R.string.tablespoon_format,
                formatted
            )
        }
    }

    fun formatWeight(weight: Weight, decimalPlaces: Int = 0, strict: Boolean = true): String {
        val formatted = DecimalFormatter.format(weight.value, decimalPlaces, strict)
        return when (weight.units) {
            WeightUnits.Pounds -> strings.getString(R.string.pounds_format, formatted)
            WeightUnits.Ounces -> strings.getString(R.string.ounces_weight_format, formatted)
            WeightUnits.Kilograms -> strings.getString(R.string.kilograms_format, formatted)
            WeightUnits.Grams -> strings.getString(R.string.grams_format, formatted)
            WeightUnits.Milligrams -> strings.getString(R.string.milligrams_format, formatted)
            WeightUnits.Grains -> strings.getString(R.string.grains_format, formatted)
            WeightUnits.Stone -> strings.getString(R.string.stone_format, formatted)
        }
    }

    fun formatDbm(dbm: Int): String {
        return strings.getString(R.string.dbm_format, dbm.toString())
    }

    fun formatPercentage(percent: Float, decimalPlaces: Int = 0, strict: Boolean = true): String {
        val formatted = DecimalFormatter.format(percent, decimalPlaces, strict)
        return strings.getString(R.string.precise_percent_format, formatted)
    }

    fun formatBatteryHealth(batteryHealth: BatteryHealth): String {
        return when (batteryHealth) {
            BatteryHealth.Cold -> strings.getString(R.string.battery_health_cold)
            BatteryHealth.Dead -> strings.getString(R.string.battery_health_dead)
            BatteryHealth.Good -> strings.getString(R.string.quality_good)
            BatteryHealth.Overheat -> strings.getString(R.string.battery_health_overheat)
            BatteryHealth.OverVoltage -> strings.getString(R.string.battery_health_over_voltage)
            BatteryHealth.Unknown -> strings.getString(R.string.unknown)
        }
    }

    fun formatTemperature(
        temperature: Temperature,
        decimalPlaces: Int = 0,
        strict: Boolean = true
    ): String {
        val formatted = DecimalFormatter.format(temperature.value, decimalPlaces, strict)
        return when (temperature.units) {
            TemperatureUnits.Fahrenheit -> strings.getString(
                R.string.precise_temp_f_format,
                formatted
            )

            TemperatureUnits.Celsius -> strings.getString(R.string.precise_temp_c_format, formatted)
        }
    }

    fun formatDegrees(
        degrees: Float,
        decimalPlaces: Int = 0,
        replace360: Boolean = false
    ): String {
        val formatted = DecimalFormatter.format(degrees.toDouble(), decimalPlaces)
        val finalFormatted = if (replace360) formatted.replace("360", "0") else formatted
        return strings.getString(R.string.degree, finalFormatted)
    }

    fun formatDirection(direction: CompassDirection): String {
        return when (direction) {
            CompassDirection.North -> strings.getString(R.string.direction_north)
            CompassDirection.South -> strings.getString(R.string.direction_south)
            CompassDirection.East -> strings.getString(R.string.direction_east)
            CompassDirection.West -> strings.getString(R.string.direction_west)
            CompassDirection.NorthEast -> strings.getString(R.string.direction_north_east)
            CompassDirection.SouthEast -> strings.getString(R.string.direction_south_east)
            CompassDirection.NorthWest -> strings.getString(R.string.direction_north_west)
            CompassDirection.SouthWest -> strings.getString(R.string.direction_south_west)
        }
    }

    fun formatDays(days: Int): String {
        return context.resources.getQuantityString(R.plurals.number_days, days, days)
    }

    fun formatDuration(
        duration: Duration,
        short: Boolean = false,
        includeSeconds: Boolean = false
    ): String {
        val hours = duration.toHours()
        val minutes = duration.toMinutes() % 60
        val seconds = duration.seconds % 60

        val h = strings.getString(R.string.duration_hour_format, hours)
        val m = strings.getString(R.string.duration_minute_format, minutes)
        val s = strings.getString(R.string.duration_second_format, seconds)

        val strs = mutableListOf<String>()

        if (hours > 0) {
            strs.add(h)
        }

        if (minutes > 0 && (!short || hours == 0L)) {
            strs.add(m)
        }

        if (!(strs.size > 0 && seconds == 0L) && seconds >= 0 && includeSeconds && (!short || (hours == 0L && minutes == 0L))) {
            strs.add(s)
        }

        if (strs.isEmpty()) {
            strs.add(m)
        }

        return strs.joinToString(" ")
    }

    fun formatAcceleration(acceleration: Float, decimalPlaces: Int = 0): String {
        val formatted = DecimalFormatter.format(acceleration.toDouble(), decimalPlaces)
        return strings.getString(R.string.acceleration_m_s2_format, formatted)
    }

    fun formatMagneticField(magneticField: Float, decimalPlaces: Int = 0): String {
        val formatted = DecimalFormatter.format(magneticField.toDouble(), decimalPlaces)
        return strings.getString(R.string.magnetic_field_format_precise, formatted)
    }

    fun formatQuality(quality: Quality): String {
        return when (quality) {
            Quality.Poor -> strings.getString(R.string.quality_poor)
            Quality.Moderate -> strings.getString(R.string.moderate)
            Quality.Good -> strings.getString(R.string.quality_good)
            else -> strings.getString(R.string.unknown)
        }
    }

    fun formatPressure(pressure: Pressure, decimalPlaces: Int = 0, strict: Boolean = true): String {
        val symbol = getPressureUnitString(pressure.units)
        val amt = DecimalFormatter.format(pressure.value, decimalPlaces, strict)
        return strings.getString(R.string.pressure_format, amt, symbol)
    }

    fun formatSpeed(metersPerSecond: Float): String {
        val distanceUnits = prefs.distanceUnits
        val isMetric = distanceUnits == UserPreferences.DistanceUnits.Meters
        val speedUnits = if (isMetric) DistanceUnits.Kilometers else DistanceUnits.Miles
        val unitsPerSecond = Distance.from(metersPerSecond, DistanceUnits.Meters).convertTo(speedUnits).value
        val formattedSpeed = DecimalFormatter.format((unitsPerSecond * 60 * 60).toDouble(), 1)
        return if (isMetric) {
            strings.getString(R.string.kilometers_per_hour_format, formattedSpeed)
        } else {
            strings.getString(R.string.miles_per_hour_format, formattedSpeed)
        }
    }

    fun formatPace(metersPerSecond: Float): String {
        if (!metersPerSecond.isFinite() || metersPerSecond <= 0f) {
            return strings.getString(R.string.dash)
        }

        val distanceUnit = if (prefs.distanceUnits == UserPreferences.DistanceUnits.Meters) {
            DistanceUnits.Kilometers
        } else {
            DistanceUnits.Miles
        }
        val metersPerUnit = Distance.from(1f, distanceUnit)
            .convertTo(DistanceUnits.Meters)
            .value
        val duration = Duration.ofSeconds((metersPerUnit / metersPerSecond).roundToLong())
        val minutes = duration.toMinutes()
        val seconds = duration.seconds % 60
        val formattedPace = "$minutes:${seconds.toString().padStart(2, '0')}"
        return strings.getString(
            R.string.slash_separated_pair,
            formattedPace,
            getDistanceUnitName(distanceUnit, short = true)
        )
    }

    val builtInCoordinateFormatMap = mapOf<BuiltInCoordinateFormat, CoordinateFormat>(
        BuiltInCoordinateFormat.DecimalDegrees to DecimalDegreesCoordinateFormat(),
        BuiltInCoordinateFormat.DegreesMinutesSeconds to DegreesMinutesSecondsCoordinateFormat(),
        BuiltInCoordinateFormat.DegreesDecimalMinutes to DegreesDecimalMinutesCoordinateFormat(),
        BuiltInCoordinateFormat.UTM to UTMCoordinateFormat(),
        BuiltInCoordinateFormat.MGRS to MGRSCoordinateFormat(),
        BuiltInCoordinateFormat.OSGB to OSGBCoordinateFormat(),
        BuiltInCoordinateFormat.USNG to USNGCoordinateFormat()
    )

    fun formatLocation(
        location: Coordinate,
        format: BuiltInCoordinateFormat? = null,
        fallbackToDD: Boolean = true
    ): String {
        val formatted =
            builtInCoordinateFormatMap[format ?: prefs.coordinateFormat]?.toString(
                location
            ) ?: "?"
        if (formatted == "?" && fallbackToDD) {
            return builtInCoordinateFormatMap[BuiltInCoordinateFormat.DecimalDegrees]!!.toString(
                location
            )
        }
        return formatted
    }

    fun formatCoordinateType(type: BuiltInCoordinateFormat): String {
        return when (type) {
            BuiltInCoordinateFormat.DecimalDegrees -> strings.getString(R.string.coordinate_format_decimal_degrees)
            BuiltInCoordinateFormat.DegreesDecimalMinutes -> strings.getString(R.string.coordinate_format_degrees_decimal_minutes)
            BuiltInCoordinateFormat.DegreesMinutesSeconds -> strings.getString(R.string.coordinate_format_degrees_minutes_seconds)
            BuiltInCoordinateFormat.UTM -> strings.getString(R.string.coordinate_format_utm)
            BuiltInCoordinateFormat.MGRS -> strings.getString(R.string.coordinate_format_mgrs)
            BuiltInCoordinateFormat.USNG -> strings.getString(R.string.coordinate_format_usng)
            BuiltInCoordinateFormat.OSGB -> strings.getString(R.string.coordinate_format_osgb)
        }
    }

    fun formatElectricalCapacity(capacity: Float): String {
        return strings.getString(
            R.string.battery_capacity_format,
            DecimalFormatter.format(capacity, 0)
        )
    }

    fun formatCurrent(current: Float, decimalPlaces: Int = 0): String {
        return strings.getString(
            R.string.current_format,
            DecimalFormatter.format(current, decimalPlaces)
        )
    }

    fun formatLux(lux: Float, decimalPlaces: Int = 0): String {
        val formatted = DecimalFormatter.format(lux.toDouble(), decimalPlaces)
        return strings.getString(R.string.lux_format, formatted)
    }

    fun formatCandela(candela: Float, decimalPlaces: Int = 0): String {
        val formatted = DecimalFormatter.format(candela.toDouble(), decimalPlaces)
        return strings.getString(R.string.candela_format, formatted)
    }

    fun formatSolarEnergy(energy: Float, decimalPlaces: Int = 1, strict: Boolean = false): String {
        val formatted = DecimalFormatter.format(energy, decimalPlaces, strict)
        return strings.getString(R.string.kwh_per_meter_squared_format, formatted)
    }

    fun formatFileSize(bytes: Long, short: Boolean = true): String {
        return if (short) {
            Formatter.formatShortFileSize(context, bytes)
        } else {
            Formatter.formatFileSize(context, bytes)
        }
    }

    fun sortDistanceUnits(
        units: List<DistanceUnits>,
        metric: Boolean = prefs.baseDistanceUnits == DistanceUnits.Meters
    ): List<DistanceUnits> {
        val metricUnits =
            listOf(DistanceUnits.Centimeters, DistanceUnits.Meters, DistanceUnits.Kilometers)
        return units.sortedBy {
            if (metric) {
                if (metricUnits.contains(it)) 0 else 1
            } else {
                if (metricUnits.contains(it)) 1 else 0
            }
        }
    }

    fun sortWeightUnits(
        units: List<WeightUnits>,
        metric: Boolean = prefs.weightUnits == WeightUnits.Kilograms
    ): List<WeightUnits> {
        val metricUnits =
            listOf(WeightUnits.Grams, WeightUnits.Kilograms)
        return units.sortedBy {
            if (metric) {
                if (metricUnits.contains(it)) 0 else 1
            } else {
                if (metricUnits.contains(it)) 1 else 0
            }
        }
    }

    fun getWeightUnitName(unit: WeightUnits, short: Boolean = false): String {
        if (short) {
            return when (unit) {
                WeightUnits.Pounds -> strings.getString(R.string.pounds_format, "")
                WeightUnits.Ounces -> strings.getString(R.string.ounces_weight_format, "")
                WeightUnits.Kilograms -> strings.getString(R.string.kilograms_format, "")
                WeightUnits.Grams -> strings.getString(R.string.grams_format, "")
                WeightUnits.Milligrams -> strings.getString(R.string.milligrams_format, "")
                WeightUnits.Grains -> strings.getString(R.string.grains_format, "")
                WeightUnits.Stone -> strings.getString(R.string.stone_format, "")
            }.replace(" ", "")
        }
        return when (unit) {
            WeightUnits.Pounds -> strings.getString(R.string.pounds)
            WeightUnits.Ounces -> strings.getString(R.string.ounces_weight)
            WeightUnits.Kilograms -> strings.getString(R.string.kilograms)
            WeightUnits.Grams -> strings.getString(R.string.grams)
            WeightUnits.Milligrams -> strings.getString(R.string.milligrams)
            WeightUnits.Grains -> strings.getString(R.string.grains)
            WeightUnits.Stone -> strings.getString(R.string.stone)
        }
    }

    fun getBulletSpeedUnitName(unit: DistanceUnits, short: Boolean = false): String {
        // WHY: Bullet speed only supports Feet and Meters
        if (short) {
            return when (unit) {
                DistanceUnits.Feet -> context.getString(R.string.speed_format_feet_per_second, "")
                DistanceUnits.Meters -> context.getString(
                    R.string.speed_format_meters_per_second,
                    ""
                )

                else -> ""
            }.replace(" ", "")
        }

        return when (unit) {
            DistanceUnits.Feet -> context.getString(R.string.feet_per_second)
            DistanceUnits.Meters -> context.getString(R.string.meters_per_second)
            else -> ""
        }
    }

    fun getPressureUnitName(unit: PressureUnits): String {
        return when (unit) {
            PressureUnits.Hpa -> strings.getString(R.string.units_hpa)
            PressureUnits.Mbar -> strings.getString(R.string.units_mbar)
            PressureUnits.Inhg -> strings.getString(R.string.units_inhg)
            PressureUnits.Psi -> strings.getString(R.string.units_psi)
            PressureUnits.MmHg -> strings.getString(R.string.units_mmhg)
        }
    }

    fun getTemperatureUnitName(unit: TemperatureUnits, short: Boolean = false): String {
        return if (short) {
            when (unit) {
                TemperatureUnits.Fahrenheit -> strings.getString(R.string.temp_f_short)
                TemperatureUnits.Celsius -> strings.getString(R.string.temp_c_short)
            }
        } else {
            when (unit) {
                TemperatureUnits.Fahrenheit -> strings.getString(R.string.fahrenheit)
                TemperatureUnits.Celsius -> strings.getString(R.string.celsius)
            }
        }
    }

    fun getDistanceUnitName(unit: DistanceUnits, short: Boolean = false): String {
        if (short) {
            return when (unit) {
                DistanceUnits.Meters -> strings.getString(R.string.precise_meters_format, "")
                DistanceUnits.Kilometers -> strings.getString(
                    R.string.precise_kilometers_format,
                    ""
                )

                DistanceUnits.Feet -> strings.getString(R.string.precise_feet_format, "")
                DistanceUnits.Miles -> strings.getString(R.string.precise_miles_format, "")
                DistanceUnits.NauticalMiles -> strings.getString(
                    R.string.precise_nautical_miles_format,
                    ""
                )

                DistanceUnits.Centimeters -> strings.getString(
                    R.string.precise_centimeters_format,
                    ""
                )

                DistanceUnits.Inches -> strings.getString(R.string.precise_inches_format, "")
                DistanceUnits.Yards -> strings.getString(R.string.yards_format, "")
                DistanceUnits.Millimeters -> strings.getString(
                    R.string.millimeters_format,
                    ""
                )

                DistanceUnits.Caliber -> strings.getString(R.string.caliber_format, "")
            }.replace(" ", "")
        }
        return when (unit) {
            DistanceUnits.Meters -> strings.getString(R.string.unit_meters)
            DistanceUnits.Kilometers -> strings.getString(R.string.unit_kilometers)
            DistanceUnits.Feet -> strings.getString(R.string.unit_feet)
            DistanceUnits.Miles -> strings.getString(R.string.unit_miles)
            DistanceUnits.NauticalMiles -> strings.getString(R.string.unit_nautical_miles)
            DistanceUnits.Centimeters -> strings.getString(R.string.unit_centimeters)
            DistanceUnits.Inches -> strings.getString(R.string.unit_inches)
            DistanceUnits.Yards -> strings.getString(R.string.unit_yards)
            DistanceUnits.Millimeters -> strings.getString(R.string.unit_millimeters)
            DistanceUnits.Caliber -> strings.getString(R.string.unit_caliber)
        }
    }

    fun getSpeedUnitName(
        distanceUnit: DistanceUnits,
        timeUnit: TimeUnits,
        short: Boolean = false
    ): String {
        return when (distanceUnit to timeUnit) {
            DistanceUnits.Kilometers to TimeUnits.Hours -> strings.getString(
                R.string.kilometers_per_hour_format,
                ""
            ).replace(" ", "")

            DistanceUnits.Miles to TimeUnits.Hours -> strings.getString(
                R.string.miles_per_hour_format,
                ""
            ).replace(" ", "")

            DistanceUnits.Meters to TimeUnits.Seconds -> strings.getString(
                R.string.speed_format_meters_per_second,
                ""
            ).replace(" ", "")

            else -> throw IllegalArgumentException("Unsupported speed unit: $distanceUnit / $timeUnit")
        }
    }

    fun formatCellNetwork(cellType: CellNetwork?): String {
        return when (cellType) {
            CellNetwork.Nr -> strings.getString(R.string.network_5g)
            CellNetwork.Lte -> strings.getString(R.string.network_4g)
            CellNetwork.Cdma, CellNetwork.Gsm -> strings.getString(R.string.network_2g)
            CellNetwork.Wcdma -> strings.getString(R.string.network_3g)
            else -> strings.getString(R.string.network_no_signal)
        }
    }

    fun formatMoonPhase(phase: MoonTruePhase): String {
        return strings.getString(
            when (phase) {
                MoonTruePhase.FirstQuarter -> R.string.first_quarter
                MoonTruePhase.Full -> R.string.full_moon
                MoonTruePhase.ThirdQuarter -> R.string.third_quarter
                MoonTruePhase.New -> R.string.new_moon
                MoonTruePhase.WaningCrescent -> R.string.waning_crescent
                MoonTruePhase.WaningGibbous -> R.string.waning_gibbous
                MoonTruePhase.WaxingCrescent -> R.string.waxing_crescent
                MoonTruePhase.WaxingGibbous -> R.string.waxing_gibbous
            }
        )
    }

    fun formatSeason(season: Season): String {
        return when (season) {
            Season.Winter -> strings.getString(R.string.season_winter)
            Season.Spring -> strings.getString(R.string.season_spring)
            Season.Summer -> strings.getString(R.string.season_summer)
            Season.Fall -> strings.getString(R.string.season_fall)
        }
    }


    private fun getPressureUnitString(unit: PressureUnits): String {
        return when (unit) {
            PressureUnits.Hpa -> strings.getString(R.string.units_hpa)
            PressureUnits.Mbar -> strings.getString(R.string.units_mbar)
            PressureUnits.Inhg -> strings.getString(R.string.units_inhg_short)
            PressureUnits.Psi -> strings.getString(R.string.units_psi)
            PressureUnits.MmHg -> strings.getString(R.string.units_mmhg_short)
        }
    }

    fun formatPrecipitation(precipitation: Precipitation): String {
        return when (precipitation) {
            Precipitation.Rain -> strings.getString(R.string.precipitation_rain)
            Precipitation.Drizzle -> strings.getString(R.string.precipitation_drizzle)
            Precipitation.Snow -> strings.getString(R.string.precipitation_snow)
            Precipitation.SnowPellets -> strings.getString(R.string.precipitation_snow_pellets)
            Precipitation.Hail -> strings.getString(R.string.precipitation_hail)
            Precipitation.SmallHail -> strings.getString(R.string.precipitation_small_hail)
            Precipitation.IcePellets -> strings.getString(R.string.precipitation_ice_pellets)
            Precipitation.SnowGrains -> strings.getString(R.string.precipitation_snow_grains)
            Precipitation.Lightning -> strings.getString(R.string.lightning)
        }
    }

    fun formatHikingDifficulty(difficulty: HikingDifficulty): String {
        return when (difficulty) {
            HikingDifficulty.Easy -> strings.getString(R.string.easy)
            HikingDifficulty.Moderate -> strings.getString(R.string.moderate)
            else -> strings.getString(R.string.hard)
        }
    }

    fun formatMapProjection(projection: MapProjectionType): String {
        return when (projection) {
            MapProjectionType.Mercator -> strings.getString(R.string.map_projection_mercator)
            MapProjectionType.CylindricalEquidistant -> strings.getString(R.string.map_projection_equidistant)
        }
    }

    fun formatBooleanYesNo(value: Boolean): String {
        return if (value) context.getString(R.string.yes) else context.getString(R.string.no)
    }

    fun join(vararg strings: String?, separator: Separator = Separator.Comma): String {
        val separatorString = when (separator) {
            Separator.Dot -> " • "
            Separator.Comma -> ", "
            Separator.Space -> " "
            Separator.Dash -> " - "
            Separator.NewLine -> "\n"
        }
        return strings.filterNotNull().joinToString(separatorString)
    }

    @DrawableRes
    fun getCompassReferenceIcon(isTrueNorth: Boolean = prefs.compass.useTrueNorth): Int {
        return if (isTrueNorth) {
            R.drawable.ic_star
        } else {
            R.drawable.ic_tool_metal_detector
        }
    }

    enum class Separator {
        Dot,
        Comma,
        Space,
        Dash,
        NewLine
    }

    companion object {
        @SuppressLint("StaticFieldLeak")
        private var instance: FormatService? = null

        @Synchronized
        fun getInstance(context: Context): FormatService {
            if (instance == null) {
                instance = FormatService(context.applicationContext)
            }
            return instance!!
        }
    }

}
