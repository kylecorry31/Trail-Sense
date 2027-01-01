package com.kylecorry.trail_sense.tools.navigation.infrastructure

import com.kylecorry.lynx.anyBoolean
import com.kylecorry.lynx.anyInt
import com.kylecorry.lynx.anyLong
import com.kylecorry.lynx.anyOf
import com.kylecorry.lynx.anyValue
import com.kylecorry.lynx.anyWeighted
import com.kylecorry.lynx.checkThat
import com.kylecorry.lynx.system
import com.kylecorry.lynx.value
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.sol.units.Distance
import com.kylecorry.trail_sense.settings.migrations.InMemoryPreferences
import com.kylecorry.trail_sense.shared.events.IEventEmitter
import com.kylecorry.trail_sense.shared.events.IEventSubscriber
import com.kylecorry.trail_sense.tools.beacons.domain.Beacon
import com.kylecorry.trail_sense.tools.beacons.infrastructure.persistence.IBeaconService
import com.kylecorry.trail_sense.tools.navigation.domain.Destination
import com.kylecorry.trail_sense.tools.navigation.domain.paths.PathFollow
import com.kylecorry.trail_sense.tools.navigation.infrastructure.persistence.FakeNavigationBearingDao
import com.kylecorry.trail_sense.tools.navigation.infrastructure.persistence.NavigationBearingService
import com.kylecorry.trail_sense.tools.paths.domain.IPathService
import com.kylecorry.trail_sense.tools.paths.domain.Path
import com.kylecorry.trail_sense.tools.paths.domain.PathDirection
import com.kylecorry.trail_sense.tools.paths.domain.PathMetadata
import com.kylecorry.trail_sense.tools.paths.domain.PathPoint
import com.kylecorry.trail_sense.tools.paths.domain.PathStyle
import com.kylecorry.trail_sense.tools.paths.infrastructure.persistence.IPathPreferences
import kotlin.coroutines.CoroutineContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Test
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever

/**
 * Starting, replacing, cancelling, undoing and restoring navigation.
 * Generated: random sequences of those actions on two beacons, bearings and two paths. A path's route
 * takes time to build, so the test decides when building finishes, and other actions can happen first.
 * The real Navigator is compared to a model after every step.
 */
class NavigationSequencePropertyTest {

    private sealed interface Target {
        data object None : Target
        data class ToBeacon(val id: Long) : Target
        data class ToBearing(val degrees: Float) : Target
        data class AlongPath(val id: Long) : Target
    }

    private sealed interface Operation {
        data class Navigate(val target: Target) : Operation

        /** Cancel everything, with something possibly happening while the undo button is showing */
        data class CancelAll(val isUndone: Boolean, val meanwhile: Operation?) : Operation
        data object CancelBeacon : Operation
        data object ClearBearing : Operation
        data class CancelPath(val id: Long) : Operation
        data object FinishBuildingRoute : Operation
        data object RestartApp : Operation
    }

    private fun anyTarget() = anyWeighted(
        1 to anyValue { Target.ToBeacon(anyLong(5L, 6L).value) },
        1 to anyValue { Target.ToBearing(anyInt(0, 3).value * 90f) },
        1 to anyValue { Target.AlongPath(anyLong(1L, 2L).value) }
    )

    // Only the things a user can do while the undo button is showing
    private fun anyActionDuringUndo() = anyWeighted(
        1 to anyValue { Operation.Navigate(anyTarget().value) },
        1 to anyOf(Operation.FinishBuildingRoute),
        1 to anyOf(Operation.RestartApp),
        2 to anyOf(null)
    )

    private fun anyOperation() = anyWeighted(
        4 to anyValue { Operation.Navigate(anyTarget().value) },
        2 to anyValue { Operation.CancelAll(anyBoolean().value, anyActionDuringUndo().value) },
        1 to anyOf(Operation.CancelBeacon),
        1 to anyOf(Operation.ClearBearing),
        1 to anyValue { Operation.CancelPath(anyLong(1L, 2L).value) },
        2 to anyOf(Operation.FinishBuildingRoute),
        1 to anyOf(Operation.RestartApp)
    )

    private class Model {
        var target: Target = Target.None

        /** A path has been chosen, but its route is not ready yet */
        var isBuildingRoute = false

        fun navigateTo(target: Target) {
            this.target = target
            isBuildingRoute = target is Target.AlongPath
        }

        /** The destination which should be on screen */
        fun visibleTarget() = if (isBuildingRoute) Target.None else target
    }

    /** Holds route building until the test asks for it */
    private class ManualDispatcher : CoroutineDispatcher() {
        private val queue = ArrayDeque<Runnable>()

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            queue.addLast(block)
        }

        fun runPending() {
            while (queue.isNotEmpty()) queue.removeFirst().run()
        }

        fun discardPending() = queue.clear()
    }

    // WHY: Stubbed mocks are never freed, so creating them for each sequence runs out of memory
    private object Stubs {
        val beacons = mock<IBeaconService>(stubOnly = true)
        val paths = mock<IPathService>(stubOnly = true)
        val events = mock<IEventEmitter>(stubOnly = true)
        val subscriber = mock<IEventSubscriber>(stubOnly = true)
        val pathSettings = mock<IPathPreferences>(stubOnly = true) { on { elevationSmoothing } doReturn 0f }
        val navigatorSettings = mock<NavigatorSettings>(stubOnly = true) {
            on { bearingDistance } doReturn Distance.kilometers(5f)
        }

        init {
            runBlocking {
                listOf(5L, 6L).forEach {
                    whenever(beacons.getBeacon(it)).thenReturn(Beacon(it, "Beacon", Coordinate(0.0, 0.01)))
                }
                listOf(1L, 2L).forEach { id ->
                    val points = listOf(
                        PathPoint(1, id, Coordinate(0.0, 0.0)),
                        PathPoint(2, id, Coordinate(0.0, 0.01))
                    )
                    whenever(paths.getPath(id))
                        .thenReturn(Path(id, "Path", PathStyle.default(), PathMetadata.empty))
                    whenever(paths.getWaypoints(id)).thenReturn(points)
                }
            }
        }
    }

    /** The real Navigator. Its storage survives a restart. */
    private class App {
        private val preferences = InMemoryPreferences()
        private val pathPreferences = InMemoryPreferences()
        private val bearings = NavigationBearingService(FakeNavigationBearingDao())
        private val dispatcher = ManualDispatcher()
        var navigator = start()
            private set

        private fun start(): Navigator {
            val location = { Coordinate(0.0, 0.0) }
            val pathNavigator = PathNavigator(
                Stubs.pathSettings,
                PathNavigationStore(pathPreferences),
                Stubs.paths,
                location,
                { null },
                Stubs.events,
                dispatcher
            )
            return Navigator(
                preferences,
                Stubs.navigatorSettings,
                Stubs.beacons,
                bearings,
                pathNavigator,
                location,
                { Distance.meters(0f) },
                { null },
                Stubs.events,
                Stubs.subscriber
            ) { }
        }

        fun restart() {
            // Closing the app abandons any route being built
            dispatcher.discardPending()
            navigator = start()
        }

        fun finishBuildingRoute() = dispatcher.runPending()

        suspend fun visibleTarget(): Target {
            return when (val destination = navigator.destination.first()) {
                is Destination.Beacon -> Target.ToBeacon(destination.beacon.id)
                is Destination.Bearing -> Target.ToBearing(destination.bearing.value)
                is Destination.Path -> Target.AlongPath(destination.path.id)
                else -> Target.None
            }
        }
    }

    private suspend fun apply(operation: Operation, model: Model, app: App) {
        when (operation) {
            is Operation.Navigate -> {
                when (val target = operation.target) {
                    is Target.ToBeacon -> app.navigator.navigateTo(target.id)
                    is Target.ToBearing -> app.navigator.navigateToBearing(target.degrees)
                    is Target.AlongPath -> app.navigator.navigateAlongPath(
                        Path(target.id, "Path", PathStyle.default(), PathMetadata.empty),
                        PathFollow.Direction(PathDirection.ToEnd)
                    )

                    Target.None -> return
                }
                model.navigateTo(operation.target)
            }

            is Operation.CancelAll -> cancelAll(operation, model, app)

            Operation.CancelBeacon -> {
                app.navigator.cancelBeaconNavigation()
                if (model.target is Target.ToBeacon) model.navigateTo(Target.None)
            }

            Operation.ClearBearing -> {
                app.navigator.clearBearing()
                if (model.target is Target.ToBearing) model.navigateTo(Target.None)
            }

            is Operation.CancelPath -> {
                app.navigator.cancelPathNavigation(operation.id)
                if (model.target == Target.AlongPath(operation.id)) model.navigateTo(Target.None)
            }

            Operation.FinishBuildingRoute -> {
                app.finishBuildingRoute()
                model.isBuildingRoute = false
            }

            Operation.RestartApp -> {
                app.restart()
                // A path has to build its route again
                model.navigateTo(model.target)
            }
        }
    }

    private suspend fun cancelAll(operation: Operation.CancelAll, model: Model, app: App) {
        val cancelled = model.target
        // The undo button is only offered when there was something to cancel
        app.navigator.cancelAllNavigation {
            model.navigateTo(Target.None)
            operation.meanwhile?.let { apply(it, model, app) }
            operation.isUndone
        }
        // Undo must not replace something newer, and does not survive a restart
        val canUndo = operation.meanwhile !is Operation.Navigate && operation.meanwhile !is Operation.RestartApp
        if (cancelled != Target.None && operation.isUndone && canUndo) {
            model.navigateTo(cancelled)
        }
    }

    private class Scenario {
        val model = Model()
        val app = App()
    }

    /** Runs random operations, checking the rule after each one */
    private fun checkAfterEveryOperation(isValid: suspend (Model, App) -> Boolean) {
        checkThat(system { Scenario() })
            .underRandomOperations(anyOperation())
            .satisfies { scenario, operation ->
                runBlocking {
                    apply(operation, scenario.model, scenario.app)
                    isValid(scenario.model, scenario.app)
                }
            }
    }

    @Test
    fun `the destination is the most recent choice`() {
        checkAfterEveryOperation { model, app -> app.visibleTarget() == model.visibleTarget() }
    }

    @Test
    fun `navigation is restoring only while a route is being built`() {
        checkAfterEveryOperation { model, app -> app.navigator.isRestoringNavigation.value == model.isBuildingRoute }
    }
}
