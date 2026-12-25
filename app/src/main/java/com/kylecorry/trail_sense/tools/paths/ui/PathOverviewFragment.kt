package com.kylecorry.trail_sense.tools.paths.ui

import android.content.Context
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.core.view.doOnLayout
import androidx.core.view.doOnNextLayout
import androidx.core.view.isVisible
import androidx.lifecycle.withResumed
import androidx.navigation.fragment.findNavController
import com.kylecorry.andromeda.alerts.Alerts
import com.kylecorry.andromeda.alerts.toast
import com.kylecorry.andromeda.core.system.Resources
import com.kylecorry.andromeda.core.tryOrNothing
import com.kylecorry.andromeda.core.ui.Colors
import com.kylecorry.andromeda.core.ui.useService
import com.kylecorry.andromeda.fragments.show
import com.kylecorry.andromeda.fragments.useArgument
import com.kylecorry.andromeda.fragments.useBackgroundEffect
import com.kylecorry.andromeda.fragments.useBackgroundMemo
import com.kylecorry.andromeda.sense.location.IGPS
import com.kylecorry.luna.concurrency.onDefault
import com.kylecorry.luna.concurrency.onIO
import com.kylecorry.luna.result.unwrapError
import com.kylecorry.sol.science.geography.Geography
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.sol.units.Distance
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.databinding.FragmentPathOverviewBinding
import com.kylecorry.trail_sense.databinding.ListItemWaypointBinding
import com.kylecorry.trail_sense.main.getAppService
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.shared.Units
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.shared.debugging.DebugPathElevationsCommand
import com.kylecorry.trail_sense.shared.debugging.isDebug
import com.kylecorry.trail_sense.shared.declination.DeclinationFactory
import com.kylecorry.trail_sense.shared.extensions.TrailSenseReactiveFragment
import com.kylecorry.trail_sense.shared.extensions.launchAction
import com.kylecorry.trail_sense.shared.extensions.showMenu
import com.kylecorry.trail_sense.shared.extensions.useBinding
import com.kylecorry.trail_sense.shared.extensions.useClick
import com.kylecorry.trail_sense.shared.extensions.useCompassSensor
import com.kylecorry.trail_sense.shared.extensions.useGPSSensor
import com.kylecorry.trail_sense.shared.extensions.useLatest
import com.kylecorry.trail_sense.shared.extensions.useLiveData
import com.kylecorry.trail_sense.shared.extensions.usePauseEffect
import com.kylecorry.trail_sense.shared.extensions.useRender
import com.kylecorry.trail_sense.shared.extensions.useRenderTopic
import com.kylecorry.trail_sense.shared.extensions.useResumeEffect
import com.kylecorry.trail_sense.shared.extensions.useSettings
import com.kylecorry.trail_sense.shared.extensions.useToolEventListener
import com.kylecorry.trail_sense.shared.extensions.useTopicRefreshedOnResume
import com.kylecorry.trail_sense.shared.extensions.useTrigger
import com.kylecorry.trail_sense.shared.extensions.withCancelableLoading
import com.kylecorry.trail_sense.shared.io.IOFactory
import com.kylecorry.trail_sense.shared.map_layers.ui.layers.geojson.ConfigurableGeoJsonLayer
import com.kylecorry.trail_sense.shared.map_layers.ui.layers.geojson.GeoJsonLayer
import com.kylecorry.trail_sense.shared.map_layers.ui.layers.setLayers
import com.kylecorry.trail_sense.shared.map_layers.ui.layers.start
import com.kylecorry.trail_sense.shared.map_layers.ui.layers.stop
import com.kylecorry.trail_sense.shared.navigation.NavControllerAppNavigation
import com.kylecorry.trail_sense.shared.sensors.compass.getTrueNorthBearing
import com.kylecorry.trail_sense.tools.beacons.infrastructure.BeaconNavigator
import com.kylecorry.trail_sense.tools.beacons.infrastructure.persistence.BeaconService
import com.kylecorry.trail_sense.tools.map.map_layers.MyLocationGeoJsonSource
import com.kylecorry.trail_sense.tools.map.map_layers.ScaleBarLayer
import com.kylecorry.trail_sense.tools.navigation.domain.paths.PathFollow
import com.kylecorry.trail_sense.tools.navigation.infrastructure.Navigator
import com.kylecorry.trail_sense.tools.paths.PathsToolRegistration
import com.kylecorry.trail_sense.tools.paths.domain.AddPathPointError
import com.kylecorry.trail_sense.tools.paths.domain.Path
import com.kylecorry.trail_sense.tools.paths.domain.PathDirection
import com.kylecorry.trail_sense.tools.paths.domain.PathPoint
import com.kylecorry.trail_sense.tools.paths.domain.PathPointColoringStyle
import com.kylecorry.trail_sense.tools.paths.domain.beacon.TemporaryPathPointBeaconConverter
import com.kylecorry.trail_sense.tools.paths.infrastructure.BacktrackScheduler
import com.kylecorry.trail_sense.tools.paths.infrastructure.commands.AddPathPointCommand
import com.kylecorry.trail_sense.tools.paths.infrastructure.persistence.PathService
import com.kylecorry.trail_sense.tools.paths.ui.commands.ChangePathColorCommand
import com.kylecorry.trail_sense.tools.paths.ui.commands.ChangePathLineStyleCommand
import com.kylecorry.trail_sense.tools.paths.ui.commands.ChangePointStyleCommand
import com.kylecorry.trail_sense.tools.paths.ui.commands.CreateBeaconFromPointCommand
import com.kylecorry.trail_sense.tools.paths.ui.commands.DeletePointCommand
import com.kylecorry.trail_sense.tools.paths.ui.commands.ExportPathCommand
import com.kylecorry.trail_sense.tools.paths.ui.commands.KeepPathCommand
import com.kylecorry.trail_sense.tools.paths.ui.commands.MoveIPathCommand
import com.kylecorry.trail_sense.tools.paths.ui.commands.NavigateToPointCommand
import com.kylecorry.trail_sense.tools.paths.ui.commands.RenamePathCommand
import com.kylecorry.trail_sense.tools.paths.ui.commands.ReplacePathElevationsCommand
import com.kylecorry.trail_sense.tools.paths.ui.commands.SimplifyPathCommand
import com.kylecorry.trail_sense.tools.paths.ui.commands.TogglePathVisibilityCommand
import com.kylecorry.trail_sense.tools.tools.infrastructure.Tools
import kotlinx.coroutines.async

class PathOverviewFragment : TrailSenseReactiveFragment(R.layout.fragment_path_overview) {

    private val pathService by lazy { PathService.getInstance(requireContext()) }

    override fun update() {
        val binding = useBinding(FragmentPathOverviewBinding::bind)
        val gps = useGPSSensor(tag = "PathOverviewFragment")

        val pathId = useArgument<Long>("path_id")!!
        val (selectedId, setSelectedId) = useState<Long?>(null)

        val settings = useSettings { PathOverviewSettings(baseDistanceUnits, paths.elevationSmoothing) }
        val path = useLiveData(useMemo(pathId) { pathService.getLivePath(pathId) }) { it }
        val waypoints = useLiveData(useMemo(pathId) { pathService.getWaypointsLive(pathId) }, emptyList()) { it }
        val stats = useStats(waypoints, settings.elevationSmoothing)
        val isRecording = useIsRecording(pathId, waypoints)
        val position = useTopicRefreshedOnResume(gps, UserPosition(gps.location, null, false)) {
            UserPosition(it.location, it.horizontalAccuracy?.let(Distance::meters), it.hasValidReading)
        }

        val screen = useMemo(path, stats, settings) { PathOverviewScreen.from(path, stats, settings.units) }
        val selection = useMemo(screen, selectedId) { PathSelection.from(screen, selectedId) }
        val latestSelectedId = useLatest(selectedId)
        val toggleSelection = { point: PathPoint ->
            setSelectedId(point.id.takeIf { it != latestSelectedId.current })
        }

        useTitle(binding, screen, toggleSelection)
        useRecordingBanner(binding, isRecording)
        useStyle(binding, screen)
        useMap(binding, screen, selection, gps, position, toggleSelection)
        useChart(binding, screen, selection, toggleSelection)
        useSelectedPoint(binding, selection)
        useFollowOptions(binding, screen, position, isRecording)
        useStatistics(binding, screen, toggleSelection)
        useTiming(binding, stats)

        useClick(binding.addPointBtn) { addPoint(pathId) }
    }

    private fun useStats(waypoints: List<PathPoint>, elevationSmoothing: Float): PathStats {
        val context = useAndroidContext()
        return useBackgroundMemo(waypoints, elevationSmoothing, cancelWhenRerun = true) {
            val stats = onDefault { PathStats.from(waypoints, elevationSmoothing) }
            onIO { DebugPathElevationsCommand(context, waypoints, stats.points).execute() }
            stats
        } ?: PathStats.empty
    }

    private fun useIsRecording(pathId: Long, waypoints: List<PathPoint>): Boolean {
        val context = useAndroidContext()
        val (backtrackChanges, onBacktrackChanged) = useTrigger()
        useToolEventListener(PathsToolRegistration.BROADCAST_BACKTRACK_STATE_CHANGED) { onBacktrackChanged() }
        return useBackgroundMemo(waypoints, backtrackChanges, resetOnResume) {
            onIO { pathService.getBacktrackPathId() == pathId && BacktrackScheduler.isOn(context) }
        } ?: false
    }

    private fun useTitle(
        binding: FragmentPathOverviewBinding,
        screen: PathOverviewScreen?,
        toggleSelection: (PathPoint) -> Unit
    ) {
        val context = useAndroidContext()
        val path = screen?.path
        val pointSheet = useRef<PathPointsListFragment?>(null)
        val groupName = useBackgroundMemo(path, resetOnResume) {
            path?.let { pathService.getGroup(it.parentId)?.name ?: getString(R.string.no_group) }
        }

        useClick(binding.pathTitle.subtitle, path) { movePath(it) }
        useClick(binding.pathTitle.rightButton, screen) {
            showPathMenu(binding.pathTitle.rightButton, it.path) {
                binding.pathScroll.scrollTo(0, 0)
                pointSheet.current = showPoints(it, toggleSelection)
            }
        }

        useRender(screen) {
            it ?: return@useRender
            binding.pathTitle.title.text = PathNameFactory(context).getName(it.path)
            pointSheet.current?.setPoints(it.stats.points)
        }
        useRender(groupName) { binding.pathTitle.subtitle.text = it }
    }

    private fun useRecordingBanner(binding: FragmentPathOverviewBinding, isRecording: Boolean) {
        useClick(binding.stopRecordingBtn) { stopRecording() }
        useRender(isRecording) { binding.pathRecordingBanner.isVisible = it }
    }

    private fun useStyle(binding: FragmentPathOverviewBinding, screen: PathOverviewScreen?) {
        val context = useAndroidContext()
        val path = screen?.path

        useClick(binding.pathColor, path) { ChangePathColorCommand(context, this).execute(it) }
        useClick(binding.pathLineStyle, path) { ChangePathLineStyleCommand(context, this).execute(it) }
        useClick(binding.pathPointStyle, path) { ChangePointStyleCommand(context, this).execute(it) }

        useRender(screen) {
            it ?: return@useRender
            val style = it.path.style
            Colors.setImageColor(binding.pathColor, style.color)
            binding.pathLineStyle.text = getLineStyleNames(context).getValue(style.line)
            binding.pathPointStyle.text = getPointStyleNames(context).getValue(style.point)

            val pointFactory = getPointFactory(context, style.point)
            binding.pathLegend.colorScale = pointFactory.createColorScale(it.stats.points)
            binding.pathLegend.labels = pointFactory.createLabelMap(it.stats.points)
            binding.pathLegend.isVisible = style.point != PathPointColoringStyle.None
        }
    }

    private fun useMap(
        binding: FragmentPathOverviewBinding,
        screen: PathOverviewScreen?,
        selection: PathSelection?,
        gps: IGPS,
        position: UserPosition,
        toggleSelection: (PathPoint) -> Unit
    ) {
        val context = useAndroidContext()
        val prefs = useService<UserPreferences>()
        val compass = useCompassSensor()
        val map = binding.pathImage
        val (isFullscreen, setIsFullscreen) = useState(false)
        val latestSelection = useLatest(selection)
        val pathLayer = useMemo {
            ConfigurableGeoJsonLayer().also {
                it.renderer.configureLineStringRenderer(shouldRenderWithDrawLines = prefs.paths.useFastPathRendering)
            }
        }
        val declinationProvider = useMemo(prefs, gps) { DeclinationFactory().getDeclinationStrategy(prefs, gps) }
        useBackgroundEffect(compass, declinationProvider, position) {
            onIO { compass.declination = declinationProvider.getDeclination() }
        }

        useEffect(map, pathLayer) {
            map.isInteractive = true
            map.setOnTouchListener { _, event ->
                binding.pathScroll.isScrollable = event.action == MotionEvent.ACTION_UP
                false
            }
            pathLayer.setOnClickListener { feature ->
                val point = latestSelection.current?.let {
                    it.point ?: it.screen.stats.points.firstOrNull { point -> point.id == feature.id }
                }
                point?.let(toggleSelection)
                point != null
            }
            map.setLayers(
                listOf(
                    pathLayer,
                    GeoJsonLayer(MyLocationGeoJsonSource(), MyLocationGeoJsonSource.SOURCE_ID),
                    ScaleBarLayer()
                )
            )
        }
        useResumeEffect(map) { map.start() }
        usePauseEffect(map) { map.stop() }
        useClick(binding.pathMapFullscreenToggle) { setIsFullscreen(!isFullscreen) }

        useRender(screen) {
            it ?: return@useRender
            map.doOnLayout { _ -> map.fitIntoView(getBounds(it.stats.points)) }
        }
        useRender(selection) { it?.let { pathLayer.setData(PathMapFeatures.create(context, it)) } }
        useRender(position) {
            map.userLocation = it.location
            map.userLocationAccuracy = it.accuracy
        }
        useRenderTopic(compass) { map.userAzimuth = it.getTrueNorthBearing() }
        useRender(isFullscreen) { renderFullscreen(binding, it, screen?.stats?.points.orEmpty()) }
    }

    private fun useChart(
        binding: FragmentPathOverviewBinding,
        screen: PathOverviewScreen?,
        selection: PathSelection?,
        toggleSelection: (PathPoint) -> Unit
    ) {
        val chart = useMemo(binding) { PathElevationChart(binding.chart) }

        useEffect(chart) { chart.setOnPointClickListener(toggleSelection) }

        useRender(screen) {
            it?.let { chart.plot(it.stats.points.reversed(), it.path.style.color) }
        }
        useRender(selection) {
            it ?: return@useRender
            if (it.point == null) chart.removeHighlight() else chart.highlight(it.point)
        }
    }

    private fun useSelectedPoint(binding: FragmentPathOverviewBinding, selection: PathSelection?) {
        val context = useAndroidContext()
        val formatter = useService<FormatService>()

        useRender(selection) {
            binding.pathSelectedPoint.removeAllViews()
            binding.pathSelectedPoint.isVisible = it?.point != null
            val point = it?.point ?: return@useRender
            val path = it.screen.path
            WaypointListItem(
                context,
                formatter,
                createBeacon = { CreateBeaconFromPointCommand(context).execute(path, it) },
                delete = { DeletePointCommand(context, this).execute(path, it) },
                navigate = { followPath(path, PathFollow.ToPoint(it.id)) },
                navigateDirectly = { navigateDirectly(path, it) },
                view = { },
                canFollow = it.screen.canFollow
            ).display(ListItemWaypointBinding.inflate(layoutInflater, binding.pathSelectedPoint, true), point)
        }
    }

    private fun useFollowOptions(
        binding: FragmentPathOverviewBinding,
        screen: PathOverviewScreen?,
        position: UserPosition,
        isRecording: Boolean
    ) {
        val recommendedDirection =
            screen?.stats?.getRecommendedDirection(position.location.takeIf { position.isValid }, isRecording)

        useClick(binding.toStartBtn, screen?.path) { followPath(it, PathFollow.Direction(PathDirection.ToStart)) }
        useClick(binding.toEndBtn, screen?.path) { followPath(it, PathFollow.Direction(PathDirection.ToEnd)) }

        useRender(screen) { it?.let { binding.followOptions.isVisible = it.canFollow } }
        useRender(recommendedDirection) {
            binding.toStartBtn.setRecommended(it == PathDirection.ToStart)
            binding.toEndBtn.setRecommended(it == PathDirection.ToEnd)
        }
    }

    private fun useStatistics(
        binding: FragmentPathOverviewBinding,
        screen: PathOverviewScreen?,
        toggleSelection: (PathPoint) -> Unit
    ) {
        val formatter = useService<FormatService>()

        useClick(binding.pathElevationMin) { screen?.stats?.lowestPoint?.let(toggleSelection) }
        useClick(binding.pathElevationMax) { screen?.stats?.highestPoint?.let(toggleSelection) }

        useRender(screen) {
            it ?: return@useRender
            binding.pathDuration.title = formatter.formatDuration(it.duration, false)
            binding.pathDistance.title = formatDistance(formatter, it.distance)
            binding.pathWaypoints.title = it.path.metadata.waypoints.toString()
            binding.pathDifficulty.title = formatter.formatHikingDifficulty(it.stats.difficulty)
            binding.pathElevationGain.title = formatDistance(formatter, it.elevationGain)
            binding.pathElevationLoss.title = formatDistance(formatter, it.elevationLoss)

            binding.pathElevationMin.isVisible = it.elevationRange != null
            binding.pathElevationMax.isVisible = it.elevationRange != null
            it.elevationRange?.let { range ->
                binding.pathElevationMin.title = formatDistance(formatter, range.start)
                binding.pathElevationMax.title = formatDistance(formatter, range.end)
            }
        }
    }

    private fun useTiming(binding: FragmentPathOverviewBinding, stats: PathStats) {
        val timing = useBackgroundMemo(stats) {
            if (isDebug()) onDefault { PathTimingStats.getSummary(stats.points) } else null
        }
        useRender(timing) {
            binding.pathsTiming.isVisible = isDebug()
            binding.pathsTiming.text = it
        }
    }

    private fun renderFullscreen(binding: FragmentPathOverviewBinding, isFullscreen: Boolean, points: List<PathPoint>) {
        val map = binding.pathImage
        val wasFullscreen = map.keepScreenOn
        if (isFullscreen == wasFullscreen) {
            return
        }
        map.keepScreenOn = isFullscreen
        binding.pathMapFullscreenToggle.setImageResource(
            if (isFullscreen) R.drawable.ic_fullscreen_exit else R.drawable.ic_recenter
        )
        binding.pathScroll.doOnLayout {
            binding.pathMapHolder.layoutParams = getMapLayout(requireContext(), isFullscreen, it.height)
            binding.pathMapHolder.doOnNextLayout { holder ->
                binding.pathScroll.scrollTo(0, holder.top)
                map.fitIntoView(getBounds(points))
            }
        }
    }

    private fun addPoint(pathId: Long) = launchAction {
        val result = async { AddPathPointCommand(requireContext(), pathId).execute() }
        Alerts.withCancelableLoading(
            requireContext(),
            getString(R.string.loading),
            onCancel = { result.cancel() }
        ) {
            result.join()
        }
        if (result.isCancelled) {
            return@launchAction
        }
        val added = result.await()
        toast(if (added.isErr) getAddPointErrorMessage(added.unwrapError()) else getString(R.string.point_added))
    }

    private fun stopRecording() = launchAction {
        Tools.getService(requireContext(), PathsToolRegistration.SERVICE_BACKTRACK)?.disable()
    }

    private fun movePath(path: Path) = launchAction {
        MoveIPathCommand(requireContext(), pathService).execute(path)
    }

    private fun followPath(path: Path, follow: PathFollow) = launchAction {
        getAppService<Navigator>().navigateAlongPath(path, follow)
        withResumed { findNavController().navigate(R.id.action_navigation) }
    }

    private fun navigateDirectly(path: Path, point: PathPoint) {
        val beaconNavigator = BeaconNavigator(
            BeaconService(requireContext()),
            NavControllerAppNavigation(findNavController()),
            getAppService<Navigator>()
        )
        val converter = TemporaryPathPointBeaconConverter(getString(R.string.waypoint))
        tryOrNothing {
            NavigateToPointCommand(this, converter, beaconNavigator).execute(path, point)
        }
    }

    private fun showPathMenu(anchor: View, path: Path, showPoints: () -> Unit) {
        val context = requireContext()
        showMenu(
            anchor,
            R.string.rename to { RenamePathCommand(context, this, pathService).execute(path) },
            (R.string.keep_forever to { KeepPathCommand(context, this, pathService).execute(path) })
                .takeIf { path.temporary },
            (if (path.style.visible) R.string.hide else R.string.show) to {
                TogglePathVisibilityCommand(context, this, pathService).execute(path)
            },
            R.string.export to {
                ExportPathCommand(context, this, IOFactory().createGpxService(this), pathService).execute(path)
            },
            R.string.simplify to { SimplifyPathCommand(context, this, pathService).execute(path) },
            R.string.replace_elevations to { ReplacePathElevationsCommand(context, this, pathService).execute(path) },
            R.string.points to showPoints
        )
    }

    private fun showPoints(screen: PathOverviewScreen, onView: (PathPoint) -> Unit): PathPointsListFragment {
        val path = screen.path
        val sheet = PathPointsListFragment()
        sheet.canFollow = screen.canFollow
        sheet.show(this)
        sheet.onCreateBeaconListener = { CreateBeaconFromPointCommand(requireContext()).execute(path, it) }
        sheet.onDeletePointListener = { DeletePointCommand(requireContext(), this).execute(path, it) }
        sheet.onNavigateToPointListener = { followPath(path, PathFollow.ToPoint(it.id)) }
        sheet.onNavigateDirectlyToPointListener = { navigateDirectly(path, it) }
        sheet.onViewPointListener = onView
        sheet.setPoints(screen.stats.points)
        return sheet
    }

    private fun getMapLayout(context: Context, isFullscreen: Boolean, screenHeight: Int): LinearLayout.LayoutParams {
        if (isFullscreen) {
            val legendHeight = Resources.dp(context, 72f).toInt()
            return LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, screenHeight - legendHeight)
        }
        val height = Resources.dp(context, 250f).toInt()
        val margin = Resources.dp(context, 16f).toInt()
        return LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, height).also {
            it.marginStart = margin
            it.marginEnd = margin
        }
    }

    private fun getBounds(points: List<PathPoint>) = Geography.getBounds(points.map { it.coordinate })

    private fun formatDistance(formatter: FormatService, distance: Distance): String {
        return formatter.formatDistance(distance, Units.getDecimalPlaces(distance.units), false)
    }

    private fun getAddPointErrorMessage(error: AddPathPointError): String {
        return when (error) {
            AddPathPointError.NoGPSSignal -> getString(R.string.point_not_added_no_gps_signal)
        }
    }

    private data class UserPosition(val location: Coordinate, val accuracy: Distance?, val isValid: Boolean)
}
