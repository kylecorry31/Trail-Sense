package com.kylecorry.trail_sense.tools.navigation.ui

import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.kylecorry.andromeda.core.sensors.Quality
import com.kylecorry.andromeda.fragments.inBackground
import com.kylecorry.andromeda.fragments.show
import com.kylecorry.andromeda.sense.compass.ICompass
import com.kylecorry.andromeda.sense.location.IGPS
import com.kylecorry.luna.concurrency.onIO
import com.kylecorry.luna.concurrency.onMain
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.shared.openTool
import com.kylecorry.trail_sense.tools.beacons.infrastructure.BeaconPickers
import com.kylecorry.trail_sense.tools.beacons.infrastructure.persistence.BeaconService
import com.kylecorry.trail_sense.tools.beacons.infrastructure.sort.ClosestBeaconSort
import com.kylecorry.trail_sense.tools.navigation.domain.NavigationRecommender
import com.kylecorry.trail_sense.tools.navigation.domain.paths.PathFollow
import com.kylecorry.trail_sense.tools.navigation.infrastructure.Navigator
import com.kylecorry.trail_sense.tools.paths.domain.Path
import com.kylecorry.trail_sense.tools.paths.domain.PathDirection
import com.kylecorry.trail_sense.tools.paths.infrastructure.BacktrackScheduler
import com.kylecorry.trail_sense.tools.paths.infrastructure.PathPickers
import com.kylecorry.trail_sense.tools.paths.infrastructure.persistence.PathService
import com.kylecorry.trail_sense.tools.paths.ui.PathNameFactory

class NavigationPicker(
    private val fragment: Fragment,
    private val navigator: Navigator,
    private val prefs: UserPreferences,
    private val gps: IGPS,
    private val compass: ICompass,
    private val declination: Float
) {

    private val context = fragment.requireContext()

    fun show() {
        val sheet = NavigationPickerBottomSheet()
        sheet.location = gps.location
        sheet.hasValidLocation = gps.hasValidReading
        sheet.declination = declination
        sheet.onChoice = ::onChoice
        sheet.show(fragment)
    }

    private fun onChoice(choice: NavigationChoice) {
        when (choice) {
            NavigationChoice.PickBeacon -> pickBeacon()
            NavigationChoice.PickPath -> pickPath()
            NavigationChoice.PickBearing -> pickBearing()
            is NavigationChoice.OpenTool -> fragment.findNavController().openTool(choice.toolId)
            is NavigationChoice.Beacon -> navigate { navigator.navigateTo(choice.beacon) }
            is NavigationChoice.Path -> {
                val direction = choice.direction
                if (direction == null) {
                    askDirection(choice.path)
                } else {
                    followPath(choice.path, direction)
                }
            }
        }
    }

    private fun pickBeacon() {
        fragment.inBackground {
            val beacon = onMain {
                BeaconPickers.pickBeacon(
                    context,
                    sort = ClosestBeaconSort(BeaconService(context), gps::location)
                )
            } ?: return@inBackground
            navigate { navigator.navigateTo(beacon) }
        }
    }

    private fun pickPath() {
        fragment.inBackground {
            val path = onMain {
                PathPickers.pickPath(context, filter = { paths ->
                    paths.filter { it !is Path || it.metadata.distance.value > 0f }
                })
            } ?: return@inBackground
            val recommended = getRecommendedDirection(path)
            onMain { askDirection(path, recommended) }
        }
    }

    private suspend fun getRecommendedDirection(path: Path): PathDirection? = onIO {
        val service = PathService.getInstance(context)
        val isRecording = service.getBacktrackPathId() == path.id && BacktrackScheduler.isOn(context)
        if (!isRecording && !gps.hasValidReading) {
            return@onIO null
        }
        NavigationRecommender().getPathDirection(gps.location, service.getWaypoints(path.id), isRecording)
    }

    private fun askDirection(path: Path, recommended: PathDirection? = null) {
        PathDirectionPrompt.show(context, PathNameFactory(context).getName(path), recommended) {
            followPath(path, it)
        }
    }

    private fun followPath(path: Path, direction: PathDirection) {
        navigate { navigator.navigateAlongPath(path, PathFollow.Direction(direction)) }
    }

    private fun pickBearing() {
        BearingPicker.pickBearing(
            context,
            fragment.viewLifecycleOwner,
            prefs.compass.useTrueNorth,
            declination
        ) { bearing ->
            fragment.inBackground {
                navigator.navigateToBearing(bearing, gps.location)
            }
        }
    }

    private fun navigate(start: suspend () -> Unit) {
        fragment.inBackground {
            start()
            onMain {
                if (compass.quality == Quality.Poor) {
                    CompassCalibrationPrompt(context, prefs.navigation).show()
                }
            }
        }
    }
}
