package com.kylecorry.trail_sense.tools.climate.ui

import android.widget.TextView
import androidx.core.view.isVisible
import com.kylecorry.andromeda.alerts.dialog
import com.kylecorry.andromeda.core.ui.useService
import com.kylecorry.andromeda.fragments.useBackgroundMemo
import com.kylecorry.andromeda.views.chart.Chart
import com.kylecorry.trail_sense.shared.views.Toolbar
import com.kylecorry.sol.math.MathExtensions.roundPlaces
import com.kylecorry.sol.math.Range
import com.kylecorry.sol.math.Vector2
import com.kylecorry.sol.math.MathExtensions.toDegrees
import com.kylecorry.sol.units.Bearing
import com.kylecorry.sol.units.CompassDirection
import com.kylecorry.sol.science.meteorology.KoppenGeigerClimateGroup
import com.kylecorry.sol.science.meteorology.KoppenGeigerSeasonalPrecipitationPattern
import com.kylecorry.sol.science.meteorology.KoppenGeigerTemperaturePattern
import com.kylecorry.sol.science.meteorology.Meteorology
import com.kylecorry.sol.units.Distance
import com.kylecorry.sol.units.DistanceUnits
import com.kylecorry.sol.units.Speed
import com.kylecorry.sol.units.Temperature
import com.kylecorry.sol.units.TimeUnits
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.shared.Units
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.shared.extensions.TrailSenseReactiveFragment
import com.kylecorry.trail_sense.shared.sensors.LocationSubsystem
import com.kylecorry.trail_sense.shared.views.CoordinateInputView
import com.kylecorry.trail_sense.shared.views.DatePickerView
import com.kylecorry.trail_sense.shared.views.ElevationInputView
import com.kylecorry.trail_sense.tools.climate.domain.BiologicalActivityType
import com.kylecorry.trail_sense.tools.climate.domain.PhenologyService
import com.kylecorry.trail_sense.tools.climate.infrastructure.ClimateSubsystem
import com.kylecorry.trail_sense.tools.weather.infrastructure.subsystem.WeatherSubsystem
import com.kylecorry.luna.hooks.Ref
import java.time.LocalDate
import java.time.Month
import java.time.Year
import kotlin.math.atan2

class ClimateFragment : TrailSenseReactiveFragment(R.layout.fragment_tool_climate) {

    override fun update() {
        val locationInput = useView<CoordinateInputView>(R.id.location)
        val elevationInput = useView<ElevationInputView>(R.id.elevation)
        val datePickerInput = useView<DatePickerView>(R.id.display_date)
        val titleView = useView<Toolbar>(R.id.climate_title)
        val temperatureChartView = useView<Chart>(R.id.temperature_chart)
        val precipitationChartView = useView<Chart>(R.id.precipitation_chart)
        val windChartView = useView<Chart>(R.id.wind_chart)
        val cloudCoverChartView = useView<Chart>(R.id.cloud_cover_chart)
        val climateZoneTitleView = useView<TextView>(R.id.climate_zone_title)
        val climateZoneDescriptionView = useView<TextView>(R.id.climate_zone_description)
        val temperatureTitleView = useView<TextView>(R.id.temperature_title)
        val precipitationTitleView = useView<TextView>(R.id.precipitation_title)
        val windTitleView = useView<TextView>(R.id.wind_title)
        val cloudCoverTitleView = useView<TextView>(R.id.cloud_cover_title)
        val ecologyTitleView = useView<TextView>(R.id.ecology)
        val ecologyDescriptionView = useView<TextView>(R.id.ecology_description)

        val locationSubsystem = useService<LocationSubsystem>()
        val weatherSubsystem = useService<WeatherSubsystem>()
        val climateSubsystem = useService<ClimateSubsystem>()
        val formatter = useService<FormatService>()
        val prefs = useService<UserPreferences>()

        val temperatureUnits = useMemo(prefs) {
            prefs.temperatureUnits
        }
        val distanceUnits = useMemo(prefs) {
            prefs.baseDistanceUnits
        }
        val precipitationDistanceUnits = useMemo(distanceUnits) {
            if (distanceUnits.isMetric) {
                DistanceUnits.Millimeters
            } else {
                DistanceUnits.Inches
            }
        }

        val (date, setDate) = useState(LocalDate.now())
        val (location, setLocation) = useState(locationSubsystem.location)
        val (elevation, setElevation) = useState(locationSubsystem.elevation.convertTo(distanceUnits))
        val dateRef = useRef(date)

        useEffect(date) {
            dateRef.current = date
        }

        val temperatureChart = useMemo(temperatureChartView) {
            YearlyTemperatureRangeChart(temperatureChartView) {
                setDate(it)
            }
        }

        val precipitationChart = useMemo(precipitationChartView) {
            MonthlyPrecipitationChart(precipitationChartView) {
                setDate(dateRef.current.withDayOfMonth(15).withMonth(it.value))
            }
        }

        val windChart = useMemo(windChartView) {
            YearlyClimateChart(windChartView) {
                setDate(it)
            }
        }

        val cloudCoverChart = useMemo(cloudCoverChartView) {
            YearlyClimateChart(cloudCoverChartView) {
                setDate(it)
            }
        }

        val temperatures = useBackgroundMemo(
            date.year,
            location,
            elevation,
            cancelWhenRerun = true
        ) {
            weatherSubsystem.getTemperatureRanges(
                date.year,
                location,
                elevation,
                calibrated = false
            )
        }

        val precipitation = useBackgroundMemo(
            date.year,
            location,
            cancelWhenRerun = true
        ) {
            weatherSubsystem.getMonthlyPrecipitation(location)
        }

        val wind = useBackgroundMemo(date.year, location, cancelWhenRerun = true) {
            getDaysOfYear(date.year).map { it to climateSubsystem.getPrevailingWind(location, it) }
        }

        val cloudCover = useBackgroundMemo(date.year, location, cancelWhenRerun = true) {
            getDaysOfYear(date.year).map { it to climateSubsystem.getCloudCover(location, it) }
        }

        val climateClassification = useMemo(
            temperatures,
            precipitation
        ) {
            if (temperatures == null || precipitation == null) {
                return@useMemo null
            }
            getClimateDescription(temperatures, precipitation)
        }

        val activityPatterns =
            useBackgroundMemo(date.year, location, elevation, cancelWhenRerun = true) {
                PhenologyService(weatherSubsystem).getYearlyActiveDays(
                    date.year, location, elevation, calibrated = false
                )
            }

        useEffectWithCleanup(
            lifecycleHookTrigger.onResume(),
            locationInput,
            elevationInput,
            datePickerInput,
            titleView,
            locationSubsystem
        ) {

            titleView.subtitle.text = getString(R.string.historic_temperature_years, 30)

            val roundedElevation = Distance.from(
                elevation.value.roundPlaces(
                    Units.getDecimalPlaces(distanceUnits)
                ),
                elevation.units
            )
            elevationInput.elevation = roundedElevation
            locationInput.coordinate = location
            datePickerInput.date = LocalDate.now()

            locationInput.setOnCoordinateChangeListener {
                setLocation(it ?: locationSubsystem.location)
            }

            elevationInput.setOnElevationChangeListener {
                setElevation(it ?: locationSubsystem.elevation)
            }

            locationInput.setOnAutoLocationClickListener {
                if (elevationInput.elevation == null) {
                    elevationInput.autofill()
                }
            }

            elevationInput.setOnAutoElevationClickListener {
                if (locationInput.coordinate == null) {
                    locationInput.autofill()
                }
            }

            locationInput.setOnBeaconSelectedListener {
                it.elevation?.let { elevation ->
                    elevationInput.elevation = Distance.meters(elevation).convertTo(distanceUnits)
                }
            }

            datePickerInput.setOnDateChangeListener {
                setDate(it)
            }

            return@useEffectWithCleanup {
                locationInput.pause()
                elevationInput.pause()
            }
        }

        useEffect(date, datePickerInput) {
            datePickerInput.date = date
        }

        useEffect(temperatures, temperatureTitleView, date) {
            val range = temperatures?.firstOrNull { it.first == date }?.second ?: return@useEffect
            val lowValue = formatter.formatTemperature(
                range.start.convertTo(temperatureUnits)
            )
            val highValue = formatter.formatTemperature(
                range.end.convertTo(temperatureUnits)
            )
            temperatureTitleView.text = getString(
                R.string.climate_temperature_amount,
                getString(R.string.slash_separated_pair, highValue, lowValue)
            )
        }

        useEffect(temperatures, temperatureChart, date) {
            temperatures ?: return@useEffect
            temperatureChart.plot(temperatures, temperatureUnits)
            temperatureChart.highlight(date)
        }

        useEffect(precipitation, precipitationTitleView, date) {
            val value = precipitation?.get(date.month)?.convertTo(precipitationDistanceUnits)
                ?: return@useEffect
            val formattedValue = formatter.formatDistance(
                value, if (precipitationDistanceUnits.isMetric) {
                    0
                } else {
                    1
                }
            )
            precipitationTitleView.text =
                getString(R.string.climate_precipitation_amount, formattedValue)
        }

        useEffect(precipitation, precipitationChart, date.month) {
            precipitation ?: return@useEffect
            precipitationChart.plot(precipitation, precipitationDistanceUnits)
            precipitationChart.highlight(date.month)
        }

        useEffect(wind, windTitleView, date) {
            val value = wind?.firstOrNull { it.first == date }?.second ?: return@useEffect
            windTitleView.text = getString(
                R.string.climate_wind_amount,
                formatter.formatSpeed(value.magnitude()),
                formatter.formatDirection(getWindSourceDirection(value))
            )
        }

        useEffect(wind, windChart, date) {
            wind ?: return@useEffect
            windChart.plot(
                wind.map { it.first to toDisplaySpeed(it.second.magnitude(), distanceUnits.isMetric) },
                wind.filter { it.first.dayOfMonth == 15 }.associate {
                    it.first.month to formatter.formatDirection(getWindSourceDirection(it.second))
                }
            )
            windChart.highlight(date)
        }

        useEffect(cloudCover, cloudCoverTitleView, date) {
            val value = cloudCover?.firstOrNull { it.first == date }?.second
            cloudCoverTitleView.text = getString(
                R.string.climate_cloud_cover_amount,
                value?.let { formatter.formatPercentage(it * 100) } ?: getString(R.string.dash)
            )
        }

        useEffect(cloudCover, cloudCoverChart, date) {
            cloudCover ?: return@useEffect
            cloudCoverChart.plot(cloudCover.map { it.first to it.second * 100 }, maximum = 100f)
            cloudCoverChart.highlight(date)
        }

        useEffect(climateClassification, climateZoneTitleView, climateZoneDescriptionView) {
            climateClassification?.let {
                climateZoneTitleView.text = it.first
                climateZoneDescriptionView.text = it.second
            }
        }

        useEffect(activityPatterns, ecologyDescriptionView, formatter) {
            val activeEntries = activityPatterns?.entries
                ?.filter { it.value.isNotEmpty() }
                ?: emptyList()

            ecologyDescriptionView.text = activeEntries
                .sortedBy { getBiologicalActivityName(it.key) }
                .joinToString("\n") {
                    "${getBiologicalActivityName(it.key)}: ${formatActivity(formatter, it.value)}"
                }

            ecologyDescriptionView.isVisible = activeEntries.isNotEmpty()
            ecologyTitleView.isVisible = activeEntries.isNotEmpty()
            ecologyDescriptionView.setOnClickListener {
                val fullText = activeEntries
                    .sortedBy { getBiologicalActivityName(it.key) }
                    .joinToString("\n\n") {
                        "${getBiologicalActivityName(it.key)}\n${
                            formatActivity(
                                formatter,
                                it.value,
                                true
                            )
                        }"
                    }

                dialog(getString(R.string.ecology), fullText, cancelText = null)
            }
        }
    }

    override fun onPause() {
        super.onPause()
        cleanupEffects()
    }

    private fun getDaysOfYear(year: Int): List<LocalDate> {
        return (1..Year.of(year).length()).map { LocalDate.ofYearDay(year, it) }
    }

    private fun toDisplaySpeed(metersPerSecond: Float, isMetric: Boolean): Float {
        val distanceUnits = if (isMetric) DistanceUnits.Kilometers else DistanceUnits.Miles
        return Speed.from(metersPerSecond, DistanceUnits.Meters, TimeUnits.Seconds)
            .convertTo(distanceUnits, TimeUnits.Hours)
            .value
    }

    private fun getWindSourceDirection(wind: Vector2): CompassDirection {
        val towardBearing = atan2(wind.x, wind.y).toDegrees()
        return Bearing.from(towardBearing + 180).direction
    }

    private fun isActivityWrapped(activePeriods: List<Range<LocalDate>>): Boolean {
        if (activePeriods.size != 2) {
            return false
        }

        val first = activePeriods[0]
        val second = activePeriods[1]

        return first.start.dayOfYear == 1 && second.end.month == Month.DECEMBER && second.end.dayOfMonth == 31
    }

    private fun getBiologicalActivityName(activity: BiologicalActivityType): String {
        return when (activity) {
            BiologicalActivityType.FliesAndMosquitoes -> getString(R.string.biting_flies_mosquitoes)
            BiologicalActivityType.Ticks -> getString(R.string.ticks)
        }
    }

    private fun formatActivity(
        formatter: FormatService,
        activity: List<Range<LocalDate>>,
        showTimeOfMonth: Boolean = false
    ): String {
        val start = if (isActivityWrapped(activity)) {
            activity[1].start
        } else {
            activity[0].start
        }

        val end = if (isActivityWrapped(activity)) {
            activity[0].end
        } else {
            activity.last().end
        }

        if (start.month == end.month) {
            return getString(R.string.active_in_month, formatter.formatMonth(start.month))
        }

        if (start.month == Month.JANUARY && start.dayOfMonth < 10 && end.month == Month.DECEMBER && end.dayOfMonth > 20) {
            return getString(R.string.active_all_year)
        }

        return getString(
            R.string.active_period, if (showTimeOfMonth) {
                formatTimeOfMonth(formatter, start)
            } else {
                formatter.formatMonth(start.month)
            }, if (showTimeOfMonth) {
                formatTimeOfMonth(formatter, end)
            } else {
                formatter.formatMonth(end.month)
            }
        )
    }

    private fun formatTimeOfMonth(formatter: FormatService, date: LocalDate): String {
        val month = formatter.formatMonth(date.month)
        return when {
            date.dayOfMonth < 10 -> getString(R.string.early_month, month)
            date.dayOfMonth < 20 -> getString(R.string.mid_month, month)
            else -> getString(R.string.late_month, month)
        }
    }

    private fun getClimateDescription(
        temperatures: List<Pair<LocalDate, Range<Temperature>>>,
        precipitation: Map<Month, Distance>
    ): Pair<String, String> {

        val monthlyAverageTemperatures = temperatures
            .filter { it.first.dayOfMonth == 15 }
            .map { it.first.month to Temperature.celsius((it.second.start.celsius().value + it.second.end.celsius().value) / 2) }
            .toMap()

        val climate = Meteorology.getKoppenGeigerClimateClassification(
            monthlyAverageTemperatures,
            precipitation
        )

        val sentences = mutableListOf<String>()
        sentences.add(
            when (climate.climateGroup) {
                KoppenGeigerClimateGroup.Tropical -> getString(R.string.climate_tropical_description)
                KoppenGeigerClimateGroup.Dry -> getString(R.string.climate_dry_description)
                KoppenGeigerClimateGroup.Temperate -> getString(R.string.climate_temperate_description)
                KoppenGeigerClimateGroup.Continental -> getString(R.string.climate_continental_description)
                KoppenGeigerClimateGroup.Polar -> getString(R.string.climate_polar_description)
            }
        )
        sentences.add(
            when (climate.seasonalPrecipitationPattern) {
                KoppenGeigerSeasonalPrecipitationPattern.Rainforest -> getString(R.string.climate_rainforest_description)
                KoppenGeigerSeasonalPrecipitationPattern.Monsoon -> getString(R.string.climate_monsoon_description)
                KoppenGeigerSeasonalPrecipitationPattern.Savanna -> getString(R.string.climate_savanna_description)
                KoppenGeigerSeasonalPrecipitationPattern.Desert -> getString(R.string.climate_desert_description)
                KoppenGeigerSeasonalPrecipitationPattern.Steppe -> getString(R.string.climate_steppe_description)
                KoppenGeigerSeasonalPrecipitationPattern.DrySummer -> getString(R.string.climate_dry_summer_description)
                KoppenGeigerSeasonalPrecipitationPattern.DryWinter -> getString(R.string.climate_dry_winter_description)
                KoppenGeigerSeasonalPrecipitationPattern.NoDrySeason -> getString(R.string.climate_no_dry_season_description)
                KoppenGeigerSeasonalPrecipitationPattern.Tundra -> getString(R.string.climate_tundra_description)
                KoppenGeigerSeasonalPrecipitationPattern.IceCap -> getString(R.string.climate_ice_cap_description)
                null -> ""
            }
        )
        sentences.add(
            when (climate.temperaturePattern) {
                KoppenGeigerTemperaturePattern.Hot -> getString(R.string.climate_hot_description)
                KoppenGeigerTemperaturePattern.Cold -> getString(R.string.climate_cold_description)
                KoppenGeigerTemperaturePattern.HotSummer -> getString(R.string.climate_hot_summer_description)
                KoppenGeigerTemperaturePattern.WarmSummer -> getString(R.string.climate_warm_summer_description)
                KoppenGeigerTemperaturePattern.ColdSummer -> getString(R.string.climate_cold_summer_description)
                KoppenGeigerTemperaturePattern.VeryColdWinter -> getString(R.string.climate_very_cold_winter_description)
                null -> ""
            }
        )

        val name = when {
            climate.seasonalPrecipitationPattern == KoppenGeigerSeasonalPrecipitationPattern.Monsoon -> getString(
                R.string.climate_tropical_monsoon
            )

            climate.seasonalPrecipitationPattern == KoppenGeigerSeasonalPrecipitationPattern.Savanna -> getString(
                R.string.climate_tropical_savanna
            )

            climate.seasonalPrecipitationPattern == KoppenGeigerSeasonalPrecipitationPattern.Rainforest -> getString(
                R.string.climate_tropical_rainforest
            )

            climate.seasonalPrecipitationPattern == KoppenGeigerSeasonalPrecipitationPattern.Desert -> getString(
                R.string.climate_desert
            )

            climate.seasonalPrecipitationPattern == KoppenGeigerSeasonalPrecipitationPattern.Steppe -> getString(
                R.string.climate_steppe
            )

            climate.seasonalPrecipitationPattern == KoppenGeigerSeasonalPrecipitationPattern.Tundra -> getString(
                R.string.climate_tundra
            )

            climate.seasonalPrecipitationPattern == KoppenGeigerSeasonalPrecipitationPattern.IceCap -> getString(
                R.string.climate_ice_cap
            )
            climate.climateGroup == KoppenGeigerClimateGroup.Temperate -> getString(R.string.climate_temperate)
            climate.climateGroup == KoppenGeigerClimateGroup.Continental -> getString(R.string.climate_continental)
            else -> getString(R.string.unknown)
        }

        return name to sentences.filter { it.isNotEmpty() }.joinToString(" ")


    }

}
