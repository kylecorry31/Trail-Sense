package com.kylecorry.trail_sense.tools.tides.ui

import androidx.appcompat.widget.TooltipCompat
import androidx.core.view.ViewCompat
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.navigation.fragment.findNavController
import com.kylecorry.andromeda.core.ui.useService
import com.kylecorry.andromeda.fragments.show
import com.kylecorry.andromeda.fragments.useBackgroundEffect
import com.kylecorry.sol.time.Time.toZonedDateTime
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.databinding.FragmentToolTideBinding
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.shared.extensions.Loaded
import com.kylecorry.trail_sense.shared.extensions.SelectedTime
import com.kylecorry.trail_sense.shared.extensions.TimeSelector
import com.kylecorry.trail_sense.shared.extensions.TrailSenseReactiveFragment
import com.kylecorry.trail_sense.shared.extensions.useBindDatePicker
import com.kylecorry.trail_sense.shared.extensions.useBinding
import com.kylecorry.trail_sense.shared.extensions.useClick
import com.kylecorry.trail_sense.shared.extensions.useConflatedLoaded
import com.kylecorry.trail_sense.shared.extensions.useLoaded
import com.kylecorry.trail_sense.shared.extensions.useRender
import com.kylecorry.trail_sense.shared.extensions.useSelectedTime
import com.kylecorry.trail_sense.shared.sensors.LocationSubsystem
import com.kylecorry.trail_sense.shared.views.HorizontalDragListener
import com.kylecorry.trail_sense.shared.views.ToolHeaderView
import com.kylecorry.trail_sense.tools.tides.domain.TideLocationKey
import com.kylecorry.trail_sense.tools.tides.domain.TideSource
import com.kylecorry.trail_sense.tools.tides.infrastructure.TidePreferences
import com.kylecorry.trail_sense.tools.tides.infrastructure.TideService
import com.kylecorry.trail_sense.tools.tides.infrastructure.commands.LoadTideSourceCommand
import com.kylecorry.trail_sense.tools.tides.infrastructure.commands.LoadTideTimelineCommand
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

class TidesFragment : TrailSenseReactiveFragment(R.layout.fragment_tool_tide, INTERVAL_1_FPS) {

    override fun update() {
        val binding = useBinding(FragmentToolTideBinding::bind)
        val context = useAndroidContext()
        val locationSubsystem = useMemo(context) { LocationSubsystem.getInstance(context) }
        val (location, setLocation) = useState(TideLocationKey.of(locationSubsystem.location))
        val (source, isUpdatingLocation) = useTideSource(binding, locationSubsystem, setLocation)

        // WHY: Cached predictions depend on the nearby location and local day boundaries
        val loadTimelineCommand = useMemo(context, location, ZoneId.systemDefault()) {
            LoadTideTimelineCommand(TideService(context))
        }

        val selected = useSelectedTime()
        val loadedTimeline = useConflatedLoaded(source, selected.date, location, loadTimelineCommand, resetOnResume) {
            source?.let { loadTimelineCommand.execute(it, selected.date, getDaylightLocation(it, location)) }
        }
        val timeline = (loadedTimeline as? Loaded.Ready)?.value

        val previousScreen = useRef<TidesScreen>(TidesScreen.Loading)
        val screen = useMemo(source, timeline, selected.time, selected.isNow) {
            TidesScreen.from(source, timeline, selected.time, selected.isNow, previousScreen.current)
        }
        previousScreen.current = screen

        useHeader(binding, source, screen, isUpdatingLocation)
        useChart(binding, screen, selected.selector)
        useControls(binding, source, screen, selected, loadTimelineCommand)
    }

    private fun useTideSource(
        binding: FragmentToolTideBinding,
        locationSubsystem: LocationSubsystem,
        setLocation: (Coordinate) -> Unit
    ): Pair<TideSource?, Boolean> {
        val context = useAndroidContext()
        val (isUpdatingLocation, setUpdatingLocation) = useState(false)
        val loadTideCommand = useMemo(context) { LoadTideSourceCommand(context) }
        val isTideListOpened = useRef(false)
        val (tideListVisits, setTideListVisits) = useState(0)
        val loadedSource = useLoaded(context, loadTideCommand, locationSubsystem, setLocation, tideListVisits) {
            val tidePrefs = TidePreferences(context)
            // WHY: Loading clears a picked tide, so this has to be read first
            val isClosest = tidePrefs.showNearestTide && tidePrefs.lastTide == null
            var loaded = loadTideCommand.execute()
            // WHY: Without a previous location there is nothing to show until the GPS responds
            if (loaded.isAutomaticNearbyTide && locationSubsystem.location == Coordinate.zero) {
                locationSubsystem.updateLocation()
                setLocation(TideLocationKey.of(locationSubsystem.location))
                if (isClosest) {
                    loaded = loadTideCommand.execute(useLast = false)
                }
            }
            loaded to isClosest
        }
        val (initialSource, isClosest) =
            (loadedSource as? Loaded.Ready)?.takeUnless { it.isOutdated }?.value ?: (null to false)
        val (updatedSource, setUpdatedSource) = useState<TideSource?>(null)
        val source = updatedSource ?: initialSource

        useBackgroundEffect(
            context,
            source,
            isClosest,
            loadTideCommand,
            locationSubsystem,
            setUpdatedSource,
            setLocation,
            setUpdatingLocation,
            resetOnResume,
            cancelWhenRerun = true
        ) {
            val followsClosest = isClosest && TidePreferences(context).showNearestTide
            val usesLocation = followsClosest || source?.isAutomaticNearbyTide == true
            if (source != null && usesLocation && locationSubsystem.isLocationStale) {
                setUpdatingLocation(true)
                try {
                    locationSubsystem.updateLocation()
                    setLocation(TideLocationKey.of(locationSubsystem.location))
                    if (followsClosest) {
                        setUpdatedSource(loadTideCommand.execute(useLast = false))
                    }
                } finally {
                    setUpdatingLocation(false)
                }
            }
        }

        // WHY: The state is kept while on the back stack, so a tide picked or saved in the list has to be loaded
        useEffect(binding) {
            if (isTideListOpened.current) {
                isTideListOpened.current = false
                setUpdatedSource(null)
                setTideListVisits(tideListVisits + 1)
            }
        }

        val openTideList = {
            isTideListOpened.current = true
            findNavController().navigate(R.id.action_tides_to_tideList)
        }
        useClick(binding.tideSource) { openTideList() }
        useClick(binding.chooseTideBtn) { openTideList() }

        return source to isUpdatingLocation
    }

    private fun useHeader(
        binding: FragmentToolTideBinding,
        source: TideSource?,
        screen: TidesScreen,
        isUpdatingLocation: Boolean
    ) {
        val context = useAndroidContext()
        val formatter = useService<FormatService>()
        val tideFormatter = useMemo(context) { TideFormatService(context) }
        val header = binding.tideHeader

        useRender(source) {
            binding.tideSource.text = it?.let(tideFormatter::formatSourceName) ?: getString(R.string.tides)
        }

        useRender(screen) {
            header.isInvisible = it is TidesScreen.Loading
            binding.tideLoading.isVisible = it is TidesScreen.Loading
            binding.chooseTideBtn.isVisible = it is TidesScreen.NoTides

            when (it) {
                TidesScreen.Loading -> Unit

                is TidesScreen.NoTides -> {
                    header.showPhrase(getString(R.string.no_tides))
                    header.status = getString(R.string.no_tide_data)
                }

                is TidesScreen.Ready -> renderTide(header, it, formatter, tideFormatter)
            }
        }

        useRender(screen to isUpdatingLocation) {
            header.note = formatter.join(
                (screen as? TidesScreen.Ready)?.let { formatNote(formatter, it) },
                getString(R.string.updating_location).takeIf { isUpdatingLocation },
                separator = FormatService.Separator.Dot
            )
        }
    }

    private fun useChart(binding: FragmentToolTideBinding, screen: TidesScreen, selector: TimeSelector) {
        val formatter = useService<FormatService>()
        val water = binding.tideWater
        val curve = binding.tideCurve

        useEffect(binding) {
            val scaleArea = binding.tideScaleArea
            scaleArea.addOnLayoutChangeListener { _, _, top, _, bottom, _, _, _, _ ->
                water.setScaleBounds(top.toFloat(), bottom.toFloat())
            }
            water.setScaleBounds(scaleArea.top.toFloat(), scaleArea.bottom.toFloat())
        }

        useEffect(binding, selector) {
            var isDragging = false
            water.setOnTouchListener(
                HorizontalDragListener(
                    water,
                    onDragEnd = {
                        if (isDragging) {
                            isDragging = false
                            selector.snapToNow()
                        }
                    },
                    onDrag = { _, distance ->
                        isDragging = true
                        val hours = -distance / water.width * TideCurveView.VISIBLE_HOURS
                        selector.select(selector.latest.plusMillis((hours * MILLIS_PER_HOUR).toLong()))
                    }
                )
            )
            curve.onTimeStep = { selector.select(selector.latest.plus(it)) }
        }

        useRender(screen) {
            curve.isInvisible = it !is TidesScreen.Ready
            if (it !is TidesScreen.Ready) {
                water.clear()
                return@useRender
            }
            water.showWater(it.level, it.timeline.waterLevelRange, it.hasHeight)
            curve.showTides(it.timeline, it.time)
            ViewCompat.setStateDescription(curve, formatTime(formatter, it.time))
        }

        val lastTide = useRef<TidesScreen.Ready?>(null)
        useEffect(screen) {
            val tide = screen as? TidesScreen.Ready ?: return@useEffect
            if (lastTide.current?.let(tide::isMovedByUser) == true) {
                water.makeWaves()
            }
            lastTide.current = tide
        }
    }

    private fun useControls(
        binding: FragmentToolTideBinding,
        source: TideSource?,
        screen: TidesScreen,
        selected: SelectedTime,
        loadTimelineCommand: LoadTideTimelineCommand
    ) {
        val hasTides = screen is TidesScreen.Ready

        useBindDatePicker(binding.tideListDate, selected, resetOnResume)

        useEffect(binding) {
            listOf(binding.toolHeaderAction, binding.tideTableBtn).forEach {
                TooltipCompat.setTooltipText(it, it.contentDescription)
            }
        }

        useClick(binding.toolHeaderAction) { selected.selector.select(null) }
        useClick(binding.tideTableBtn, source) {
            TideTableBottomSheet().apply {
                loadTides = { loadTimelineCommand.getTides(it, selected.date, DAYS_IN_TABLE) }
                hasOfficialTides = it.tides.isNotEmpty()
                onTideSelected = { time -> selected.selector.select(time) }
            }.show(this)
        }

        useRender(hasTides) {
            binding.tideListDate.isInvisible = !it
            binding.tideTableBtn.isInvisible = !it
        }
        useRender(hasTides && !selected.isNow) { binding.toolHeaderAction.isInvisible = !it }
    }

    private fun renderTide(
        header: ToolHeaderView,
        screen: TidesScreen.Ready,
        formatter: FormatService,
        tideFormatter: TideFormatService
    ) {
        val direction = screen.nextTide?.let {
            getString(if (it.isHigh) R.string.tide_rising else R.string.tide_falling)
        }
        val nextTide = formatNextTide(formatter, screen)
        if (screen.hasHeight) {
            header.showValue(tideFormatter.formatShortHeight(screen.level))
            header.status = if (screen.isNow) nextTide else formatter.join(direction, nextTide)
        } else {
            header.showPhrase(direction ?: getString(R.string.tide))
            header.status = nextTide?.replaceFirstChar { it.titlecase(Locale.getDefault()) }
        }
    }

    private fun formatNextTide(formatter: FormatService, screen: TidesScreen.Ready): String? {
        val nextTide = screen.nextTide ?: return null
        val timeUntil = screen.timeUntilNextTide ?: return null
        val time = formatter.formatTime(nextTide.time.toInstant(), includeSeconds = false)
        return if (screen.isNow) {
            getString(
                if (nextTide.isHigh) R.string.next_high_tide_in else R.string.next_low_tide_in,
                formatter.formatDuration(timeUntil),
                time
            )
        } else {
            getString(if (nextTide.isHigh) R.string.next_high_tide else R.string.next_low_tide, time)
        }
    }

    private fun formatNote(formatter: FormatService, screen: TidesScreen.Ready): String {
        if (!screen.isNow) {
            return formatTime(formatter, screen.time)
        }
        // WHY: Without a height, the header already shows whether the tide is rising
        val nextTide = screen.nextTide.takeIf { screen.hasHeight }
        return getString(
            when (nextTide?.isHigh) {
                true -> R.string.tide_rising_estimated_now
                false -> R.string.tide_falling_estimated_now
                null -> R.string.tide_estimated_now
            }
        )
    }

    private fun getDaylightLocation(source: TideSource, currentLocation: Coordinate): Coordinate? {
        return (source.location ?: currentLocation).takeIf { it != Coordinate.zero }
    }

    private fun formatTime(formatter: FormatService, time: Instant): String {
        return formatter.formatRelativeDateTime(
            time.toZonedDateTime(),
            abbreviateMonth = true,
            includeSeconds = false
        )
    }

    private companion object {
        const val MILLIS_PER_HOUR = 3600000
        const val DAYS_IN_TABLE = 14L
    }
}
