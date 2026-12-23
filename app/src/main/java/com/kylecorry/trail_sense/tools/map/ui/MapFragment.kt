package com.kylecorry.trail_sense.tools.map.ui

import android.graphics.Color
import android.os.Bundle
import android.view.View
import com.kylecorry.trail_sense.shared.sensors.gps.GPSLocationSource
import com.kylecorry.trail_sense.shared.views.LocationDataPointView
import android.widget.TextView
import androidx.constraintlayout.widget.Guideline
import androidx.core.view.doOnLayout
import androidx.core.view.isGone
import androidx.core.view.isVisible
import androidx.core.view.updatePadding
import androidx.lifecycle.lifecycleScope
import com.google.android.material.button.MaterialButton
import com.kylecorry.andromeda.alerts.Alerts
import com.kylecorry.andromeda.core.coroutines.BackgroundMinimumState
import com.kylecorry.luna.concurrency.onIO
import com.kylecorry.luna.concurrency.onMain
import com.kylecorry.andromeda.core.system.GeoUri
import com.kylecorry.andromeda.core.ui.useCallback
import com.kylecorry.andromeda.core.ui.useService
import com.kylecorry.andromeda.fragments.inBackground
import com.kylecorry.andromeda.fragments.useArgument
import com.kylecorry.andromeda.fragments.useClickCallback
import com.kylecorry.andromeda.fragments.useFlow
import com.kylecorry.andromeda.pickers.Pickers
import com.kylecorry.andromeda.torch.ScreenTorch
import com.kylecorry.sol.science.geography.Geography
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.sol.units.Distance
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.settings.ui.ImproveAccuracyAlerter
import com.kylecorry.trail_sense.shared.CustomUiUtils
import com.kylecorry.trail_sense.shared.DistanceUtils.toRelativeDistance
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.shared.dem.DEM
import com.kylecorry.trail_sense.shared.extensions.TrailSenseReactiveFragment
import com.kylecorry.trail_sense.shared.extensions.onTopInset
import com.kylecorry.trail_sense.shared.extensions.useCoordinatePreference
import com.kylecorry.trail_sense.shared.extensions.useDestroyEffect
import com.kylecorry.trail_sense.shared.extensions.useFloatPreference
import com.kylecorry.trail_sense.shared.extensions.useIntPreference
import com.kylecorry.trail_sense.shared.extensions.useNavController
import com.kylecorry.trail_sense.shared.extensions.useNavigationSensors
import com.kylecorry.trail_sense.shared.extensions.usePauseEffect
import com.kylecorry.trail_sense.shared.extensions.useUnsavedChangesPrompt
import com.kylecorry.trail_sense.shared.extensions.withCancelableLoading
import com.kylecorry.trail_sense.shared.map_layers.preferences.ui.useMapLayersSheet
import com.kylecorry.trail_sense.shared.map_layers.ui.useMapAttribution
import com.kylecorry.trail_sense.shared.map_layers.ui.useMapLayers
import com.kylecorry.trail_sense.shared.navigateWithAnimation
import com.kylecorry.trail_sense.shared.requireMainActivity
import com.kylecorry.trail_sense.shared.sensors.SensorService
import com.kylecorry.trail_sense.shared.sharing.ActionItem
import com.kylecorry.trail_sense.shared.sharing.Share
import com.kylecorry.trail_sense.shared.views.DateTimeSliderSheet
import com.kylecorry.trail_sense.shared.views.SensorStatusBadgeView
import com.kylecorry.trail_sense.tools.beacons.domain.BeaconOwner
import com.kylecorry.trail_sense.tools.map.MapToolRegistration
import com.kylecorry.trail_sense.tools.map.infrastructure.MapPreferences
import com.kylecorry.trail_sense.tools.navigation.infrastructure.NavigationScreenLock
import com.kylecorry.trail_sense.tools.navigation.infrastructure.Navigator
import com.kylecorry.trail_sense.tools.navigation.ui.NavigationSheetView
import com.kylecorry.trail_sense.tools.offline_maps.infrastructure.trail_maps.mapsforge.TrailMapPathSnapper
import com.kylecorry.trail_sense.tools.offline_maps.map_layers.TrailMapsTileSource
import com.kylecorry.trail_sense.tools.offline_maps.ui.photo_maps.MapDistanceSheet
import com.kylecorry.trail_sense.tools.paths.infrastructure.PathElevationLookup
import com.kylecorry.trail_sense.tools.paths.infrastructure.commands.CreatePathCommand
import com.kylecorry.trail_sense.tools.paths.infrastructure.commands.UpdatePathPointsCommand
import com.kylecorry.trail_sense.tools.paths.infrastructure.persistence.PathService
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.time.Instant
import java.util.concurrent.atomic.AtomicBoolean

class MapFragment : TrailSenseReactiveFragment(R.layout.fragment_tool_map) {
    override fun update() {
        val mapView = useView<MapView>(R.id.map)
        val lockButton = useView<MaterialButton>(R.id.lock_btn)
        val zoomInButton = useView<MaterialButton>(R.id.zoom_in_btn)
        val zoomOutButton = useView<MaterialButton>(R.id.zoom_out_btn)
        val timeButton = useView<MaterialButton>(R.id.time_btn)
        val menuButton = useView<MaterialButton>(R.id.menu_btn)
        val navigationSheetView = useView<NavigationSheetView>(R.id.navigation_sheet)
        val mapDistanceSheetView = useView<MapDistanceSheet>(R.id.distance_sheet)
        val attributionView = useView<TextView>(R.id.map_attribution)
        val timeSheet = useView<DateTimeSliderSheet>(R.id.time_sheet)
        val sensorStatusBadges = useView<SensorStatusBadgeView>(R.id.sensor_status_badges)
        val statusBarGuideline = useView<Guideline>(R.id.status_bar_guideline)
        val (mapTime, setMapTime) = useState<Instant?>(null)

        useEffect(statusBarGuideline, mapView) {
            mapView.onTopInset { top ->
                statusBarGuideline.setGuidelineBegin(top)
                mapView.updatePadding(top = top)
            }
        }
        val (hasTimeDependentLayers, setHasTimeDependentLayers) = useState(false)

        useEffect(timeButton, timeSheet, mapTime, hasTimeDependentLayers) {
            timeButton.isVisible = hasTimeDependentLayers
            if (hasTimeDependentLayers) {
                timeButton.isChecked = mapTime != null || timeSheet.isVisible
            } else {
                if (timeSheet.isVisible) {
                    setMapTime(null)
                    timeSheet.hide()
                }
            }

            timeButton.setOnClickListener {
                if (timeSheet.isVisible) {
                    setMapTime(null)
                    timeSheet.hide()
                } else {
                    timeSheet.setTime(mapTime)
                    timeSheet.show()
                }
                timeButton.isChecked = mapTime != null || timeSheet.isVisible
            }

            timeSheet.onTimeChanged = {
                setMapTime(it)
            }
        }

        val prefs = useService<UserPreferences>()
        val navigationSensors = useNavigationSensors(
            forceTrueNorth = true,
            compassDelay = prefs.compass.updateFrequency.sensorDelay
        )
        val navigation = navigationSensors.values

        val navigationRef = useRef(navigation)
        useEffect(navigation) {
            navigationRef.current = navigation
        }

        val context = useAndroidContext()
        val sensors = useService<SensorService>()
        val hasCompass = useMemo(sensors) { sensors.hasCompass() }
        val navigator = useService<Navigator>()
        val pathService = useService<PathService>()
        val destination = useFlow(navigator.destination, state = BackgroundMinimumState.Resumed)
        val formatter = useService<FormatService>()
        val activity = useActivity()
        val navController = useNavController()
        val (lockMode, setLockMode) = useLockMode()

        val screenLight = useMemo(activity) {
            ScreenTorch(activity.window)
        }

        val screenLock = useMemo(prefs) {
            NavigationScreenLock(prefs.map.keepScreenUnlockedWhileOpen)
        }

        useEffect(mapView, prefs, resetOnResume) {
            mapView.useDensityPixelsForZoom = !prefs.map.highDetailMode
            mapView.layerManager.invalidate()
            mapView.invalidate()
        }

        useEffect(screenLock, activity, resetOnResume, destination) {
            screenLock.updateLock(activity, destination != null)
        }

        useDestroyEffect(screenLock, activity) {
            screenLock.releaseLock(activity)
        }

        useClickCallback(lockButton, lockMode, hasCompass) {
            setLockMode(getNextLockMode(lockMode, hasCompass))
        }

        val manager = useMemo { MapToolLayerManager() }
        val layers = useMapLayers(manager, mapView, resetOnResume)
        useEffect(manager, mapView, mapTime, layers.key) {
            manager.setTime(mapView, mapTime)
        }

        useEffect(layers.key, mapView) {
            setHasTimeDependentLayers(mapView.layerManager.getLayers().any { it.isTimeDependent })
        }

        useEffect(mapView) {
            mapView.setBackgroundColor(Color.rgb(127, 127, 127))
        }

        useMapAttribution(mapView, attributionView, layers.key)

        val adjustLayers = useMapLayersSheet(
            MapToolRegistration.MAP_ID,
            onShow = layers.pause,
            onDismiss = layers.resume
        )

        val (hasUnsavedPath, setHasUnsavedPath) = useState(false)
        useUnsavedChangesPrompt(hasUnsavedPath)

        val stopDistanceMeasurement = useCallback<Unit>(mapDistanceSheetView, manager) {
            manager.stopDistanceMeasurement()
            mapDistanceSheetView.hide()
        }

        useEffect(manager, mapDistanceSheetView, stopDistanceMeasurement, resetOnResume) {
            if (manager.isMeasuringDistance() && !mapDistanceSheetView.isVisible) {
                stopDistanceMeasurement()
            }
        }

        val showDistanceSheet = useCallback(
            mapDistanceSheetView,
            manager,
            mapView,
            setHasUnsavedPath
        ) { warnBeforeDiscarding: Boolean, onCancel: () -> Unit ->
            setupSnapToTrailMap(mapDistanceSheetView, manager, mapView, prefs.map)
            mapDistanceSheetView.show()
            mapDistanceSheetView.cancelListener = {
                if (warnBeforeDiscarding && manager.getDistanceEditState().canUndo) {
                    CustomUiUtils.confirmDiscardChanges(requireContext(), onCancel)
                } else {
                    onCancel()
                }
            }
            mapDistanceSheetView.undoListener = {
                manager.undoLastDistanceMeasurement()
            }
            mapDistanceSheetView.redoListener = {
                manager.redoDistanceMeasurement()
            }
            manager.setOnDistanceEditStateChangedCallback {
                mapDistanceSheetView.setEditState(it)
                setHasUnsavedPath(warnBeforeDiscarding && it.canUndo)
            }
            mapDistanceSheetView.setEditState(manager.getDistanceEditState())
        }

        val startDistanceMeasurement =
            useCallback(
                mapDistanceSheetView,
                stopDistanceMeasurement,
                showDistanceSheet,
                navController,
                manager,
                pathService,
                navigation.location
            ) { location: Coordinate?, startWithUserLocation: Boolean, createPath: Boolean ->
                val initialPoints = listOfNotNull(
                    if (startWithUserLocation) navigation.location else null,
                    location
                )
                manager.startDistanceMeasurement(initialPoints)
                showDistanceSheet(createPath, stopDistanceMeasurement)
                mapDistanceSheetView.setSaveButtonText(R.string.create_path)
                mapDistanceSheetView.savePathListener = {
                    inBackground {
                        val id = withElevationLookup(manager) { elevations ->
                            CreatePathCommand(pathService, prefs.paths, null, elevations)
                                .execute(manager.getDistanceMeasurementPoints())
                        }

                        onMain {
                            stopDistanceMeasurement()
                            navController.navigateWithAnimation(
                                R.id.pathDetailsFragment,
                                Bundle().apply {
                                    putLong("path_id", id)
                                }
                            )
                        }
                    }
                }
            }

        val startPathEdit = useCallback(
            mapDistanceSheetView,
            mapView,
            stopDistanceMeasurement,
            showDistanceSheet,
            navController,
            manager,
            pathService
        ) { pathId: Long ->
            val returnToPath = {
                stopDistanceMeasurement()
                navController.popBackStack()
                Unit
            }
            inBackground {
                val points = onIO { pathService.getWaypoints(pathId).sortedBy { it.id } }
                onMain {
                    manager.startPathEdit(points)
                    showDistanceSheet(true, returnToPath)
                    if (points.isNotEmpty()) {
                        val bounds = Geography.getBounds(points.map { it.coordinate })
                        mapView.doOnLayout { mapView.fitIntoView(bounds, PATH_EDIT_PADDING) }
                    }
                    mapDistanceSheetView.setSaveButtonText(R.string.save)
                    mapDistanceSheetView.savePathListener = {
                        inBackground {
                            withElevationLookup(manager) { elevations ->
                                UpdatePathPointsCommand(pathService, pathId, elevations)
                                    .execute(manager.getEditedPathPoints())
                            }
                            onMain { returnToPath() }
                        }
                    }
                }
            }
        }

        useEffect(layers.key) {
            if (manager.isMeasuringDistance()) {
                setupSnapToTrailMap(mapDistanceSheetView, manager, mapView, prefs.map)
            }
        }

        useEffect(mapView, navigation.location, navigation.locationAccuracy) {
            mapView.userLocation = navigation.location
            mapView.userLocationAccuracy = navigation.locationAccuracy
            mapView.invalidate()
        }

        useEffect(mapView, navigation.bearing) {
            mapView.userAzimuth = navigation.bearing
        }

        useEffect(manager, mapView.mapBounds, layers.key) {
            manager.onBoundsChanged()
        }

        val traceViews =
            useMemo(timeButton, menuButton, sensorStatusBadges, hasTimeDependentLayers) {
                listOfNotNull(
                    if (hasTimeDependentLayers) timeButton else null,
                    menuButton,
                    sensorStatusBadges
                )
            }

        val zoomButtonsVisible = useMemo(prefs, lockMode) {
            prefs.map.showZoomButtons && lockMode != MapLockMode.Trace
        }

        useEffect(zoomInButton, zoomOutButton, zoomButtonsVisible) {
            zoomInButton.isGone = !zoomButtonsVisible
            zoomOutButton.isGone = !zoomButtonsVisible
        }

        useEffect(lockMode, mapView, lockButton, traceViews, screenLight, context, resetOnResume) {
            switchMapLockMode(lockMode, mapView, lockButton, traceViews, screenLight, context)
        }

        usePauseEffect(screenLight) {
            screenLight.off()
            requireMainActivity().setBottomNavigationEnabled(true)
        }

        useSavedMapState(mapView)

        useEffect(mapView, lockMode, navigation.location) {
            if (mapView.mapCenter == Coordinate.zero) {
                mapView.mapCenter = navigation.location
                mapView.resolution = 2f
            }

            if (lockMode == MapLockMode.Location || lockMode == MapLockMode.Compass) {
                mapView.mapCenter = navigation.location
            }
        }

        useEffect(mapView, lockMode, navigation.bearing) {
            if (lockMode == MapLockMode.Compass) {
                mapView.mapAzimuth = navigation.bearing.value
            }
        }

        useEffect(zoomInButton, zoomOutButton) {
            zoomInButton.setOnClickListener {
                mapView.zoom(2f)
            }

            zoomOutButton.setOnClickListener {
                mapView.zoom(0.5f)
            }
        }

        useEffect(navigationSheetView, destination, navigation) {
            if (destination != null) {
                navigationSheetView.setTrueNorthOverride(true)
                navigationSheetView.updateNavigationSensorValues(navigation)
                navigationSheetView.show(destination, true)
            } else {
                navigationSheetView.hide()
            }
        }

        useEffect(mapView, manager, navController, startDistanceMeasurement, prefs) {
            mapView.setOnLongPressListener { location ->
                if (manager.isMeasuringDistance()) {
                    return@setOnLongPressListener
                }
                manager.setSelectedLocation(location)
                inBackground {
                    val selectedElevation = DEM.getElevation(location).elevation
                    val formattedLocation = formatter.formatLocation(location)

                    onMain {
                        val currentNavigation = navigationRef.current
                        val infoView = LocationDataPointView(requireContext(), null)
                        infoView.setDistance(
                            Distance.meters(currentNavigation.location.distanceTo(location))
                                .convertTo(prefs.baseDistanceUnits)
                        )
                        infoView.setDirection(currentNavigation.location.bearingTo(location))
                        infoView.setElevationDiff(
                            Distance.meters(
                                selectedElevation - currentNavigation.elevation.meters().value
                            )
                        )

                        Share.actions(
                            this@MapFragment,
                            formattedLocation,
                            listOf(
                                ActionItem(getString(R.string.beacon), R.drawable.ic_location) {
                                    val bundle = Bundle().apply {
                                        putParcelable("initial_location", GeoUri(location))
                                    }
                                    navController.navigateWithAnimation(
                                        R.id.placeBeaconFragment,
                                        bundle
                                    )
                                    manager.setSelectedLocation(null)
                                },
                                ActionItem(getString(R.string.navigate), R.drawable.ic_beacon) {
                                    inBackground {
                                        navigator.navigateTo(
                                            location,
                                            formattedLocation,
                                            BeaconOwner.Maps
                                        )
                                    }
                                    manager.setSelectedLocation(null)
                                },
                                ActionItem(getString(R.string.distance), R.drawable.ruler) {
                                    startDistanceMeasurement(location, true, false)
                                    manager.setSelectedLocation(null)
                                },
                            ),
                            subtitle = getString(
                                R.string.elevation_value,
                                formatter.formatElevation(Distance.meters(selectedElevation))
                            ),
                            customView = infoView
                        ) {
                            manager.setSelectedLocation(null)
                        }
                    }
                }
            }
        }

        useEffect(mapView, prefs) {
            mapView.setOnSingleTapListener {
                if (prefs.debug.tapMapToSetLocation &&
                    prefs.gps.locationSource == GPSLocationSource.Manual
                ) {
                    prefs.gps.locationOverride = it
                }
            }
        }

        useEffect(mapDistanceSheetView, manager, prefs) {
            manager.setOnDistanceChangedCallback { distance ->
                val relative = distance
                    .convertTo(prefs.baseDistanceUnits)
                    .toRelativeDistance()
                mapDistanceSheetView.setDistance(relative)
            }
        }

        useClickCallback(menuButton, startDistanceMeasurement, adjustLayers) {
            val actions = listOf<Pair<String, () -> Unit>>(
                getString(R.string.measure) to { startDistanceMeasurement(null, false, false) },
                getString(R.string.create_path) to { startDistanceMeasurement(null, false, true) },
                getString(R.string.layers) to adjustLayers,
                getString(R.string.trace) to { setLockMode(MapLockMode.Trace) }
            )

            Pickers.menu(
                menuButton,
                actions.map { it.first }
            ) { index ->
                actions[index].second()
                true
            }
        }

        val startPathCreation = useArgument<Boolean>(ARG_START_PATH_CREATION) ?: false
        useEffect(manager, startPathCreation) {
            if (startPathCreation) {
                startDistanceMeasurement(null, false, true)
            }
        }

        val editPathId = useArgument<Long>(ARG_EDIT_PATH_ID) ?: 0L
        useEffect(manager, editPathId) {
            if (editPathId != 0L) {
                setLockMode(MapLockMode.Free)
                startPathEdit(editPathId)
            }
        }

        useEffect(context) {
            CustomUiUtils.disclaimer(
                context,
                getString(R.string.map),
                getString(R.string.map_tool_disclaimer),
                "pref_map_tool_disclaimer_shown"
            )
        }

        useEffect(sensorStatusBadges, navigationSensors.gps, navigationSensors.compass) {
            sensorStatusBadges.setSensors(navigationSensors.gps, navigationSensors.compass)
            sensorStatusBadges.setOnClickListener {
                ImproveAccuracyAlerter(context).alert(sensorStatusBadges.getSensors())
            }
        }
    }

    private suspend fun <T> withElevationLookup(
        manager: MapToolLayerManager,
        action: suspend (PathElevationLookup) -> T
    ): T {
        val skipElevations = AtomicBoolean(false)
        val lookup = PathElevationLookup(
            manager.getDistanceMeasurementElevations(),
            skipElevations::get
        )
        return Alerts.withCancelableLoading(
            requireContext(),
            getString(R.string.loading),
            cancelText = getString(R.string.skip_elevations),
            onCancel = { skipElevations.set(true) }
        ) {
            action(lookup)
        }
    }

    private fun setupSnapToTrailMap(
        sheet: MapDistanceSheet,
        manager: MapToolLayerManager,
        map: MapView,
        prefs: MapPreferences
    ) {
        val hasTrailMaps = map.layerManager.getLayers().any {
            it.layerId == TrailMapsTileSource.SOURCE_ID && it.opacity > 0
        }
        val snapper = TrailMapPathSnapper()
        var job: Job? = null
        val addRoute = { start: Coordinate?, destination: Coordinate ->
            if (job?.isActive != true) {
                val tolerance = (map.resolution * 16.0).coerceIn(5.0, 40.0)
                job = viewLifecycleOwner.lifecycleScope.launch {
                    manager.addRoute(start, snapper.snap(start, destination, tolerance))
                }
            }
        }
        sheet.snapToTrailMapListener = { isEnabled ->
            prefs.snapPathsToTrailMaps = isEnabled
            manager.setOnRouteRequested(addRoute.takeIf { isEnabled })
        }
        sheet.setSnapToTrailMap(hasTrailMaps, prefs.snapPathsToTrailMaps)
        manager.setOnRouteRequested(addRoute.takeIf { hasTrailMaps && prefs.snapPathsToTrailMaps })
    }

    private fun switchMapLockMode(
        mode: MapLockMode,
        map: MapView,
        button: MaterialButton,
        traceViews: List<View>,
        screenLight: ScreenTorch,
        context: android.content.Context
    ) {
        map.isInteractive = true
        map.isZoomEnabled = true
        traceViews.forEach { it.isVisible = true }
        screenLight.off()
        requireMainActivity().setBottomNavigationEnabled(true)

        when (mode) {
            MapLockMode.Location -> {
                map.isPanEnabled = false

                map.resolution = 2f

                map.mapAzimuth = 0f

                button.setIconResource(R.drawable.satellite)
                button.isChecked = true
            }

            MapLockMode.Compass -> {
                map.isPanEnabled = false

                button.setIconResource(R.drawable.ic_compass_icon)
                button.isChecked = true
            }

            MapLockMode.Free -> {
                map.isPanEnabled = true

                map.mapAzimuth = 0f

                button.setIconResource(R.drawable.satellite)
                button.isChecked = false
            }

            MapLockMode.Trace -> {
                CustomUiUtils.disclaimer(
                    context,
                    getString(R.string.trace),
                    getString(R.string.map_trace_instructions),
                    "disclaimer_shown_map_trace",
                    cancelText = null
                )

                map.isInteractive = false
                map.isZoomEnabled = false

                button.setIconResource(R.drawable.lock)
                button.isChecked = true

                screenLight.on()

                traceViews.forEach { it.isVisible = false }

                requireMainActivity().setBottomNavigationEnabled(false)
            }
        }
    }

    private fun getNextLockMode(mode: MapLockMode, hasCompass: Boolean): MapLockMode {
        return when (mode) {
            MapLockMode.Location -> if (hasCompass) MapLockMode.Compass else MapLockMode.Free
            MapLockMode.Compass, MapLockMode.Trace -> MapLockMode.Free
            MapLockMode.Free -> MapLockMode.Location
        }
    }

    private fun useSavedMapState(mapView: MapView) {
        val prefs = useService<UserPreferences>()
        val shouldSave = useMemo(prefs, resetOnResume) {
            prefs.map.saveMapState
        }
        val key = "cache_map_state"
        val (center, setCenter) = useCoordinatePreference("${key}_coordinate")
        val (scale, setScale) = useFloatPreference("${key}_scale")

        useEffect(mapView, shouldSave) {
            if (!shouldSave) {
                setCenter(null)
                setScale(null)
            } else {
                // WHY: Intentionally not in the useEffect dependencies
                center?.let { mapView.mapCenter = it }
                scale?.let { mapView.resolutionPixels = it }
            }

            mapView.setOnScaleChangeListener {
                if (shouldSave) {
                    setScale(it)
                }
            }
            mapView.setOnCenterChangeListener {
                if (shouldSave) {
                    setCenter(it)
                }
            }
        }
    }

    private fun useLockMode(): Pair<MapLockMode, (MapLockMode) -> Unit> {
        val prefs = useService<UserPreferences>()
        val shouldSave = useMemo(prefs, resetOnResume) {
            prefs.map.saveMapState
        }
        val key = "cache_map_state"
        val (savedLockModeId, setSavedLockModeId) = useIntPreference("${key}_lock_mode")
        val savedLockMode = useMemo(savedLockModeId) {
            MapLockMode.entries.firstOrNull { it.id == savedLockModeId && it != MapLockMode.Trace }
        }
        val (lockMode, setLockMode) = useState(savedLockMode ?: MapLockMode.Free)
        val exposedSetLockMode = useCallback(shouldSave) { newLockMode: MapLockMode ->
            setLockMode(newLockMode)
            if (shouldSave) {
                setSavedLockModeId(newLockMode.id)
            }
        }

        useEffect(shouldSave) {
            if (!shouldSave) {
                setSavedLockModeId(null)
            }
        }

        return lockMode to exposedSetLockMode
    }

    companion object {
        const val ARG_START_PATH_CREATION = "start_path_creation"
        const val ARG_EDIT_PATH_ID = "edit_path_id"

        // WHY: Points under the map buttons can't be dragged
        private const val PATH_EDIT_PADDING = 1.6f
    }

    private enum class MapLockMode(val id: Int) {
        Location(1),
        Compass(2),
        Free(3),
        Trace(4)
    }
}
