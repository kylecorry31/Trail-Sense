package com.kylecorry.trail_sense.tools.astronomy.ui

import android.graphics.Bitmap
import android.os.Bundle
import androidx.core.view.ViewCompat
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.navigation.fragment.findNavController
import com.google.android.material.divider.MaterialDivider
import com.kylecorry.andromeda.alerts.Alerts
import com.kylecorry.andromeda.alerts.toast
import com.kylecorry.andromeda.core.system.Resources
import com.kylecorry.andromeda.core.ui.Colors
import com.kylecorry.andromeda.core.ui.useService
import com.kylecorry.andromeda.fragments.useBackgroundMemo
import com.kylecorry.andromeda.pickers.CoroutinePickers
import com.kylecorry.luna.concurrency.onDefault
import com.kylecorry.luna.hooks.Ref
import com.kylecorry.luna.text.capitalizeWords
import com.kylecorry.sol.time.Time.toZonedDateTime
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.databinding.ActivityAstronomyBinding
import com.kylecorry.trail_sense.databinding.ViewAstronomyBodyRowBinding
import com.kylecorry.trail_sense.databinding.ViewAstronomyEventRowBinding
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.shared.declination.DeclinationFactory
import com.kylecorry.trail_sense.shared.extensions.CurrentLocation
import com.kylecorry.trail_sense.shared.extensions.Loaded
import com.kylecorry.trail_sense.shared.extensions.SelectedTime
import com.kylecorry.trail_sense.shared.extensions.TrailSenseReactiveFragment
import com.kylecorry.trail_sense.shared.extensions.launchAction
import com.kylecorry.trail_sense.shared.extensions.onTopInset
import com.kylecorry.trail_sense.shared.extensions.useBackPressedCallback
import com.kylecorry.trail_sense.shared.extensions.useBindDatePicker
import com.kylecorry.trail_sense.shared.extensions.useBinding
import com.kylecorry.trail_sense.shared.extensions.useClick
import com.kylecorry.trail_sense.shared.extensions.useConflatedLoaded
import com.kylecorry.trail_sense.shared.extensions.useLatest
import com.kylecorry.trail_sense.shared.extensions.useLocation
import com.kylecorry.trail_sense.shared.extensions.useLocationErrorBanner
import com.kylecorry.trail_sense.shared.extensions.useRender
import com.kylecorry.trail_sense.shared.extensions.useSelectedTime
import com.kylecorry.trail_sense.shared.extensions.useSettings
import com.kylecorry.trail_sense.shared.extensions.useStatusBarIcons
import com.kylecorry.trail_sense.shared.extensions.withCancelableLoading
import com.kylecorry.trail_sense.shared.sensors.SensorService
import com.kylecorry.trail_sense.shared.sensors.gps.GPSSource
import com.kylecorry.trail_sense.shared.sensors.gps.GPSSourceSelector
import com.kylecorry.trail_sense.shared.views.DatePickerView
import com.kylecorry.trail_sense.shared.views.ToolHeaderView
import com.kylecorry.trail_sense.tools.astronomy.domain.AstronomyEvent
import com.kylecorry.trail_sense.tools.astronomy.domain.AstronomyService
import com.kylecorry.trail_sense.tools.astronomy.domain.AstronomyTransition
import com.kylecorry.trail_sense.tools.astronomy.domain.sky.LightStage
import com.kylecorry.trail_sense.tools.astronomy.domain.sky.SkyCalculator
import com.kylecorry.trail_sense.tools.astronomy.domain.sky.SkyEvent
import com.kylecorry.trail_sense.tools.astronomy.ui.sky.AstronomyDetailsFactory
import com.kylecorry.trail_sense.tools.astronomy.ui.sky.DirectionFrame
import com.kylecorry.trail_sense.tools.astronomy.ui.sky.SkyFormatter
import com.kylecorry.trail_sense.tools.astronomy.ui.sky.SkyImageFactory
import com.kylecorry.trail_sense.tools.astronomy.ui.sky.SkyImages
import com.kylecorry.trail_sense.tools.astronomy.ui.sky.SkyTimeline
import com.kylecorry.trail_sense.tools.augmented_reality.ui.ARMode
import com.kylecorry.trail_sense.tools.augmented_reality.ui.AugmentedRealityFragment
import com.kylecorry.trail_sense.tools.tools.infrastructure.Tools
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZonedDateTime
import kotlinx.coroutines.async

class AstronomyFragment : TrailSenseReactiveFragment(R.layout.activity_astronomy) {

    private class DirectionSky(val frame: DirectionFrame, val images: SkyImages, val event: SkyEvent?)

    override fun update() {
        val binding = useBinding(ActivityAstronomyBinding::bind)
        val settings = useSettings {
            AstronomySettings(
                astronomy.viewMode,
                astronomy.sunTimesMode,
                astronomy.centerSunAndMoon,
                astronomy.showAtmosphere,
                isLowPowerModeOn
            )
        }
        val currentLocation = useLocation(resetOnResume)
        val location = useAstronomyLocation(currentLocation)
        val hasNoLocation = location == null && currentLocation.isTimedOut
        val declination = useDeclination(location)
        val selected = useSelectedTime()
        val selector = selected.selector
        val (sheet, setSheet) = useState<AstronomySheet?>(null)

        val sky = useBackgroundMemo(
            location,
            selected.date,
            settings.showsDirection,
            resetOnResume,
            cancelWhenRerun = true
        ) {
            location?.let { SkyCalculator().getSky(it, selected.date, includeStarField = settings.showsDirection) }
        }
        val screen = useMemo(
            sky, location, selected.time, selected.now, selected.isNow, settings, declination, sheet
        ) {
            AstronomyScreen.from(sky, location, selected, settings, declination, sheet)
        }

        val timeBeforeEvent = useRef<Instant?>(null)
        val openEvent = { event: SkyEvent ->
            if (sheet !is AstronomySheet.Event) {
                timeBeforeEvent.current = selected.time.takeUnless { selected.isNow }
            }
            selector.select(event.peak.toInstant())
            setSheet(AstronomySheet.Event(event))
        }
        val closeSheet = {
            if (sheet is AstronomySheet.Event) {
                selector.select(timeBeforeEvent.current)
            }
            setSheet(null)
        }

        val context = useAndroidContext()
        val imageFactory = useMemo(context) { SkyImageFactory(context) }
        val images = useSkyImages(screen, imageFactory)

        useHeader(binding, screen, isLoading = screen == null && !hasNoLocation)
        useRender(hasNoLocation) { binding.astronomyNoLocation.isVisible = it }
        useClick(binding.astronomyRetry, currentLocation.retry)
        useSky(binding, screen, images, selected, settings)
        useDate(binding, location, selected) {
            if (sheet is AstronomySheet.Event) {
                setSheet(null)
            }
        }
        useOverview(binding, screen?.overview, images, imageFactory, openEvent, setSheet)
        useSheet(binding, screen, sheet, closeSheet)

        useClick(binding.button3d, sheet) { openIn3D(selector.latest, it) }
    }

    /**
     * @return the location, or null if the GPS hasn't found the first one
     */
    private fun useAstronomyLocation(current: CurrentLocation): Coordinate? {
        val context = useAndroidContext()
        val usesGPS = useMemo(context, resetOnResume) {
            GPSSourceSelector(context).getSource(useCache = false) == GPSSource.Device
        }
        val location = current.location.takeIf { it != Coordinate.zero || !usesGPS }
        useLocationErrorBanner(current.copy(isTimedOut = current.isTimedOut && location != null), resetOnResume)
        return location
    }

    /**
     * @return the declination to subtract from true north
     */
    private fun useDeclination(location: Coordinate?): Float {
        val prefs = useService<UserPreferences>()
        val sensors = useService<SensorService>()
        return useMemo(location, prefs, sensors, resetOnResume) {
            DeclinationFactory().getDeclinationForNorthReference(prefs, sensors.getGPS(useCache = true))
        }
    }

    private fun useHeader(binding: ActivityAstronomyBinding, screen: AstronomyScreen?, isLoading: Boolean) {
        val header = binding.astronomyHeader
        val (topInset, setTopInset) = useState(0)

        useEffect(header) {
            header.onTopInset {
                header.updatePadding(top = it)
                setTopInset(it)
            }
        }
        useStatusBarIcons(areWhite = topInset > 0 && screen != null)

        useRender(screen) {
            header.isInvisible = it == null
            it?.let { showHeader(header, it) }
        }
        useRender(isLoading) { binding.astronomyLoading.isVisible = it }
    }

    private fun useSky(
        binding: ActivityAstronomyBinding,
        screen: AstronomyScreen?,
        images: SkyImages?,
        selected: SelectedTime,
        settings: AstronomySettings
    ) {
        val skyView = binding.astronomySky
        val chartView = binding.astronomyChart
        val timeline = binding.astronomyTimeline
        val nowButton = binding.astronomyNowBtn
        val selector = selected.selector
        val (isLookingAround, setLookingAround) = useState(false)
        val isTurned = isLookingAround && settings.showsDirection
        val directionSky = useConflatedLoaded(screen, images) {
            if (screen == null || images == null || !screen.settings.showsDirection) {
                null
            } else {
                onDefault { getDirectionSky(screen, images) }
            }
        }

        useEffect(binding, selector) {
            binding.astronomyHeader.addOnLayoutChangeListener { _, _, _, _, bottom, _, _, _, _ ->
                skyView.headerBottom = bottom.toFloat()
                chartView.headerBottom = bottom.toFloat()
            }
            setLookingAround(false)
            skyView.onLookAround = setLookingAround
            for (view in listOf(timeline, chartView)) {
                view.onTimeSelected = selector::select
                view.onTimeSelectEnd = selector::snapToNow
            }
        }
        useClick(nowButton) {
            selector.select(null)
            skyView.faceDefaultDirection()
        }

        useRender(settings) {
            skyView.animateMeteors = !it.isLowPowerModeOn
        }
        useRender(screen) {
            binding.astronomyPanel.isInvisible = it == null
            skyView.isInvisible = it?.settings?.showsDirection != true
            chartView.isInvisible = it?.settings?.showsDirection != false
        }
        useRender(screen to images) { (screen, images) ->
            if (screen != null && images != null) {
                showTimes(binding, screen, images)
            }
        }
        useRender(directionSky) {
            val sky = (it as? Loaded.Ready)?.value ?: return@useRender
            skyView.show(sky.frame, sky.images, sky.event)
        }
        useRender(selected.isNow to isTurned) { (isNow, isTurned) ->
            nowButton.isInvisible = isNow && !isTurned
            val description = getString(if (isNow) R.string.face_default_direction else R.string.back_to_now)
            nowButton.contentDescription = description
            ViewCompat.setTooltipText(nowButton, description)
        }
    }

    private fun useSkyImages(screen: AstronomyScreen?, factory: SkyImageFactory): SkyImages? {
        val eclipse = screen?.let { it.sky.getEclipse(it.time) }
        val interval = if (eclipse == null) MOON_IMAGE_INTERVAL else ECLIPSE_IMAGE_INTERVAL
        val imageTime = screen?.time?.toEpochMilli()?.div(interval.toMillis())
        return useMemo(factory, screen?.sky, eclipse, interval, imageTime) {
            screen?.let { factory.getSky(it.sky, it.time) }
        }
    }

    private fun useDate(
        binding: ActivityAstronomyBinding,
        location: Coordinate?,
        selected: SelectedTime,
        onDateSelected: () -> Unit
    ) {
        val datePicker = binding.displayDate
        val latestLocation = useLatest(location)
        val lastSearch = useRef<AstronomyEvent?>(null)

        useBindDatePicker(datePicker, selected, resetOnResume, onDateSelected)
        useEffect(datePicker) {
            datePicker.searchEnabled = true
            datePicker.setOnSearchListener {
                searchForEvent(latestLocation.current ?: Coordinate.zero, datePicker, lastSearch)
            }
        }
        useRender(location) { datePicker.setDayViewDecorator(it?.let(::AstronomyDayViewDecorator)) }
    }

    private fun useOverview(
        binding: ActivityAstronomyBinding,
        overview: AstronomyOverview?,
        images: SkyImages?,
        imageFactory: SkyImageFactory,
        openEvent: (SkyEvent) -> Unit,
        setSheet: (AstronomySheet?) -> Unit
    ) {
        val latestOpenEvent = useLatest(openEvent)

        useClick(binding.sunRow.root) { setSheet(AstronomySheet.Sun) }
        useClick(binding.moonRow.root) { setSheet(AstronomySheet.Moon) }

        useRender(images) { binding.moonRow.rowIcon.setImageBitmap(it?.moon) }
        useRender(overview) {
            binding.astronomyEvents.removeAllViews()
            it ?: return@useRender
            val sky = it.sky
            val moonTimes = sky.moonDay.times
            binding.sunRow.rowIcon.setImageResource(R.drawable.ic_sun)
            showBody(binding.sunRow, getString(R.string.sun), it.sunTimes.rise, it.sunTimes.set)
            showBody(binding.moonRow, getString(R.string.moon), moonTimes.rise, moonTimes.set)
            for (event in sky.eventsOnDate) {
                binding.astronomyEvents.addView(MaterialDivider(requireContext()).apply {
                    setDividerInsetStartResource(R.dimen.list_divider_inset)
                    setDividerInsetEndResource(R.dimen.list_divider_inset)
                })
                val row = ViewAstronomyEventRowBinding.inflate(layoutInflater, binding.astronomyEvents, true)
                showEvent(row, event, sky.date, imageFactory.getEvent(sky.location, event))
                row.root.setOnClickListener { latestOpenEvent.current(event) }
            }
        }
    }

    private fun useSheet(
        binding: ActivityAstronomyBinding,
        screen: AstronomyScreen?,
        sheet: AstronomySheet?,
        closeSheet: () -> Unit
    ) {
        useClick(binding.astronomySheetClose, closeSheet)
        useBackPressedCallback(sheet, isEnabled = sheet != null) {
            closeSheet()
            true
        }

        useRender(sheet) {
            binding.displayDate.isInvisible = it != null
            binding.astronomySheetHeader.isInvisible = it == null
            binding.astronomyDetails.isVisible = it != null
            binding.astronomyOverview.isVisible = it == null
            binding.button3d.isVisible = it != null && Tools.isToolAvailable(requireContext(), Tools.AUGMENTED_REALITY)
            binding.astronomyScroll.scrollTo(0, 0)
        }
        useRender(screen) {
            it?.details?.let { details -> showDetails(binding, details, it.declination) }
        }
    }

    private fun showHeader(header: ToolHeaderView, screen: AstronomyScreen) {
        val formatter = FormatService.getInstance(requireContext())
        val time = screen.time
        val sun = screen.sun
        val next = sun.next
        val nextTime = next?.let { formatter.formatTime(it.time, includeSeconds = false) }
        val isSunrise = next?.transition == AstronomyTransition.Rise
        val noEventTitle = getString(if (sun.isUp) R.string.sun_up_no_set else R.string.sun_down_no_set)
        val noEventReason = getString(if (sun.isUp) R.string.sun_does_not_set else R.string.sun_does_not_rise)

        if (screen.isNow && next != null) {
            header.showValue(formatter.formatDuration(Duration.between(time, next.time)))
            header.status = getString(
                if (isSunrise) R.string.until_sunrise_at else R.string.until_sunset_at,
                nextTime
            )
        } else if (screen.isNow) {
            header.showPhrase(noEventTitle)
            header.status = noEventReason
        } else {
            header.showPhrase(getString(getLightLevel(sun.light)))
            header.status = getString(
                R.string.date_at_time,
                formatter.formatRelativeDate(time.toZonedDateTime().toLocalDate(), abbreviateMonth = true),
                formatter.formatTime(time, includeSeconds = false)
            )
        }

        header.note = when {
            screen.details != null -> null
            screen.isNow -> sun.nextTwilight?.let {
                getString(
                    if (it.transition == AstronomyTransition.Rise) R.string.light_by else R.string.dark_by,
                    formatter.formatTime(it.time, includeSeconds = false)
                )
            }

            nextTime == null -> formatter.join(noEventTitle, noEventReason)
            else -> getString(if (isSunrise) R.string.next_sunrise_at else R.string.next_sunset_at, nextTime)
        }
    }

    private fun getDirectionSky(screen: AstronomyScreen, images: SkyImages): DirectionSky {
        return DirectionSky(
            DirectionFrame(screen.sky, screen.time, screen.declination, screen.settings.showAtmosphere),
            images,
            (screen.details as? AstronomyDetails.Event)?.event
        )
    }

    private fun showTimes(binding: ActivityAstronomyBinding, screen: AstronomyScreen, images: SkyImages) {
        val sky = screen.sky
        val time = screen.time
        val description = FormatService.getInstance(requireContext()).formatRelativeDateTime(
            time.toZonedDateTime(),
            abbreviateMonth = true,
            includeSeconds = false
        )
        binding.astronomyTimeline.show(
            screen.period,
            time,
            SkyTimeline.getBars(requireContext(), sky, screen.settings.sunTimesMode),
            SkyTimeline.getEvents(sky)
        )
        ViewCompat.setStateDescription(binding.astronomyTimeline, description)
        if (!screen.settings.showsDirection) {
            binding.astronomyChart.show(
                sky,
                time,
                images,
                screen.period,
                screen.declination,
                screen.settings.showAtmosphere
            )
            ViewCompat.setStateDescription(binding.astronomyChart, description)
        }
    }

    private fun showDetails(binding: ActivityAstronomyBinding, details: AstronomyDetails, declination: Float) {
        val factory = AstronomyDetailsFactory(requireContext(), declination)
        val title = binding.astronomySheetTitle
        val subtitle = binding.astronomySheetSubtitle
        when (details) {
            is AstronomyDetails.Sun -> {
                title.text = getString(R.string.sun)
                subtitle.text = factory.formatPosition(details.position)
                binding.astronomyDetails.show(factory.getSun(details.day, details.timesMode))
            }

            is AstronomyDetails.Moon -> {
                title.text = getString(R.string.moon)
                subtitle.text = factory.formatPosition(details.position)
                binding.astronomyDetails.show(factory.getMoon(details.day, details.phase))
            }

            is AstronomyDetails.Event -> {
                val formatter = SkyFormatter(requireContext())
                title.text = formatter.formatType(details.event.type)
                subtitle.text = formatter.formatViewing(details.event)
                binding.astronomyDetails.show(factory.getEvent(details.event))
            }
        }
    }

    private fun searchForEvent(
        location: Coordinate,
        datePicker: DatePickerView,
        lastSearch: Ref<AstronomyEvent?>
    ) = launchAction {
        val formatter = SkyFormatter(requireContext())
        val index = CoroutinePickers.item(
            requireContext(),
            getString(R.string.find_next_occurrence),
            EVENT_TYPES.map { formatter.formatType(it).capitalizeWords() },
            EVENT_TYPES.indexOf(lastSearch.current)
        ) ?: return@launchAction
        val type = EVENT_TYPES[index]
        lastSearch.current = type

        val search = async { AstronomyService().findNextEvent(type, location, datePicker.date) }
        Alerts.withCancelableLoading(
            requireContext(),
            getString(R.string.loading),
            onCancel = { search.cancel() }
        ) {
            search.join()
        }
        if (search.isCancelled) {
            return@launchAction
        }
        val next = search.await()
        if (next == null) {
            toast(getString(R.string.unable_to_find_next_astronomy, formatter.formatType(type).lowercase()))
        } else {
            datePicker.date = next
        }
    }

    private fun showEvent(row: ViewAstronomyEventRowBinding, event: SkyEvent, date: LocalDate, image: Bitmap?) {
        val formatter = SkyFormatter(requireContext())
        val icon = row.rowIcon
        if (image != null) {
            icon.setImageBitmap(image)
        } else {
            icon.setImageResource(R.drawable.ic_meteor)
            Colors.setImageColor(icon, Resources.androidTextColorSecondary(requireContext()))
        }
        row.rowTitle.text = formatter.formatType(event.type)
        val format = FormatService.getInstance(requireContext())
        val peak = format.formatTime(event.peak, includeSeconds = false)
        val peakDate = event.peak.toLocalDate()
        row.rowSummary.text = format.join(
            getString(R.string.date_at_time, getString(R.string.peak_time), peak),
            if (peakDate != date) format.formatRelativeDate(peakDate, abbreviateMonth = true) else null,
            event.shower?.let { formatter.formatViewing(event) }
        )
    }

    private fun showBody(row: ViewAstronomyBodyRowBinding, name: String, rise: ZonedDateTime?, set: ZonedDateTime?) {
        val formatter = FormatService.getInstance(requireContext())
        val times = listOf(rise, set).map {
            it?.let { time -> formatter.formatTime(time, includeSeconds = false) } ?: getString(R.string.none)
        }
        row.rowTitle.text = name
        row.rowRise.text = times[0]
        row.rowSet.text = times[1]
        row.root.contentDescription = formatter.join(
            name,
            "${getString(R.string.astronomy_rise)} ${times[0]}",
            "${getString(R.string.astronomy_set)} ${times[1]}"
        )
    }

    private fun openIn3D(time: Instant, sheet: AstronomySheet) {
        val target = when (sheet) {
            AstronomySheet.Sun -> "sun"
            AstronomySheet.Moon -> "moon"
            is AstronomySheet.Event -> when (sheet.event.type) {
                AstronomyEvent.SolarEclipse -> "sun"
                AstronomyEvent.LunarEclipse -> "moon"
                else -> sheet.event.shower?.name
            }
        }
        AugmentedRealityFragment.open(
            findNavController(),
            ARMode.Astronomy,
            enableCamera = UserPreferences(requireContext()).astronomy.startCameraIn3DView,
            Bundle().apply {
                putString("time", time.toZonedDateTime().toString())
                putString("target", target)
            }
        )
    }

    private fun getLightLevel(stage: LightStage): Int {
        return when (stage) {
            LightStage.Daylight -> R.string.day
            LightStage.CivilTwilight -> R.string.civil_twilight
            LightStage.NauticalTwilight -> R.string.nautical_twilight
            LightStage.AstronomicalTwilight -> R.string.astronomical_twilight
            LightStage.Darkness -> R.string.night
        }
    }

    private companion object {
        val MOON_IMAGE_INTERVAL: Duration = Duration.ofMinutes(10)
        val ECLIPSE_IMAGE_INTERVAL: Duration = Duration.ofMinutes(1)
        val EVENT_TYPES = listOf(
            AstronomyEvent.FullMoon,
            AstronomyEvent.NewMoon,
            AstronomyEvent.QuarterMoon,
            AstronomyEvent.MeteorShower,
            AstronomyEvent.LunarEclipse,
            AstronomyEvent.SolarEclipse,
            AstronomyEvent.Supermoon
        )
    }
}
