package com.kylecorry.trail_sense.tools.climate.ui

import android.view.View
import android.widget.TextView
import androidx.annotation.StringRes
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import com.kylecorry.andromeda.alerts.dialog
import com.kylecorry.andromeda.core.system.Resources
import com.kylecorry.andromeda.core.ui.Colors.withAlpha
import com.kylecorry.andromeda.core.ui.useService
import com.kylecorry.andromeda.fragments.show
import com.kylecorry.andromeda.views.chart.Chart
import com.kylecorry.andromeda.views.list.AndromedaListView
import com.kylecorry.andromeda.views.list.ListItem
import com.kylecorry.trail_sense.shared.views.Toolbar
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
import com.kylecorry.sol.units.Temperature
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.shared.andromeda_temp.useFreshBackgroundMemo
import com.kylecorry.trail_sense.shared.extensions.TrailSenseReactiveFragment
import com.kylecorry.trail_sense.shared.extensions.useInsetDividers
import com.kylecorry.trail_sense.shared.sensors.LocationSubsystem
import com.kylecorry.trail_sense.shared.views.DatePickerView
import com.kylecorry.trail_sense.shared.views.LocationElevationPickerBottomSheet
import com.kylecorry.trail_sense.shared.views.SelectableStatCardView
import com.kylecorry.trail_sense.shared.views.chart.ChartMarkerLabelView
import com.kylecorry.trail_sense.shared.views.chart.ChartSlideListener
import com.kylecorry.trail_sense.shared.views.chart.MonthChartAxis
import com.kylecorry.trail_sense.shared.views.chart.data.MarkerChartLayer
import com.kylecorry.trail_sense.tools.climate.domain.BiologicalActivityType
import com.kylecorry.trail_sense.tools.climate.domain.PhenologyService
import com.kylecorry.trail_sense.tools.climate.infrastructure.ClimateSubsystem
import com.kylecorry.trail_sense.tools.weather.infrastructure.subsystem.WeatherSubsystem
import java.time.LocalDate
import java.time.Month
import java.time.Year
import java.time.ZoneId
import kotlin.math.atan2

class ClimateFragment : TrailSenseReactiveFragment(R.layout.fragment_tool_climate) {

    override fun update() {
        val datePickerInput = useView<DatePickerView>(R.id.display_date)
        val titleView = useView<Toolbar>(R.id.climate_title)
        val chartView = useView<Chart>(R.id.climate_chart)
        val chartSelectionView = useView<ChartMarkerLabelView>(R.id.chart_selection)
        val chartSourceView = useView<TextView>(R.id.chart_source)
        val climateZoneTitleView = useView<TextView>(R.id.climate_zone_title)
        val climateZoneDescriptionView = useView<TextView>(R.id.climate_zone_description)
        val ecologyTitleView = useView<TextView>(R.id.ecology)
        val ecologyDividerView = useView<View>(R.id.ecology_divider)
        val ecologyListView = useView<AndromedaListView>(R.id.ecology_list)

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
        val (selectedChart, setSelectedChart) = useState(ClimateChartType.Temperature)

        val marker = useMemo(chartView, chartSelectionView) {
            MarkerChartLayer(
                Resources.androidTextColorPrimary(chartView.context).withAlpha(90)
            ) {
                chartSelectionView.moveTo(chartView, it)
            }
        }

        val temperatureChart = useMemo(chartView, marker) {
            YearlyTemperatureRangeChart(chartView, marker)
        }

        val precipitationChart = useMemo(chartView, marker) {
            MonthlyPrecipitationChart(chartView, marker)
        }

        val yearlyChart = useMemo(chartView, marker) {
            YearlyClimateChart(chartView, marker)
        }

        val temperatures = useFreshBackgroundMemo(date.year, location, elevation) {
            weatherSubsystem.getTemperatureRanges(
                date.year,
                location,
                elevation,
                calibrated = false
            )
        }

        val precipitation = useFreshBackgroundMemo(location) {
            weatherSubsystem.getMonthlyPrecipitation(location)
        }

        val wind = useFreshBackgroundMemo(date.year, location) {
            getDaysOfYear(date.year).map { it to climateSubsystem.getPrevailingWind(location, it) }
        }

        val cloudCover = useFreshBackgroundMemo(date.year, location) {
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
            useFreshBackgroundMemo(date.year, location, elevation) {
                PhenologyService(weatherSubsystem).getYearlyActiveDays(
                    date.year, location, elevation, calibrated = false
                )
            }

        useEffect(lifecycleHookTrigger.onResume(), datePickerInput, titleView) {
            titleView.subtitle.text = getString(R.string.historic_temperature_years, 30)
            datePickerInput.date = LocalDate.now()
            datePickerInput.setOnDateChangeListener {
                setDate(it)
            }
        }

        useEffect(titleView, location, elevation, locationSubsystem) {
            titleView.rightButton.contentDescription = getString(R.string.location)
            titleView.rightButton.setOnClickListener {
                val sheet = LocationElevationPickerBottomSheet()
                sheet.location = location
                sheet.elevation = elevation
                sheet.onLocationChange = { setLocation(it ?: locationSubsystem.location) }
                sheet.onElevationChange = { setElevation(it ?: locationSubsystem.elevation) }
                sheet.show(this)
            }
        }

        useEffect(date, datePickerInput) {
            datePickerInput.date = date
        }

        val temperatureText = useMemo(temperatures, date, temperatureUnits) {
            temperatures?.firstOrNull { it.first == date }?.second?.let {
                getString(
                    R.string.slash_separated_pair,
                    formatter.formatTemperature(it.end.convertTo(temperatureUnits)),
                    formatter.formatTemperature(it.start.convertTo(temperatureUnits))
                )
            }
        }

        val precipitationText = useMemo(precipitation, date.month, precipitationDistanceUnits) {
            precipitation?.get(date.month)?.let {
                formatter.formatDistance(
                    it.convertTo(precipitationDistanceUnits),
                    if (precipitationDistanceUnits.isMetric) 0 else 1
                )
            }
        }

        val windText = useMemo(wind, date) {
            wind?.firstOrNull { it.first == date }?.second?.let {
                getString(
                    R.string.climate_wind_value,
                    formatter.formatSpeed(it.magnitude()),
                    formatter.formatDirection(getWindSourceDirection(it))
                )
            }
        }

        val cloudCoverText = useMemo(cloudCover, date) {
            cloudCover?.firstOrNull { it.first == date }?.second?.let {
                formatter.formatPercentage(it * 100)
            }
        }

        val stats = listOf(
            ClimateStat(
                ClimateChartType.Temperature,
                useView(R.id.temperature_card),
                R.string.temperature,
                temperatureText
            ),
            ClimateStat(
                ClimateChartType.Precipitation,
                useView(R.id.precipitation_card),
                R.string.weather_precipitation,
                precipitationText
            ),
            ClimateStat(
                ClimateChartType.Wind,
                useView(R.id.wind_card),
                R.string.weather_wind,
                windText
            ),
            ClimateStat(
                ClimateChartType.Clouds,
                useView(R.id.clouds_card),
                R.string.clouds,
                cloudCoverText
            )
        )

        useEffect(stats, selectedChart) {
            stats.forEach { stat ->
                stat.card.show(stat.value ?: getString(R.string.dash), getString(stat.name))
                stat.card.isChecked = stat.type == selectedChart
                stat.card.setOnClickListener { setSelectedChart(stat.type) }
            }
        }

        useEffect(chartView, selectedChart, date.year) {
            chartView.setOnTouchListener(ChartSlideListener(chartView) {
                val selectedDate = MonthChartAxis.getDate(it, date.year)
                setDate(
                    if (selectedChart == ClimateChartType.Precipitation) {
                        selectedDate.withDayOfMonth(15)
                    } else {
                        selectedDate
                    }
                )
            })
        }

        useEffect(chartView) {
            chartView.setShouldRerenderEveryCycle(false)
        }

        useEffect(chartSourceView, selectedChart) {
            chartSourceView.setText(
                if (selectedChart == ClimateChartType.Precipitation) {
                    R.string.source_era5
                } else {
                    R.string.source_merra_2
                }
            )
        }

        useEffect(stats, selectedChart, date, chartView, chartSelectionView) {
            val value = stats.first { it.type == selectedChart }.value
            chartView.isInvisible = value == null
            chartSelectionView.isInvisible = value == null
            value ?: return@useEffect
            if (selectedChart == ClimateChartType.Precipitation) {
                chartSelectionView.show(
                    formatter.formatMonth(date.month, true),
                    getString(R.string.climate_monthly_total, value)
                )
            } else {
                chartSelectionView.show(
                    formatter.formatDate(
                        date.atStartOfDay(ZoneId.systemDefault()),
                        includeWeekDay = false,
                        abbreviateMonth = true,
                        includeYear = false
                    ),
                    value
                )
            }
        }

        useEffect(selectedChart, temperatures, temperatureChart, date, temperatureUnits) {
            if (selectedChart == ClimateChartType.Temperature && temperatures != null) {
                temperatureChart.plot(temperatures, temperatureUnits, date)
            }
        }

        useEffect(
            selectedChart,
            precipitation,
            precipitationChart,
            date.month,
            precipitationDistanceUnits
        ) {
            if (selectedChart == ClimateChartType.Precipitation && precipitation != null) {
                precipitationChart.plot(precipitation, precipitationDistanceUnits, date.month)
            }
        }

        useEffect(selectedChart, wind, yearlyChart, date) {
            if (selectedChart == ClimateChartType.Wind && wind != null) {
                yearlyChart.plot(wind.map { it.first to it.second.magnitude() }, date)
            }
        }

        useEffect(selectedChart, cloudCover, yearlyChart, date) {
            if (selectedChart == ClimateChartType.Clouds && cloudCover != null) {
                yearlyChart.plot(cloudCover, date, maximum = 1f)
            }
        }

        useEffect(climateClassification, climateZoneTitleView, climateZoneDescriptionView) {
            climateZoneTitleView.isInvisible = climateClassification == null
            climateZoneDescriptionView.isInvisible = climateClassification == null
            climateClassification?.let {
                climateZoneTitleView.text = it.first
                climateZoneDescriptionView.text = it.second
            }
        }

        useEffect(ecologyListView) {
            ecologyListView.useInsetDividers(R.dimen.list_divider_inset)
        }

        useEffect(activityPatterns, ecologyTitleView, ecologyDividerView, ecologyListView, formatter) {
            val activities = activityPatterns
                ?.filterValues { it.isNotEmpty() }
                ?.map { getBiologicalActivityName(it.key) to it.value }
                ?.sortedBy { it.first }
                ?: emptyList()

            ecologyTitleView.isVisible = activities.isNotEmpty()
            ecologyDividerView.isVisible = activities.isNotEmpty()
            ecologyListView.isVisible = activities.isNotEmpty()
            ecologyListView.setItems(activities.mapIndexed { index, (name, periods) ->
                ListItem(index.toLong(), name, formatActivity(formatter, periods)) {
                    dialog(name, formatActivity(formatter, periods, true), cancelText = null)
                }
            })
        }
    }

    override fun onPause() {
        super.onPause()
        cleanupEffects()
    }

    private fun getDaysOfYear(year: Int): List<LocalDate> {
        return (1..Year.of(year).length()).map { LocalDate.ofYearDay(year, it) }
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

    private enum class ClimateChartType {
        Temperature,
        Precipitation,
        Wind,
        Clouds
    }

    private data class ClimateStat(
        val type: ClimateChartType,
        val card: SelectableStatCardView,
        @param:StringRes val name: Int,
        val value: String?
    )
}
