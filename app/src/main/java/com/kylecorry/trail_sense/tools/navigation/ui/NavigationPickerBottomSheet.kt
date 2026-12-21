package com.kylecorry.trail_sense.tools.navigation.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import com.google.android.material.bottomsheet.BottomSheetBehavior
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.kylecorry.andromeda.fragments.BoundBottomSheetDialogFragment
import com.kylecorry.andromeda.fragments.inBackground
import com.kylecorry.andromeda.fragments.observeFlow
import com.kylecorry.andromeda.views.list.ListItem
import com.kylecorry.andromeda.views.list.ResourceListIcon
import com.kylecorry.luna.concurrency.onIO
import com.kylecorry.luna.concurrency.onMain
import com.kylecorry.sol.units.CompassDirection
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.sol.units.Distance
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.databinding.FragmentNavigationPickerBinding
import com.kylecorry.trail_sense.shared.DistanceUtils.toRelativeDistance
import com.kylecorry.trail_sense.shared.FeatureState
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.shared.Units
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.tools.beacons.infrastructure.persistence.BeaconRepo
import com.kylecorry.trail_sense.tools.beacons.ui.list.BeaconListItemMapper
import com.kylecorry.trail_sense.tools.navigation.domain.NavigationRecommender
import com.kylecorry.trail_sense.tools.navigation.domain.PathApproach
import com.kylecorry.trail_sense.tools.paths.PathsToolRegistration
import com.kylecorry.trail_sense.tools.paths.domain.Path
import com.kylecorry.trail_sense.tools.paths.domain.PathDirection
import com.kylecorry.trail_sense.tools.paths.domain.PathPoint
import com.kylecorry.trail_sense.tools.paths.infrastructure.BacktrackScheduler
import com.kylecorry.trail_sense.tools.paths.infrastructure.persistence.PathService
import com.kylecorry.trail_sense.tools.paths.ui.PathListItemMapper
import com.kylecorry.trail_sense.tools.paths.ui.PathNameFactory
import com.kylecorry.trail_sense.tools.paths.ui.commands.ToggleBacktrackCommand
import com.kylecorry.trail_sense.tools.tools.infrastructure.Tools
import com.kylecorry.trail_sense.tools.tools.infrastructure.getFeatureState
import kotlinx.coroutines.flow.first
import java.time.Duration
import java.time.Instant

class NavigationPickerBottomSheet : BoundBottomSheetDialogFragment<FragmentNavigationPickerBinding>() {

    var location: Coordinate = Coordinate.zero
    var hasValidLocation = false
    var declination = 0f
    var onChoice: ((NavigationChoice) -> Unit)? = null

    private val recommender = NavigationRecommender()
    private val formatter by lazy { FormatService.getInstance(requireContext()) }
    private val prefs by lazy { UserPreferences(requireContext()) }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        // WHY: A recreated sheet has lost the location and choice listener which the picker gave it
        if (savedInstanceState != null) {
            dismiss()
            return
        }
        binding.navigationPickerBeacons.setOnClickListener { choose(NavigationChoice.PickBeacon) }
        binding.navigationPickerPaths.setOnClickListener { choose(NavigationChoice.PickPath) }
        binding.navigationPickerBeacons.setOnLongClickListener {
            choose(NavigationChoice.OpenTool(Tools.BEACONS))
            true
        }
        binding.navigationPickerPaths.setOnLongClickListener {
            choose(NavigationChoice.OpenTool(Tools.PATHS))
            true
        }
        binding.navigationPickerBearing.setOnClickListener { choose(NavigationChoice.PickBearing) }
        (dialog as? BottomSheetDialog)?.behavior?.let {
            it.skipCollapsed = true
            it.state = BottomSheetBehavior.STATE_EXPANDED
        }
        binding.navigationPickerList.emptyView = binding.navigationPickerEmpty
        binding.navigationPickerEmpty.visibility = View.GONE

        binding.navigationPickerBacktrackToggle.setOnClickListener {
            ToggleBacktrackCommand(this).execute()
        }

        observeFlow(PathService.getInstance(requireContext()).getPaths()) {
            updateNearby()
        }
    }

    override fun onResume() {
        super.onResume()
        Tools.subscribe(PathsToolRegistration.BROADCAST_BACKTRACK_STATE_CHANGED, ::onBacktrackChanged)
        updateBacktrackState()
        updateNearby()
    }

    override fun onPause() {
        super.onPause()
        Tools.unsubscribe(PathsToolRegistration.BROADCAST_BACKTRACK_STATE_CHANGED, ::onBacktrackChanged)
    }

    @Suppress("UnusedParameter")
    private suspend fun onBacktrackChanged(data: Bundle) = onMain {
        updateBacktrackState()
        updateNearby()
    }

    private fun updateBacktrackState() {
        val service = Tools.getService(requireContext(), PathsToolRegistration.SERVICE_BACKTRACK) ?: return
        if (!isBound) {
            return
        }
        val isOn = service.getFeatureState() == FeatureState.On
        val frequency = service.getFrequency()?.let {
            formatter.formatDuration(it, short = true, includeSeconds = true)
        }
        binding.navigationPickerBacktrackStatus.text = if (isOn) {
            listOfNotNull(getString(R.string.recording), frequency).joinToString(" · ")
        } else {
            getString(R.string.off)
        }
        binding.navigationPickerBacktrackToggle.setText(if (isOn) R.string.stop else R.string.start)
        binding.navigationPickerBacktrackToggle.setIconResource(
            if (isOn) R.drawable.ic_baseline_stop_24 else R.drawable.ic_baseline_play_arrow_24
        )
    }

    private fun updateNearby() {
        inBackground {
            val (retrace, nearby) = onIO {
                val context = requireContext()
                val service = PathService.getInstance(context)
                val paths = service.getPaths().first()
                val recordingPathId = service.getBacktrackPathId().takeIf { BacktrackScheduler.isOn(context) }
                val backtrack = recommender.getRecentBacktrackPath(paths, recordingPathId, Instant.now())
                val retrace = backtrack?.let { getRetrace(it, it.id == recordingPathId) }
                val nearby = getNearbyPathItems(paths.filter { it.id != backtrack?.id }) + getNearbyBeaconItems()
                retrace to nearby.sortedBy { it.first }.map { it.second }
            }
            onMain {
                if (isBound) {
                    showRetrace(retrace)
                    binding.navigationPickerList.setItems(nearby)
                }
            }
        }
    }

    private suspend fun getRetrace(path: Path, isRecording: Boolean): Retrace? {
        val points = PathService.getInstance(requireContext()).getWaypoints(path.id)
        val approach = recommender.getPathApproach(location, points) ?: return null
        val direction = getDirection(points, isRecording)
        val description = listOfNotNull(
            getLocationDescription(approach)
                .takeIf { !isRecording && approach.distance > ON_PATH_DISTANCE_METERS },
            getRemainingDescription(approach, direction, isRecording),
            getRecordedDescription(path).takeIf { !isRecording }
        ).joinToString(" · ")
        return Retrace(path, direction, description)
    }

    private fun showRetrace(retrace: Retrace?) {
        binding.navigationPickerRetrace.isVisible = retrace != null
        binding.navigationPickerRetraceDescription.isVisible = retrace != null
        if (retrace == null) {
            return
        }
        binding.navigationPickerRetraceDescription.text = retrace.description
        binding.navigationPickerRetrace.setText(
            if (retrace.direction == PathDirection.ToStart) {
                R.string.retrace_your_steps
            } else {
                R.string.follow_backtrack_path
            }
        )
        binding.navigationPickerRetrace.setOnClickListener {
            choose(NavigationChoice.Path(retrace.path, retrace.direction))
        }
    }

    private fun getDirection(points: List<PathPoint>, isRecording: Boolean): PathDirection? {
        if (!isRecording && !hasValidLocation) {
            return null
        }
        return recommender.getPathDirection(location, points, isRecording)
    }

    private fun getRecordedDescription(path: Path): String? {
        val end = path.metadata.times?.end ?: return null
        val elapsed = formatter.formatDuration(Duration.between(end, Instant.now()), short = true)
        return getString(R.string.recorded_time_ago, elapsed)
    }

    private suspend fun getNearbyPathItems(paths: List<Path>): List<Pair<Float, ListItem>> {
        val context = requireContext()
        val service = PathService.getInstance(context)
        val candidates = recommender.getNearbyPathCandidates(location, paths, prefs.navigation.showHiddenNearby)
        val waypoints = service.getWaypoints(candidates.map { it.id })

        return recommender.getNearbyPaths(location, candidates, waypoints).map { (path, approach) ->
            val direction = getDirection(waypoints.getValue(path.id), false)
            approach.distance to ListItem(
                path.id,
                PathNameFactory(context).getName(path),
                getRemainingDescription(approach, direction, false),
                icon = ResourceListIcon(PathListItemMapper.getLineStyleIcon(path.style.line), path.style.color),
                trailingText = getLocationDescription(approach)
            ) {
                choose(NavigationChoice.Path(path, direction))
            }
        }
    }

    private fun getLocationDescription(approach: PathApproach): String {
        if (approach.distance <= ON_PATH_DISTANCE_METERS) {
            return getString(R.string.on_path)
        }
        return getDistanceAndDirection(approach.distance, approach.closestPoint)
    }

    private fun getRemainingDescription(
        approach: PathApproach,
        direction: PathDirection?,
        isRecording: Boolean
    ): String {
        // WHY: A recording ends at the user, but an out and back can snap them to its outbound leg
        val distanceAlong = if (isRecording) approach.length else approach.distanceAlong
        return when (direction) {
            PathDirection.ToStart -> getString(R.string.distance_to_path_start, formatDistance(distanceAlong))
            PathDirection.ToEnd -> getString(
                R.string.distance_to_path_end,
                formatDistance(approach.length - distanceAlong)
            )

            null -> getString(R.string.path_length_description, formatDistance(approach.length))
        }
    }

    private fun getDistanceAndDirection(meters: Float, destination: Coordinate): String {
        val trueBearing = location.bearingTo(destination)
        val bearing = if (prefs.compass.useTrueNorth) {
            trueBearing
        } else {
            trueBearing.withDeclination(-declination)
        }
        val direction = formatter.formatDirection(CompassDirection.nearest(bearing.value))
        return "${formatDistance(meters)} $direction"
    }

    private suspend fun getNearbyBeaconItems(): List<Pair<Float, ListItem>> {
        val beacons = BeaconRepo.getInstance(requireContext()).getBeacons().first()
        return recommender.getNearbyBeacons(location, beacons, prefs.navigation.showHiddenNearby).map { beacon ->
            val distance = location.distanceTo(beacon.coordinate)
            distance to ListItem(
                beacon.id,
                formatter.formatBeaconName(beacon),
                icon = BeaconListItemMapper(requireContext(), { location }) { _, _ -> }.map(beacon).icon,
                trailingText = getDistanceAndDirection(distance, beacon.coordinate)
            ) {
                choose(NavigationChoice.Beacon(beacon))
            }
        }
    }

    private fun formatDistance(meters: Float): String {
        val distance = Distance.meters(meters).convertTo(prefs.baseDistanceUnits).toRelativeDistance()
        return formatter.formatDistance(distance, Units.getDecimalPlaces(distance.units), false)
    }

    private fun choose(choice: NavigationChoice) {
        val listener = onChoice
        dismiss()
        listener?.invoke(choice)
    }

    private data class Retrace(val path: Path, val direction: PathDirection?, val description: String)

    private companion object {
        const val ON_PATH_DISTANCE_METERS = 30f
    }

    override fun generateBinding(
        layoutInflater: LayoutInflater,
        container: ViewGroup?
    ): FragmentNavigationPickerBinding {
        return FragmentNavigationPickerBinding.inflate(layoutInflater, container, false)
    }
}
