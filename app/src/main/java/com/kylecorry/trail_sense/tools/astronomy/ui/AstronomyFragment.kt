package com.kylecorry.trail_sense.tools.astronomy.ui

import android.graphics.Bitmap
import android.os.Bundle
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import androidx.core.view.ViewCompat
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.core.widget.NestedScrollView
import androidx.navigation.fragment.findNavController
import com.google.android.material.divider.MaterialDivider
import com.kylecorry.andromeda.alerts.Alerts
import com.kylecorry.andromeda.alerts.toast
import com.kylecorry.andromeda.core.system.Resources
import com.kylecorry.andromeda.core.ui.Colors
import com.kylecorry.andromeda.core.ui.useService
import com.kylecorry.andromeda.fragments.inBackground
import com.kylecorry.andromeda.pickers.Pickers
import com.kylecorry.luna.concurrency.CoroutineQueueRunner
import com.kylecorry.luna.concurrency.onDefault
import com.kylecorry.luna.concurrency.onMain
import com.kylecorry.luna.text.capitalizeWords
import com.kylecorry.sol.science.astronomy.SunTimesMode
import com.kylecorry.sol.time.Time.toZonedDateTime
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.ErrorBannerReason
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.shared.declination.DeclinationFactory
import com.kylecorry.trail_sense.shared.extensions.SelectedTime
import com.kylecorry.trail_sense.shared.extensions.TrailSenseReactiveFragment
import com.kylecorry.trail_sense.shared.extensions.onTopInset
import com.kylecorry.trail_sense.shared.extensions.useBindDatePicker
import com.kylecorry.trail_sense.shared.extensions.useMainActivity
import com.kylecorry.trail_sense.shared.extensions.usePauseEffect
import com.kylecorry.trail_sense.shared.extensions.useSelectedTime
import com.kylecorry.trail_sense.shared.extensions.useStatusBarIcons
import com.kylecorry.trail_sense.shared.extensions.withCancelableLoading
import com.kylecorry.trail_sense.shared.sensors.SensorService
import com.kylecorry.trail_sense.shared.sensors.gps.InactiveGPS
import com.kylecorry.trail_sense.shared.sensors.overrides.CachedGPS
import com.kylecorry.trail_sense.shared.views.DatePickerView
import com.kylecorry.trail_sense.shared.views.DetailsView
import com.kylecorry.trail_sense.shared.views.TimelineView
import com.kylecorry.trail_sense.shared.views.ToolHeaderView
import com.kylecorry.trail_sense.shared.views.UserError
import com.kylecorry.trail_sense.tools.astronomy.domain.AstronomyEvent
import com.kylecorry.trail_sense.tools.astronomy.domain.AstronomyService
import com.kylecorry.trail_sense.tools.astronomy.domain.AstronomyTransition
import com.kylecorry.trail_sense.tools.astronomy.domain.sky.ChartPeriod
import com.kylecorry.trail_sense.tools.astronomy.domain.sky.LightStage
import com.kylecorry.trail_sense.tools.astronomy.domain.sky.Sky
import com.kylecorry.trail_sense.tools.astronomy.domain.sky.SkyCalculator
import com.kylecorry.trail_sense.tools.astronomy.domain.sky.SkyEvent
import com.kylecorry.trail_sense.tools.astronomy.infrastructure.AstronomyViewMode
import com.kylecorry.trail_sense.tools.astronomy.ui.sky.AstronomyDetailsFactory
import com.kylecorry.trail_sense.tools.astronomy.ui.sky.DirectionFrame
import com.kylecorry.trail_sense.tools.astronomy.ui.sky.SkyChartView
import com.kylecorry.trail_sense.tools.astronomy.ui.sky.SkyFormatter
import com.kylecorry.trail_sense.tools.astronomy.ui.sky.SkyImageFactory
import com.kylecorry.trail_sense.tools.astronomy.ui.sky.SkyImages
import com.kylecorry.trail_sense.tools.astronomy.ui.sky.SkyTimeline
import com.kylecorry.trail_sense.tools.astronomy.ui.sky.SkyView
import com.kylecorry.trail_sense.tools.augmented_reality.ui.ARMode
import com.kylecorry.trail_sense.tools.augmented_reality.ui.AugmentedRealityFragment
import com.kylecorry.trail_sense.tools.tools.infrastructure.Tools
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZonedDateTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.launch

class AstronomyFragment : TrailSenseReactiveFragment(R.layout.activity_astronomy) {

    private class DisplayedSky(val sky: Sky, val time: Instant)

    override fun update() {
        val context = useAndroidContext()
        val prefs = useService<UserPreferences>()
        val resumed = lifecycleHookTrigger.onResume()
        val (location, declination) = useAstronomyLocation(resumed)

        val selected = useSelectedTime()
        val selector = selected.selector
        val time = selected.time
        val date = selected.date
        val (sheet, setSheet) = useState<AstronomySheet?>(null)

        val showsDirection = useMemo(prefs, resumed) { prefs.astronomy.viewMode == AstronomyViewMode.Direction }
        val (sky, setSky) = useState<Sky?>(null)
        val skyRunner = useLatestTaskRunner()
        useEffect(skyRunner, location, date, resumed, showsDirection) {
            location ?: return@useEffect
            inBackground {
                skyRunner.enqueue {
                    setSky(SkyCalculator().getSky(location, date, includeStarField = showsDirection))
                }
            }
        }

        val displayed = useMemo(sky, time, location) {
            sky?.takeIf { location != null && it.location.distanceTo(location) < MAX_SKY_DISTANCE_METERS }?.let {
                val isReady = it.covers(time - HALF_DAY, time + HALF_DAY)
                DisplayedSky(it, if (isReady) time else time.toZonedDateTime().with(it.date).toInstant())
            }
        }

        val timeBeforeEvent = useRef<Instant?>(null)
        val openEvent = { event: SkyEvent ->
            if (sheet !is AstronomySheet.Event) {
                timeBeforeEvent.current = time.takeUnless { selected.isNow }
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

        val imageFactory = useMemo(context) { SkyImageFactory(context) }
        val images = useSkyImages(displayed, imageFactory)

        val headerView = useView<View>(R.id.astronomy_header)
        val (topInset, setTopInset) = useState(0)
        useEffect(headerView) {
            headerView.onTopInset {
                headerView.updatePadding(top = it)
                setTopInset(it)
            }
        }
        useStatusBarIcons(areWhite = topInset > 0 && displayed != null)
        useHeader(displayed, selected.isNow, sheet, resumed)
        useSky(displayed, selected, images, sheet, declination, showsDirection, resumed)
        useDate(location, selected, resumed) {
            if (sheet is AstronomySheet.Event) {
                setSheet(null)
            }
        }
        useOverview(displayed, images, imageFactory, sheet, openEvent, setSheet, resumed)
        useSheet(displayed, sheet, declination, closeSheet, resumed)
        useEventSearch(location)

        val button3D = useView<View>(R.id.button_3d)
        useEffect(button3D, context, sheet) {
            button3D.isVisible = sheet != null &&
                    Tools.isToolAvailable(context, Tools.AUGMENTED_REALITY)
            button3D.setOnClickListener { sheet?.let { openIn3D(prefs, selector.latest, it) } }
        }
    }

    /**
     * @return runs one task at a time and skips to the latest, so the sky keeps updating while the time is dragged
     */
    private fun useLatestTaskRunner(): CoroutineQueueRunner {
        return useMemo {
            CoroutineQueueRunner(dispatcher = Dispatchers.Main, queuePolicy = BufferOverflow.DROP_OLDEST)
        }
    }

    /**
     * @return the location, or null if there isn't one yet, and the declination to subtract from true north
     */
    private fun useAstronomyLocation(resumed: Any?): Pair<Coordinate?, Float> {
        val sensors = useService<SensorService>()
        val prefs = useService<UserPreferences>()
        val activity = useMainActivity()
        val gps = useMemo(sensors, resumed) {
            sensors.getGPS(SensorService.SINGLE_FIX_GPS_FREQUENCY, tag = "AstronomyFragment")
        }
        val (location, setLocation) = useState(gps.location)
        val onLocation = useMemo(gps) {
            {
                setLocation(gps.location)
                false
            }
        }

        useEffect(gps, onLocation) {
            setLocation(gps.location)
            if (!gps.hasValidReading) {
                gps.start(onLocation)
            }
        }
        usePauseEffect(gps, onLocation) { gps.stop(onLocation) }

        useEffect(gps, activity) {
            if (gps is InactiveGPS && prefs.gps.locationOverride == Coordinate.zero) {
                val navController = findNavController()
                activity.errorBanner.report(
                    UserError(
                        ErrorBannerReason.LocationNotSet,
                        getString(R.string.location_not_set),
                        R.drawable.satellite,
                        getString(R.string.set)
                    ) {
                        activity.errorBanner.dismiss(ErrorBannerReason.LocationNotSet)
                        navController.navigate(R.id.calibrateGPSFragment)
                    }
                )
            } else if (gps is CachedGPS && gps.location == Coordinate.zero) {
                activity.errorBanner.report(
                    UserError(ErrorBannerReason.NoGPS, getString(R.string.location_disabled), R.drawable.satellite)
                )
            }
        }

        val declination = useMemo(gps, location, prefs) {
            DeclinationFactory().getDeclinationForNorthReference(prefs, gps)
        }
        return location.takeIf { it != Coordinate.zero || gps is InactiveGPS } to declination
    }

    private fun useHeader(displayed: DisplayedSky?, isNow: Boolean, sheet: AstronomySheet?, resumed: Any?) {
        val header = useView<ToolHeaderView>(R.id.astronomy_header)
        val loading = useView<View>(R.id.astronomy_loading)
        val formatter = useService<FormatService>()
        val prefs = useService<UserPreferences>()

        useEffect(loading, header, displayed == null) {
            loading.isVisible = displayed == null
            header.isInvisible = displayed == null
        }

        useEffect(header, displayed, isNow, sheet == null, resumed) {
            val displayed = displayed ?: return@useEffect
            val sky = displayed.sky
            val time = displayed.time
            val crossings = sky.getSunCrossings(prefs.astronomy.sunTimesMode)
            val next = crossings.getNext(time)
            val nextTime = next?.let { formatter.formatTime(it.time, includeSeconds = false) }
            val isSunrise = next?.transition == AstronomyTransition.Rise
            val isUp = crossings.isUp(time)
            val noEventTitle = getString(if (isUp) R.string.sun_up_no_set else R.string.sun_down_no_set)
            val noEventReason = getString(if (isUp) R.string.sun_does_not_set else R.string.sun_does_not_rise)

            if (isNow && next != null) {
                header.showValue(formatter.formatDuration(Duration.between(time, next.time)))
                header.status = getString(
                    if (isSunrise) R.string.until_sunrise_at else R.string.until_sunset_at,
                    nextTime
                )
            } else if (isNow) {
                header.showPhrase(noEventTitle)
                header.status = noEventReason
            } else {
                header.showPhrase(getString(getLightLevel(sky.getLightStage(time))))
                header.status = getString(
                    R.string.date_at_time,
                    formatter.formatRelativeDate(time.toZonedDateTime().toLocalDate(), abbreviateMonth = true),
                    formatter.formatTime(time, includeSeconds = false)
                )
            }

            header.note = when {
                sheet != null -> null
                isNow -> getTwilightNote(sky, time)
                nextTime == null -> formatter.join(noEventTitle, noEventReason)
                else -> getString(if (isSunrise) R.string.next_sunrise_at else R.string.next_sunset_at, nextTime)
            }
        }
    }

    private fun useSky(
        displayed: DisplayedSky?,
        selected: SelectedTime,
        images: SkyImages?,
        sheet: AstronomySheet?,
        declination: Float,
        showsDirection: Boolean,
        resumed: Any?
    ) {
        val context = useAndroidContext()
        val prefs = useService<UserPreferences>()
        val formatter = useService<FormatService>()
        val skyView = useView<SkyView>(R.id.astronomy_sky)
        val chartView = useView<SkyChartView>(R.id.astronomy_chart)
        val timeline = useView<TimelineView>(R.id.astronomy_timeline)
        val header = useView<View>(R.id.astronomy_header)
        val panel = useView<View>(R.id.astronomy_panel)
        val isNow = selected.isNow
        val selector = selected.selector
        val nowButton = useView<View>(R.id.astronomy_now_btn)
        val (isLookingAround, setLookingAround) = useState(false)
        val frameRunner = useLatestTaskRunner()

        useEffect(skyView, chartView, panel, showsDirection, displayed == null) {
            panel.isInvisible = displayed == null
            skyView.isInvisible = !showsDirection || displayed == null
            chartView.isInvisible = showsDirection || displayed == null
        }

        useEffect(header, skyView, chartView) {
            header.addOnLayoutChangeListener { _, _, _, _, bottom, _, _, _, _ ->
                skyView.headerBottom = bottom.toFloat()
                chartView.headerBottom = bottom.toFloat()
            }
        }

        useEffect(skyView, resumed) { skyView.animateMeteors = !prefs.isLowPowerModeOn }

        useEffect(skyView, chartView, timeline, displayed, images, selected.now, sheet, declination, showsDirection, resumed) {
            if (displayed == null || images == null) {
                return@useEffect
            }
            val sky = displayed.sky
            val time = displayed.time
            val showAtmosphere = prefs.astronomy.showAtmosphere
            val description = formatter.formatRelativeDateTime(
                time.toZonedDateTime(),
                abbreviateMonth = true,
                includeSeconds = false
            )
            val period = ChartPeriod.get(
                time,
                selected.now,
                centered = !showsDirection && prefs.astronomy.centerSunAndMoon
            )
            timeline.show(
                period,
                time,
                SkyTimeline.getBars(context, sky, prefs.astronomy.sunTimesMode),
                SkyTimeline.getEvents(sky)
            )
            ViewCompat.setStateDescription(timeline, description)
            if (showsDirection) {
                inBackground {
                    frameRunner.enqueue {
                        val frame = onDefault { DirectionFrame(sky, time, declination, showAtmosphere) }
                        skyView.show(frame, images, (sheet as? AstronomySheet.Event)?.event)
                    }
                }
            } else {
                chartView.show(sky, time, images, period, declination, showAtmosphere)
                ViewCompat.setStateDescription(chartView, description)
            }
        }

        useEffect(skyView, chartView, timeline, selector) {
            setLookingAround(false)
            skyView.onLookAround = setLookingAround
            for (view in listOf(timeline, chartView)) {
                view.onTimeSelected = selector::select
                view.onTimeSelectEnd = selector::snapToNow
            }
        }

        val isTurned = isLookingAround && showsDirection
        useEffect(nowButton, skyView, selector, isNow, isTurned) {
            nowButton.isInvisible = isNow && !isTurned
            val description = getString(if (isNow) R.string.face_default_direction else R.string.back_to_now)
            nowButton.contentDescription = description
            ViewCompat.setTooltipText(nowButton, description)
            nowButton.setOnClickListener {
                selector.select(null)
                skyView.faceDefaultDirection()
            }
        }
    }

    private fun useSkyImages(displayed: DisplayedSky?, factory: SkyImageFactory): SkyImages? {
        val eclipse = displayed?.let { it.sky.getEclipse(it.time) }
        val interval = if (eclipse == null) MOON_IMAGE_INTERVAL else ECLIPSE_IMAGE_INTERVAL
        val imageTime = displayed?.time?.toEpochMilli()?.div(interval.toMillis())
        return useMemo(factory, displayed?.sky, eclipse, interval, imageTime) {
            displayed?.let { factory.getSky(it.sky, it.time) }
        }
    }

    private fun useDate(
        location: Coordinate?,
        selected: SelectedTime,
        resumed: Any?,
        onDateSelected: () -> Unit
    ) {
        val datePicker = useView<DatePickerView>(R.id.display_date)
        useBindDatePicker(datePicker, selected, resumed, onDateSelected)
        useEffect(datePicker, location) {
            datePicker.setDayViewDecorator(location?.let(::AstronomyDayViewDecorator))
        }
    }

    private fun useOverview(
        displayed: DisplayedSky?,
        images: SkyImages?,
        imageFactory: SkyImageFactory,
        sheet: AstronomySheet?,
        openEvent: (SkyEvent) -> Unit,
        setSheet: (AstronomySheet?) -> Unit,
        resumed: Any?
    ) {
        val prefs = useService<UserPreferences>()
        val overview = useView<View>(R.id.astronomy_overview)
        val sunRow = useView<View>(R.id.sun_row)
        val moonRow = useView<View>(R.id.moon_row)
        val eventsView = useView<LinearLayout>(R.id.astronomy_events)

        useEffect(overview, sheet == null) { overview.isVisible = sheet == null }

        useEffect(moonRow, images) {
            moonRow.findViewById<ImageView>(R.id.row_icon).setImageBitmap(images?.moon)
        }

        useEffect(sunRow, moonRow, displayed?.sky, resumed) {
            val sky = displayed?.sky ?: return@useEffect
            val sun = sky.sunDay.times.getValue(prefs.astronomy.sunTimesMode)
            val moon = sky.moonDay.times
            sunRow.findViewById<ImageView>(R.id.row_icon).setImageResource(R.drawable.ic_sun)
            showBody(sunRow, getString(R.string.sun), sun.rise, sun.set)
            showBody(moonRow, getString(R.string.moon), moon.rise, moon.set)
        }

        useEffect(sunRow, moonRow) {
            sunRow.setOnClickListener { setSheet(AstronomySheet.Sun) }
            moonRow.setOnClickListener { setSheet(AstronomySheet.Moon) }
        }

        val openEventRef = useRef(openEvent)
        openEventRef.current = openEvent
        useEffect(eventsView, displayed?.sky, resumed) {
            eventsView.removeAllViews()
            val sky = displayed?.sky ?: return@useEffect
            for (event in sky.eventsOnDate) {
                eventsView.addView(MaterialDivider(requireContext()).apply {
                    setDividerInsetStartResource(R.dimen.list_divider_inset)
                    setDividerInsetEndResource(R.dimen.list_divider_inset)
                })
                val row = layoutInflater.inflate(R.layout.view_astronomy_event_row, eventsView, false)
                showEvent(row, event, sky.date, imageFactory.getEvent(sky.location, event))
                row.setOnClickListener { openEventRef.current(event) }
                eventsView.addView(row)
            }
        }
    }

    private fun useSheet(
        displayed: DisplayedSky?,
        sheet: AstronomySheet?,
        declination: Float,
        closeSheet: () -> Unit,
        resumed: Any?
    ) {
        val context = useAndroidContext()
        val prefs = useService<UserPreferences>()
        val header = useView<View>(R.id.astronomy_sheet_header)
        val titleView = useView<TextView>(R.id.astronomy_sheet_title)
        val subtitleView = useView<TextView>(R.id.astronomy_sheet_subtitle)
        val closeButton = useView<View>(R.id.astronomy_sheet_close)
        val detailsView = useView<DetailsView>(R.id.astronomy_details)
        val scrollView = useView<NestedScrollView>(R.id.astronomy_scroll)
        val factory = useMemo(context, declination) { AstronomyDetailsFactory(context, declination) }
        val eventFormatter = useMemo(context) { SkyFormatter(context) }

        val datePicker = useView<DatePickerView>(R.id.display_date)
        useEffect(header, datePicker, sheet) {
            datePicker.isInvisible = sheet != null
            header.isInvisible = sheet == null
            detailsView.isVisible = sheet != null
            scrollView.scrollTo(0, 0)
        }

        val time = displayed?.time
        useEffect(titleView, subtitleView, detailsView, displayed?.sky, time, sheet, factory, resumed) {
            val sky = displayed?.sky ?: return@useEffect
            val phase = { AstronomyService().getMoonPhase(displayed.time.toZonedDateTime()) }
            when (sheet) {
                AstronomySheet.Sun -> {
                    titleView.text = getString(R.string.sun)
                    subtitleView.text = factory.formatPosition(sky.sun.getPosition(displayed.time))
                    detailsView.show(factory.getSun(sky.sunDay, prefs.astronomy.sunTimesMode))
                }

                AstronomySheet.Moon -> {
                    titleView.text = getString(R.string.moon)
                    subtitleView.text = factory.formatPosition(sky.moon.getPosition(displayed.time))
                    detailsView.show(factory.getMoon(sky.moonDay, phase()))
                }

                is AstronomySheet.Event -> {
                    titleView.text = eventFormatter.formatType(sheet.event.type)
                    subtitleView.text = eventFormatter.formatViewing(sheet.event)
                    detailsView.show(factory.getEvent(sheet.event))
                }

                null -> {}
            }
        }

        val activity = useMainActivity()
        val closeRef = useRef(closeSheet)
        closeRef.current = closeSheet
        val backCallback = useMemo {
            object : OnBackPressedCallback(false) {
                override fun handleOnBackPressed() = closeRef.current()
            }
        }
        useEffect(closeButton, activity, backCallback) {
            closeButton.setOnClickListener { closeRef.current() }
            activity.onBackPressedDispatcher.addCallback(viewLifecycleOwner, backCallback)
        }
        useEffect(backCallback, sheet) { backCallback.isEnabled = sheet != null }
    }

    private fun useEventSearch(location: Coordinate?) {
        val datePicker = useView<DatePickerView>(R.id.display_date)
        val lastSearch = useRef<AstronomyEvent?>(null)

        useEffect(datePicker) { datePicker.searchEnabled = true }
        useEffect(datePicker, location) {
            datePicker.setOnSearchListener {
                pickEventType(lastSearch.current) { type ->
                    lastSearch.current = type
                    findNextEvent(type, location ?: Coordinate.zero, datePicker)
                }
            }
        }
    }

    private fun pickEventType(selected: AstronomyEvent?, onPick: (AstronomyEvent) -> Unit) {
        val formatter = SkyFormatter(requireContext())
        Pickers.item(
            requireContext(),
            getString(R.string.find_next_occurrence),
            EVENT_TYPES.map { formatter.formatType(it).capitalizeWords() },
            EVENT_TYPES.indexOf(selected)
        ) {
            if (it != null) {
                onPick(EVENT_TYPES[it])
            }
        }
    }

    private fun findNextEvent(type: AstronomyEvent, location: Coordinate, datePicker: DatePickerView) {
        val date = datePicker.date
        inBackground {
            val job = launch {
                val next = AstronomyService().findNextEvent(type, location, date)
                onMain {
                    if (next == null) {
                        val name = SkyFormatter(requireContext()).formatType(type).lowercase()
                        toast(getString(R.string.unable_to_find_next_astronomy, name))
                    } else {
                        datePicker.date = next
                    }
                }
            }
            Alerts.withCancelableLoading(
                requireContext(),
                getString(R.string.loading),
                onCancel = { job.cancel() }
            ) {
                job.join()
            }
        }
    }

    private fun showEvent(row: View, event: SkyEvent, date: LocalDate, image: Bitmap?) {
        val formatter = SkyFormatter(requireContext())
        val icon = row.findViewById<ImageView>(R.id.row_icon)
        if (image != null) {
            icon.setImageBitmap(image)
        } else {
            icon.setImageResource(R.drawable.ic_meteor)
            Colors.setImageColor(icon, Resources.androidTextColorSecondary(requireContext()))
        }
        row.findViewById<TextView>(R.id.row_title).text = formatter.formatType(event.type)
        val format = FormatService.getInstance(requireContext())
        val peak = format.formatTime(event.peak, includeSeconds = false)
        val peakDate = event.peak.toLocalDate()
        row.findViewById<TextView>(R.id.row_summary).text = format.join(
            getString(R.string.date_at_time, getString(R.string.peak_time), peak),
            if (peakDate != date) format.formatRelativeDate(peakDate, abbreviateMonth = true) else null,
            event.shower?.let { formatter.formatViewing(event) }
        )
    }

    private fun showBody(row: View, name: String, rise: ZonedDateTime?, set: ZonedDateTime?) {
        val formatter = FormatService.getInstance(requireContext())
        val times = listOf(rise, set).map {
            it?.let { time -> formatter.formatTime(time, includeSeconds = false) } ?: getString(R.string.none)
        }
        row.findViewById<TextView>(R.id.row_title).text = name
        row.findViewById<TextView>(R.id.row_rise).text = times[0]
        row.findViewById<TextView>(R.id.row_set).text = times[1]
        row.contentDescription = formatter.join(
            name,
            "${getString(R.string.astronomy_rise)} ${times[0]}",
            "${getString(R.string.astronomy_set)} ${times[1]}"
        )
    }

    private fun openIn3D(prefs: UserPreferences, time: Instant, sheet: AstronomySheet) {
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
            enableCamera = prefs.astronomy.startCameraIn3DView,
            Bundle().apply {
                putString("time", time.toZonedDateTime().toString())
                putString("target", target)
            }
        )
    }

    /**
     * @return when it gets dark or light, or null if the countdown is already to a twilight
     */
    private fun getTwilightNote(sky: Sky, time: Instant): String? {
        if (UserPreferences(requireContext()).astronomy.sunTimesMode != SunTimesMode.Actual) {
            return null
        }
        val twilight = sky.getNextCivilTwilight(time) ?: return null
        return getString(
            if (twilight.transition == AstronomyTransition.Rise) R.string.light_by else R.string.dark_by,
            FormatService.getInstance(requireContext()).formatTime(twilight.time, includeSeconds = false)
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
        val HALF_DAY: Duration = Duration.ofHours(12)
        const val MAX_SKY_DISTANCE_METERS = 10_000f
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
