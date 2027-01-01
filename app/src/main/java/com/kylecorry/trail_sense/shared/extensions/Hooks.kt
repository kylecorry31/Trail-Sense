package com.kylecorry.trail_sense.shared.extensions

import android.os.Bundle
import android.os.SystemClock
import android.view.View
import androidx.activity.ComponentDialog
import androidx.activity.OnBackPressedCallback
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LiveData
import androidx.navigation.NavController
import androidx.navigation.fragment.findNavController
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.kylecorry.andromeda.core.coroutines.BackgroundMinimumState
import com.kylecorry.andromeda.core.sensors.IAltimeter
import com.kylecorry.andromeda.core.sensors.ISpeedometer
import com.kylecorry.andromeda.core.ui.ReactiveComponent
import com.kylecorry.andromeda.core.ui.useCallback
import com.kylecorry.andromeda.core.ui.useService
import com.kylecorry.andromeda.fragments.LifecycleHookTrigger
import com.kylecorry.andromeda.fragments.ReactiveAndromedaFragment
import com.kylecorry.andromeda.fragments.observe
import com.kylecorry.andromeda.fragments.onBackPressed
import com.kylecorry.andromeda.fragments.useBackgroundEffect
import com.kylecorry.andromeda.fragments.useFlow
import com.kylecorry.andromeda.fragments.useTopic
import com.kylecorry.luna.subscriptions.ISubscription
import com.kylecorry.luna.topics.ITopic
import com.kylecorry.andromeda.preferences.IPreferences
import com.kylecorry.andromeda.sense.location.IGPS
import com.kylecorry.andromeda.sense.orientation.IOrientationSensor
import com.kylecorry.andromeda.signal.ICellSignalSensor
import com.kylecorry.luna.time.CoroutineTimer
import com.kylecorry.sol.math.MathExtensions.roundNearest
import com.kylecorry.luna.time.TimerActionBehavior
import com.kylecorry.sol.units.Bearing
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.sol.units.Distance
import com.kylecorry.sol.units.DistanceUnits
import com.kylecorry.sol.units.Speed
import com.kylecorry.sol.units.TimeUnits
import com.kylecorry.sol.units.Weight
import com.kylecorry.sol.units.WeightUnits
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.main.MainActivity
import com.kylecorry.trail_sense.shared.CustomUiUtils
import com.kylecorry.trail_sense.shared.ErrorBannerReason
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.shared.alerts.ILoadingIndicator
import com.kylecorry.trail_sense.shared.declination.DeclinationFactory
import com.kylecorry.trail_sense.shared.preferences.PreferencesSubsystem
import com.kylecorry.trail_sense.shared.sensors.NavigationSensorValues
import com.kylecorry.trail_sense.shared.sensors.NavigationSensors
import com.kylecorry.trail_sense.shared.sensors.SensorService
import com.kylecorry.trail_sense.shared.sensors.SensorSubsystem
import com.kylecorry.trail_sense.shared.sensors.compass.INorthReferencedCompass
import com.kylecorry.trail_sense.shared.sensors.compass.getTrueNorthBearing
import com.kylecorry.trail_sense.shared.sensors.gps.ISatelliteGPS
import com.kylecorry.trail_sense.shared.views.CoordinateInputView
import com.kylecorry.trail_sense.shared.views.ElevationInputView
import com.kylecorry.trail_sense.shared.views.SearchView
import com.kylecorry.trail_sense.shared.views.UserError
import com.kylecorry.trail_sense.tools.tools.infrastructure.Tools
import com.kylecorry.trail_sense.tools.tools.infrastructure.diagnostics.GPSDiagnosticScanner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import java.time.Duration
import java.util.UUID
import kotlin.coroutines.CoroutineContext

fun ReactiveComponent.useGPSSensor(
    frequency: Duration = SensorService.DEFAULT_GPS_FREQUENCY,
    tag: String? = null
): ISatelliteGPS {
    val sensors = useService<SensorService>()
    return useMemo(sensors, frequency.seconds, frequency.nano, tag) { sensors.getGPS(frequency, tag = tag) }
}

fun ReactiveComponent.useCellSignalSensor(
    removeUnregisteredSignals: Boolean = true,
    vararg values: Any?
): ICellSignalSensor {
    val sensors = useService<SensorService>()
    return useMemo(sensors, removeUnregisteredSignals, *values) {
        sensors.getCellSignal(
            removeUnregisteredSignals
        )
    }
}

fun ReactiveAndromedaFragment.useCompassSensor(
    delay: Int = SensorService.MOTION_SENSOR_DELAY,
    orientationSensor: IOrientationSensor? = null
): INorthReferencedCompass {
    val sensors = useService<SensorService>()
    return useMemo(sensors, delay, orientationSensor) { sensors.getCompass(orientationSensor, delay) }
}

fun ReactiveAndromedaFragment.useAltimeterSensor(gps: IGPS? = null): IAltimeter {
    val sensors = useService<SensorService>()
    return useMemo(sensors, gps) {
        sensors.getAltimeter(gps = gps)
    }
}

fun ReactiveComponent.useSpeedometerSensor(gps: IGPS? = null): ISpeedometer {
    val sensors = useService<SensorService>()
    return useMemo(sensors, gps) {
        sensors.getSpeedometer(gps = gps)
    }
}

fun ReactiveAndromedaFragment.useGPSLocation(
    frequency: Duration = SensorService.DEFAULT_GPS_FREQUENCY
): Pair<Coordinate, Float?> {
    val gps = useGPSSensor(frequency, this::class.java.simpleName)
    return useTopicRefreshedOnResume(gps, gps.location to gps.horizontalAccuracy) {
        it.location to it.horizontalAccuracy
    }
}

private const val BEARING_PRECISION_DEGREES = 0.1f

private class TimestampedValue<V>(val value: V, val elapsedNanos: Long)

// WHY: useTopic keeps its last value while paused, so the topic is reread on resume to avoid showing stale data
fun <T : ITopic, V> ReactiveAndromedaFragment.useTopicRefreshedOnResume(
    topic: T,
    default: V,
    mapper: (T) -> V
): V {
    val live = useTopic(topic, TimestampedValue(default, 0L)) {
        TimestampedValue(mapper(it), SystemClock.elapsedRealtimeNanos())
    }
    val (resumed, setResumed) = useState(TimestampedValue(default, 0L))
    useLifecycleEffect(Lifecycle.Event.ON_RESUME, topic) {
        setResumed(TimestampedValue(mapper(topic), SystemClock.elapsedRealtimeNanos()))
    }
    return if (resumed.elapsedNanos > live.elapsedNanos) resumed.value else live.value
}

fun <T : ITopic, V> ReactiveComponent.useDistinctTopic(
    topic: T,
    default: V,
    mapper: (T) -> V
): V {
    val flow = useMemo(topic) {
        topic.flow
            .map { mapper(topic) }
            .onStart { emit(mapper(topic)) }
            .distinctUntilChanged()
    }
    return useFlow(flow, flow, state = BackgroundMinimumState.Resumed) ?: default
}

/**
 * @param forceTrueNorth true if the bearing should always be relative to true north, otherwise
 * it follows the compass's north reference setting
 */
fun ReactiveAndromedaFragment.useNavigationSensors(
    gpsFrequency: Duration = SensorService.DEFAULT_GPS_FREQUENCY,
    forceTrueNorth: Boolean = false,
    compassDelay: Int = SensorService.MOTION_SENSOR_DELAY,
    orientationSensor: IOrientationSensor? = null
): NavigationSensors {
    val gps = useGPSSensor(gpsFrequency, this::class.java.simpleName)
    val compass = useCompassSensor(compassDelay, orientationSensor)
    val altimeter = useAltimeterSensor(gps)
    val speedometer = useSpeedometerSensor(gps)
    val prefs = useService<UserPreferences>()

    val defaultGpsReading = useMemo(gps) {
        Triple(gps.location, gps.horizontalAccuracy?.let { Distance.meters(it) }, gps.speed)
    }

    val defaultSpeedReading = useMemo(speedometer) {
        speedometer.speed
    }

    val defaultElevationReading = useMemo(altimeter, gps) {
        Distance.meters(altimeter.altitude) to (if (altimeter is IGPS) altimeter.verticalAccuracy else gps.verticalAccuracy)?.let {
            Distance.meters(
                it
            )
        }
    }

    val declinationProvider = useMemo(prefs, gps) {
        DeclinationFactory().getDeclinationStrategy(prefs, gps)
    }
    val declination = useMemo(gps.location) { declinationProvider.getDeclination() }
    useEffect(compass, declination) { compass.declination = declination }

    val compassRef = useRef(compass)
    compassRef.current = compass
    val getBearing = {
        val current = compassRef.current
        val bearing = if (forceTrueNorth) current.getTrueNorthBearing() else current.bearing
        Bearing.from(bearing.value.roundNearest(BEARING_PRECISION_DEGREES))
    }

    val defaultCompassReading = useMemo(compass) { getBearing() }

    val (location, locationAccuracy, gpsSpeed) = useTopicRefreshedOnResume(
        gps,
        defaultGpsReading
    ) {
        Triple(gps.location, gps.horizontalAccuracy?.let { Distance.meters(it) }, gps.speed)
    }

    val speed = useTopicRefreshedOnResume(speedometer, defaultSpeedReading) {
        speedometer.speed
    }

    val (elevation, elevationAccuracy) = useTopicRefreshedOnResume(
        altimeter,
        defaultElevationReading
    ) {
        Distance.meters(altimeter.altitude) to (if (altimeter is IGPS) altimeter.verticalAccuracy else gps.verticalAccuracy)?.let {
            Distance.meters(
                it
            )
        }
    }

    val bearing = useDistinctTopic(compass, defaultCompassReading) { getBearing() }

    val values = useMemo(
        location,
        locationAccuracy,
        elevation,
        elevationAccuracy,
        bearing,
        declination,
        speed,
        gpsSpeed
    ) {
        NavigationSensorValues(
            location,
            locationAccuracy,
            elevation,
            elevationAccuracy,
            bearing,
            declination,
            speed,
            gpsSpeed
        )
    }

    return useMemo(values, gps, compass, altimeter) {
        NavigationSensors(values, gps, compass, altimeter)
    }
}

/**
 * @param location the last known location until the current one is found, or Coordinate.zero if it is unknown
 * @param isUpToDate true once it is done looking for the current location, even if it timed out
 * @param isTimedOut true if the GPS didn't find the current location in time
 */
data class CurrentLocation(
    val location: Coordinate,
    val isUpToDate: Boolean,
    val isTimedOut: Boolean,
    val retry: () -> Unit
)

/**
 * @param values gets the location again when these change, such as when the screen resumes
 */
fun ReactiveAndromedaFragment.useLocation(
    vararg values: Any?,
    refreshPolicy: SensorSubsystem.SensorRefreshPolicy = SensorSubsystem.SensorRefreshPolicy.RefreshIfInvalid
): CurrentLocation {
    val sensors = useService<SensorSubsystem>()
    val lastLocation = useMemo(sensors) {
        sensors.lastKnownLocation
    }
    val (location, setLocation) = useState(lastLocation)
    val (isUpToDate, setIsUpToDate) = useState(refreshPolicy == SensorSubsystem.SensorRefreshPolicy.Cache)
    val (isTimedOut, setIsTimedOut) = useState(false)
    val (retryKey, retry) = useTrigger()
    val previousRetryKey = useRef(retryKey)

    useBackgroundEffect(refreshPolicy, retryKey, *values, cancelWhenRerun = true) {
        setIsUpToDate(refreshPolicy == SensorSubsystem.SensorRefreshPolicy.Cache)
        setIsTimedOut(false)
        setLocation(sensors.lastKnownLocation)
        val policy = if (retryKey != previousRetryKey.current) SensorSubsystem.SensorRefreshPolicy.Refresh else refreshPolicy
        previousRetryKey.current = retryKey
        val currentLocation = sensors.getLocationOrNull(policy)
        currentLocation?.let(setLocation)
        setIsTimedOut(currentLocation == null)
        setIsUpToDate(true)
    }

    return CurrentLocation(location, isUpToDate, isTimedOut, retry)
}

/**
 * Tells the user when the GPS is off or doesn't have a signal, or their manual location isn't set
 * @param values checks again when these change, such as when the screen resumes
 */
fun <T> T.useLocationErrorBanner(current: CurrentLocation?, vararg values: Any?) where T : ReactiveComponent, T : Fragment {
    val activity = useMainActivity()
    val navController = useNavController()

    fun dismissLocationErrors() {
        activity.errorBanner.dismiss(ErrorBannerReason.GPSTimeout)
        activity.errorBanner.dismiss(ErrorBannerReason.NoGPS)
        activity.errorBanner.dismiss(ErrorBannerReason.LocationNotSet)
    }

    usePauseEffect(activity) { dismissLocationErrors() }
    useEffect(activity, current, *values) {
        dismissLocationErrors()
        if (current == null || !current.isUpToDate) return@useEffect
        val issues = GPSDiagnosticScanner().quickScan(activity).map { it.id }
        if (GPSDiagnosticScanner.LOCATION_UNSET in issues) {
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
        } else if (GPSDiagnosticScanner.GPS_UNAVAILABLE in issues && current.location == Coordinate.zero) {
            activity.errorBanner.report(
                UserError(ErrorBannerReason.NoGPS, getString(R.string.location_disabled), R.drawable.satellite)
            )
        } else if (current.isTimedOut) {
            val hasOlderLocation = current.location != Coordinate.zero
            activity.errorBanner.report(
                UserError(
                    ErrorBannerReason.GPSTimeout,
                    getString(
                        if (hasOlderLocation) R.string.no_gps_signal_using_last_location else R.string.no_gps_signal
                    ),
                    R.drawable.satellite,
                    getString(R.string.retry),
                    onAction = current.retry
                )
            )
        }
    }
}

fun ReactiveComponent.useMainActivity(): MainActivity {
    return useActivity() as MainActivity
}

fun <T> T.useNavController(): NavController where T : ReactiveComponent, T : Fragment {
    return useMemo(useRootView()) { findNavController() }
}

/**
 * @param isEnabled false to let Android handle the back button instead of [callback]
 */
fun <T> T.useBackPressedCallback(
    vararg values: Any?,
    isEnabled: Boolean = true,
    callback: OnBackPressedCallback.() -> Boolean
) where T : Fragment, T : ReactiveComponent {
    val navController = useNavController()
    val listenerRef = useRef<OnBackPressedCallback?>(null)
    useEffect(*values) {
        listenerRef.current?.remove()
        listenerRef.current = onBackPressed {
            val consumed = callback()
            if (!consumed) {
                remove()
                navController.popBackStack()
            }
        }
    }
    useEffect(*values, isEnabled) { listenerRef.current?.isEnabled = isEnabled }
    useDestroyEffect {
        listenerRef.current?.remove()
    }
}

fun <T> T.useBottomSheetBackPressedCallback(
    vararg values: Any?,
    callback: OnBackPressedCallback.() -> Boolean
) where T : BottomSheetDialogFragment, T : ReactiveComponent {
    val listenerRef = useRef<OnBackPressedCallback?>(null)
    useEffect(*values) {
        listenerRef.current?.remove()
        listenerRef.current = null
        val dispatcher = (dialog as? ComponentDialog)?.onBackPressedDispatcher
            ?: return@useEffect
        val listener = object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                val consumed = callback()
                if (!consumed) {
                    isEnabled = false
                    dispatcher.onBackPressed()
                }
            }
        }
        dispatcher.addCallback(viewLifecycleOwner, listener)
        listenerRef.current = listener
    }
    useDestroyEffect {
        listenerRef.current?.remove()
    }
}

fun <T> T.useUnsavedChangesPrompt(hasChanges: Boolean) where T : Fragment, T : ReactiveComponent {
    useUnsavedChangesPrompt(hasChanges) { hasChanges }
}

fun <T> T.useUnsavedChangesPrompt(
    vararg values: Any?,
    hasChanges: () -> Boolean
) where T : Fragment, T : ReactiveComponent {
    val activity = useActivity() as? FragmentActivity
    useBackPressedCallback(*values, activity) {
        if (activity != null && hasChanges()) {
            CustomUiUtils.confirmDiscardChanges(activity) {
                remove()
                activity.onBackPressedDispatcher.onBackPressed()
            }
            true
        } else {
            false
        }
    }
}

fun ReactiveComponent.useSearch(view: SearchView, onSearch: (String) -> Unit) {
    useEffect(view) {
        view.setOnSearchListener(onSearch)
        // WHY: Text entered before the first update would otherwise be missed
        if (view.query.isNotEmpty()) {
            onSearch(view.query)
        }
    }
}

fun ReactiveAndromedaFragment.useShowDisclaimer(
    title: String,
    message: CharSequence,
    shownKey: String,
    okText: String = getString(android.R.string.ok),
    cancelText: String? = getString(android.R.string.cancel),
    considerShownIfCancelled: Boolean = true,
    shownValue: Boolean = true,
    onClose: (cancelled: Boolean, agreed: Boolean) -> Unit = { _, _ -> }
) {
    val context = useAndroidContext()
    useEffect {
        CustomUiUtils.disclaimer(
            context,
            title,
            message,
            shownKey,
            okText,
            cancelText,
            considerShownIfCancelled,
            shownValue,
            onClose
        )
    }
}

fun ReactiveComponent.useLoadingIndicator(isLoading: Boolean, indicator: ILoadingIndicator) {
    useEffect(indicator, isLoading) {
        if (isLoading) {
            indicator.show()
        } else {
            indicator.hide()
        }
    }
}

fun <T> ReactiveComponent.usePreference(
    key: String,
    load: (IPreferences, String) -> T?,
    save: (IPreferences, String, T) -> Unit
): Pair<T?, (T?) -> Unit> {
    val prefs = useService<PreferencesSubsystem>()

    val initialValue = useMemo(prefs, key) {
        load(prefs.preferences, key)
    }

    val (value, setValue) = useState(initialValue)

    val updatePreference = useCallback(key, prefs) { newValue: T? ->
        if (newValue == null) {
            prefs.preferences.remove(key)
        } else {
            save(prefs.preferences, key, newValue)
        }
        setValue(newValue)
    }

    return value to updatePreference
}

fun ReactiveComponent.useFloatPreference(
    key: String
): Pair<Float?, (Float?) -> Unit> {
    return usePreference(key, IPreferences::getFloat, IPreferences::putFloat)
}

fun ReactiveComponent.useIntPreference(
    key: String
): Pair<Int?, (Int?) -> Unit> {
    return usePreference(key, IPreferences::getInt, IPreferences::putInt)
}

fun ReactiveComponent.useCoordinatePreference(
    key: String
): Pair<Coordinate?, (Coordinate?) -> Unit> {
    return usePreference(key, IPreferences::getCoordinate, IPreferences::putCoordinate)
}

fun ReactiveComponent.useDistancePreference(
    key: String
): Pair<Distance?, (Distance?) -> Unit> {
    val (value, setValue) = useFloatPreference("$key-value")
    val (unit, setUnit) = useIntPreference("$key-unit")

    val setter = useCallback { distance: Distance? ->
        setValue(distance?.value)
        setUnit(distance?.units?.id)
    }

    val distance = useMemo(value, unit) {
        if (value == null || unit == null) {
            return@useMemo null
        }

        Distance.from(
            value,
            DistanceUnits.entries.firstOrNull { it.id == unit } ?: DistanceUnits.Meters)
    }

    return distance to setter
}

fun ReactiveComponent.useWeightPreference(
    key: String
): Pair<Weight?, (Weight?) -> Unit> {
    val (value, setValue) = useFloatPreference("$key-value")
    val (unit, setUnit) = useIntPreference("$key-unit")

    val setter = useCallback { weight: Weight? ->
        setValue(weight?.value)
        setUnit(weight?.units?.id)
    }

    val weight = useMemo(value, unit) {
        if (value == null || unit == null) {
            return@useMemo null
        }

        Weight.from(
            value,
            WeightUnits.entries.firstOrNull { it.id == unit } ?: WeightUnits.Kilograms)
    }

    return weight to setter
}

fun ReactiveComponent.useSpeedPreference(
    key: String
): Pair<Speed?, (Speed?) -> Unit> {
    val (value, setValue) = useFloatPreference("$key-value")
    val (distanceUnit, setDistanceUnit) = useIntPreference("$key-distance-unit")
    val (timeUnit, setTimeUnit) = useIntPreference("$key-time-unit")

    val setter = useCallback { speed: Speed? ->
        setValue(speed?.value)
        setDistanceUnit(speed?.distanceUnits?.id)
        setTimeUnit(speed?.timeUnits?.id)
    }

    val speed = useMemo(value, distanceUnit, timeUnit) {
        if (value == null || distanceUnit == null || timeUnit == null) {
            return@useMemo null
        }

        Speed.from(
            value,
            DistanceUnits.entries.firstOrNull { it.id == distanceUnit } ?: DistanceUnits.Meters,
            TimeUnits.entries.firstOrNull { it.id == timeUnit } ?: TimeUnits.Seconds
        )
    }

    return speed to setter
}

fun ReactiveComponent.useCoordinateInputView(
    id: Int,
    lifecycleHookTrigger: LifecycleHookTrigger
): CoordinateInputView {
    return useViewWithCleanup(id, lifecycleHookTrigger) {
        it.pause()
    }
}

fun ReactiveComponent.useElevationInputView(
    id: Int,
    lifecycleHookTrigger: LifecycleHookTrigger
): ElevationInputView {
    return useViewWithCleanup(id, lifecycleHookTrigger) {
        it.pause()
    }
}

fun ReactiveComponent.useBindCoordinateAndElevationViews(
    coordinateView: CoordinateInputView,
    elevationView: ElevationInputView
) {
    val prefs = useService<UserPreferences>()

    useEffect(coordinateView, elevationView, prefs) {
        coordinateView.setOnAutoLocationClickListener {
            if (elevationView.elevation == null) {
                elevationView.autofill()
            }
        }

        elevationView.setOnAutoElevationClickListener {
            if (coordinateView.coordinate == null) {
                coordinateView.autofill()
            }
        }

        coordinateView.setOnBeaconSelectedListener {
            it.elevation?.let { elevation ->
                elevationView.elevation =
                    Distance.meters(elevation).convertTo(prefs.baseDistanceUnits)
            }
        }
    }
}

fun <T : View> ReactiveComponent.useViewWithCleanup(
    id: Int,
    lifecycleHookTrigger: LifecycleHookTrigger,
    cleanup: (T) -> Unit
): T {
    val view = useView<T>(id)
    useEffectWithCleanup(lifecycleHookTrigger.onResume(), view) {
        return@useEffectWithCleanup {
            cleanup(view)
        }
    }
    return view
}

fun ReactiveComponent.useLifecycleEffect(
    lifecycleEvent: Lifecycle.Event,
    vararg values: Any?,
    action: () -> Unit
) {
    val owner = useLifecycleOwner()
    val (lastObserver, setLastObserver) = useState<LifecycleObserver?>(null)
    val observer = useMemo(*values, lifecycleEvent) {
        LifecycleEventObserver { source: LifecycleOwner, event: Lifecycle.Event ->
            if (event == lifecycleEvent) {
                action()
            }
        }
    }

    useEffect(owner, observer) {
        setLastObserver(observer)
        lastObserver?.let {
            owner.lifecycle.removeObserver(it)
        }
        owner.lifecycle.addObserver(observer)
    }
}

fun ReactiveComponent.useDestroyEffect(vararg values: Any?, action: () -> Unit) {
    useLifecycleEffect(
        Lifecycle.Event.ON_DESTROY,
        *values
    ) {
        action()
    }
}

fun ReactiveComponent.usePauseEffect(vararg values: Any?, action: () -> Unit) {
    useLifecycleEffect(
        Lifecycle.Event.ON_PAUSE,
        *values
    ) {
        action()
    }
}

fun ReactiveComponent.useResumeEffect(vararg values: Any?, action: () -> Unit) {
    useLifecycleEffect(
        Lifecycle.Event.ON_RESUME,
        *values
    ) {
        action()
    }
}


fun <T, V> ReactiveComponent.useLiveData(
    data: LiveData<T>,
    default: V,
    mapper: (T) -> V
): V {
    val (state, setState) = useState(default)
    val owner = useLifecycleOwner()

    useEffect(data, owner) {
        data.observe(owner) {
            setState(mapper(it))
        }
    }

    return state
}

fun <T, V> ReactiveComponent.useLiveData(
    data: LiveData<T>,
    mapper: (T) -> V?
): V? {
    return useLiveData(data, null, mapper)
}

fun ReactiveComponent.useTimer(
    interval: Long,
    scope: CoroutineScope = CoroutineScope(Dispatchers.Default),
    observeOn: CoroutineContext = Dispatchers.Main,
    actionBehavior: TimerActionBehavior = TimerActionBehavior.Wait,
    runnable: suspend () -> Unit
) {
    val runnableRef = useRef(runnable)
    runnableRef.current = runnable

    val timer = useMemo {
        CoroutineTimer(scope, observeOn, actionBehavior) {
            runnableRef.current()
        }
    }

    useResumeEffect(timer, interval) {
        timer.interval(interval)
    }

    usePauseEffect(timer) {
        timer.stop()
    }
}

fun ReactiveComponent.useTrigger(): Pair<String, () -> Unit> {
    val (key, setKey) = useState("")
    val trigger = useCallback<Unit> {
        setKey(UUID.randomUUID().toString())
    }
    return useMemo(key, trigger) { key to trigger }
}

fun <T> T.useSubscription(
    subscription: ISubscription,
    callback: suspend () -> Unit
) where T : Fragment, T : ReactiveComponent {
    val callbackRef = useRef(callback)
    callbackRef.current = callback

    useEffect(subscription) {
        observe(subscription) {
            callbackRef.current()
        }
    }
}

fun ReactiveComponent.useToolEventListener(eventId: String, callback: suspend (data: Bundle?) -> Unit) {
    val callbackRef = useRef(callback)

    useEffect(callback) {
        callbackRef.current = callback
    }

    val subscriber: suspend (Bundle?) -> Unit = useMemo {
        { data ->
            callbackRef.current(data)
        }
    }

    useResumeEffect(eventId) {
        Tools.subscribe(eventId, subscriber)
    }

    usePauseEffect(eventId) {
        Tools.unsubscribe(eventId, subscriber)
    }
}
