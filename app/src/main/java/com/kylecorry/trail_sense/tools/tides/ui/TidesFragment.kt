package com.kylecorry.trail_sense.tools.tides.ui

import android.annotation.SuppressLint
import android.view.View
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.navigation.fragment.findNavController
import com.kylecorry.andromeda.core.system.Resources
import com.kylecorry.andromeda.core.ui.setCompoundDrawables
import com.kylecorry.andromeda.core.ui.useService
import com.kylecorry.andromeda.fragments.useBackgroundCallback
import com.kylecorry.andromeda.fragments.useBackgroundEffect
import com.kylecorry.andromeda.fragments.useBackgroundMemo
import com.kylecorry.andromeda.views.chart.Chart
import com.kylecorry.andromeda.views.list.AndromedaListView
import com.kylecorry.sol.science.oceanography.Tide
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.CustomUiUtils
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.shared.extensions.TrailSenseReactiveFragment
import com.kylecorry.trail_sense.shared.extensions.useResumeEffect
import com.kylecorry.trail_sense.shared.sensors.LocationSubsystem
import com.kylecorry.trail_sense.shared.views.DatePickerView
import com.kylecorry.trail_sense.shared.views.Toolbar
import com.kylecorry.trail_sense.tools.tides.infrastructure.TideService
import com.kylecorry.trail_sense.tools.tides.domain.CurrentTideData
import com.kylecorry.trail_sense.tools.tides.domain.TideLocationKey
import com.kylecorry.trail_sense.tools.tides.domain.TideSource
import com.kylecorry.trail_sense.tools.tides.infrastructure.TidePreferences
import com.kylecorry.trail_sense.tools.tides.infrastructure.commands.CurrentTideCommand
import com.kylecorry.trail_sense.tools.tides.infrastructure.commands.DailyTideCommand
import com.kylecorry.trail_sense.tools.tides.infrastructure.commands.LoadTideSourceCommand
import com.kylecorry.trail_sense.tools.tides.ui.mappers.TideListEntry
import com.kylecorry.trail_sense.tools.tides.ui.mappers.TideListItemMapper
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

class TidesFragment : TrailSenseReactiveFragment(R.layout.fragment_tool_tide, INTERVAL_1_FPS) {

    private fun updateTideList(
        tides: List<Tide>,
        source: TideSource?,
        mapper: TideListItemMapper,
        tideList: AndromedaListView
    ) {
        if (source?.usesHarmonics == true) {
            tideList.setItems(tides.map { TideListEntry(it, isEstimated = true) }, mapper)
            return
        }

        val entries = tides.map {
            val enteredTide = source?.tides?.firstOrNull { entered -> entered.time.toInstant() == it.time.toInstant() }
            TideListEntry(it.copy(height = enteredTide?.height), isEstimated = enteredTide == null)
        }

        tideList.setItems(entries, mapper)
    }

    override fun update() {
        val context = useAndroidContext()
        val tideTitle = useView<Toolbar>(R.id.tide_title)
        val loading = useView<View>(R.id.loading)
        val tideListDate = useView<DatePickerView>(R.id.tide_list_date)
        val chartView = useView<Chart>(R.id.chart)
        val disclaimer = useView<TextView>(R.id.tide_disclaimer)
        val tideList = useView<AndromedaListView>(R.id.tide_list)
        val rightButton = tideTitle.rightButton
        val locationSubsystem = useMemo(context) { LocationSubsystem.getInstance(context) }
        val (location, setLocation) = useState(TideLocationKey.of(locationSubsystem.location))
        val (isUpdatingLocation, setUpdatingLocation) = useState(false)
        // WHY: The tide service briefly caches the current location, so it is replaced once the location moves
        val tideService = useMemo(context, location) { TideService(context) }
        val currentTideCommand = useMemo(tideService) { CurrentTideCommand(tideService) }
        val dailyTideCommand = useMemo(tideService) { DailyTideCommand(tideService) }
        val loadTideCommand = useMemo(context) { LoadTideSourceCommand(context) }
        val chart = useMemo(chartView) { TideChart(chartView) }
        val (displayDate, setDisplayDate) = useState(LocalDate.now())
        val (source, setSource) = useState<TideSource?>(null)
        val isTideListOpened = useRef(false)
        val isShowingClosest = useRef(false)
        val isLoading = source == null
        val loadTideSource = useBackgroundCallback(
            context,
            loadTideCommand,
            locationSubsystem,
            setLocation,
            setSource
        ) {
            val tidePrefs = TidePreferences(context)
            // WHY: Loading clears a picked tide, so this has to be read first
            isShowingClosest.current = tidePrefs.showNearestTide && tidePrefs.lastTide == null
            var loaded = loadTideCommand.execute()
            // WHY: Without a previous location there is nothing to show until the GPS responds
            if (loaded.isAutomaticNearbyTide && locationSubsystem.location == Coordinate.zero) {
                locationSubsystem.updateLocation()
                setLocation(TideLocationKey.of(locationSubsystem.location))
                if (isShowingClosest.current) {
                    loaded = loadTideCommand.execute(useLast = false)
                }
            }
            currentCoroutineContext().ensureActive()
            setSource(loaded)
        }
        val daily = useBackgroundMemo(
            source,
            displayDate,
            dailyTideCommand,
            lifecycleHookTrigger.onResume(),
            cancelWhenRerun = true
        ) {
            source?.let { dailyTideCommand.execute(it, displayDate) }
        }
        val current = useBackgroundMemo(
            source,
            displayDate,
            currentTideCommand,
            lifecycleHookTrigger.onResume(),
            frequency(Duration.ofMinutes(1)),
            cancelWhenRerun = true
        ) {
            source?.let { currentTideCommand.execute(it) }
        }
        val hasPredictions = daily?.hasPredictions != false
        val mapper = useMemo(context, source) {
            TideListItemMapper(context)
        }

        useBackgroundEffect(
            context,
            source,
            loadTideCommand,
            locationSubsystem,
            setSource,
            setLocation,
            setUpdatingLocation,
            lifecycleHookTrigger.onResume(),
            cancelWhenRerun = true
        ) {
            val followsClosest = isShowingClosest.current && TidePreferences(context).showNearestTide
            val usesLocation = followsClosest || source?.isAutomaticNearbyTide == true
            if (source != null && usesLocation && locationSubsystem.isLocationStale) {
                setUpdatingLocation(true)
                try {
                    locationSubsystem.updateLocation()
                    setLocation(TideLocationKey.of(locationSubsystem.location))
                    if (followsClosest) {
                        setSource(loadTideCommand.execute(useLast = false))
                    }
                } finally {
                    setUpdatingLocation(false)
                }
            }
        }

        // WHY: The state is kept while on the back stack, so a tide picked or saved in the list has to be loaded
        useEffect(tideTitle, setSource) {
            if (isTideListOpened.current) {
                isTideListOpened.current = false
                setSource(null)
            }
        }

        useEffect(rightButton) {
            rightButton.setOnClickListener {
                isTideListOpened.current = true
                findNavController().navigate(R.id.action_tides_to_tideList)
            }
        }

        useEffect(loading, tideList, isLoading) {
            loading.isVisible = isLoading
            if (isLoading) {
                tideList.setItems(emptyList())
            }
        }

        useEffect(tideListDate, chartView, disclaimer, hasPredictions) {
            tideListDate.isVisible = hasPredictions
            chartView.isVisible = hasPredictions
            disclaimer.isVisible = hasPredictions
        }

        useEffect(tideListDate, setDisplayDate) {
            tideListDate.setOnDateChangeListener {
                setDisplayDate(it)
            }
        }

        useResumeEffect(
            setDisplayDate,
            source,
            loadTideSource
        ) {
            if (source == null) {
                setDisplayDate(LocalDate.now())
                loadTideSource()
            }
        }

        useEffect(tideListDate, displayDate, lifecycleHookTrigger.onResume()) {
            // WHY: Setting the date only triggers a change event if it actually changes
            tideListDate.date = displayDate
        }

        useEffect(
            tideList,
            daily,
            displayDate,
            chart,
            source,
            mapper,
            lifecycleHookTrigger.onResume()
        ) {
            val daily = daily ?: return@useEffect
            chart.plot(daily.waterLevels, daily.waterLevelRange)
            updateTideList(daily.tides, source, mapper, tideList)
        }

        useEffect(chart, daily, displayDate, lifecycleHookTrigger.onResume()) {
            val daily = daily ?: return@useEffect
            val currentLevel = daily.waterLevels.minByOrNull {
                Duration.between(Instant.now(), it.time).abs()
            }
            if (currentLevel != null && displayDate == LocalDate.now()) {
                chart.highlight(currentLevel, daily.waterLevelRange)
            } else {
                chart.removeHighlight()
            }
        }

        useTitle(source, current, hasPredictions, isUpdatingLocation)
    }

    private fun useTitle(
        source: TideSource?,
        current: CurrentTideData?,
        hasPredictions: Boolean,
        isUpdatingLocation: Boolean
    ) {
        val tideTitle = useView<Toolbar>(R.id.tide_title)
        val context = useAndroidContext()
        val formatter = useMemo(context) { TideFormatService(context) }
        val formatService = useService<FormatService>()

        useEffect(tideTitle, current, hasPredictions, formatter, lifecycleHookTrigger.onResume()) {
            if (!hasPredictions) {
                tideTitle.title.text = getString(R.string.no_tides)
                tideTitle.title.setCompoundDrawables(null, null, null, null)
                return@useEffect
            }
            val current = current ?: return@useEffect
            val name = formatter.formatTideType(current.type)
            val waterLevel = if (current.waterLevel != null) {
                " (${formatter.formatHeight(current.waterLevel)})"
            } else {
                ""
            }
            @SuppressLint("SetTextI18n")
            tideTitle.title.text = name + waterLevel
            tideTitle.title.setCompoundDrawables(
                Resources.dp(requireContext(), 24f).toInt(),
                left = if (current.rising) R.drawable.ic_arrow_up else R.drawable.ic_arrow_down
            )
            CustomUiUtils.setImageColor(
                tideTitle.title,
                Resources.androidTextColorSecondary(requireContext())
            )
        }

        useEffect(
            tideTitle,
            source,
            formatter,
            formatService,
            isUpdatingLocation,
            lifecycleHookTrigger.onResume()
        ) {
            val source = source ?: return@useEffect
            tideTitle.subtitle.text = formatService.join(
                formatter.formatSourceName(source),
                getString(R.string.updating_location).takeIf { isUpdatingLocation },
                separator = FormatService.Separator.Dot
            )
        }
    }

}
