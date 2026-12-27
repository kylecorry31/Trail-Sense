package com.kylecorry.trail_sense.shared.sensors.speedometer

import android.content.Context
import androidx.lifecycle.asFlow
import com.kylecorry.andromeda.core.sensors.AbstractSensor
import com.kylecorry.andromeda.core.sensors.ISpeedometer
import com.kylecorry.sol.units.Distance
import com.kylecorry.sol.units.DistanceUnits
import com.kylecorry.sol.units.Speed
import com.kylecorry.sol.units.TimeUnits
import com.kylecorry.trail_sense.shared.ApproximateCoordinate
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.shared.specifications.LocationChangedSpecification
import com.kylecorry.trail_sense.tools.paths.domain.PathPoint
import com.kylecorry.trail_sense.tools.paths.infrastructure.persistence.PathService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import java.time.Duration
import java.time.Instant

class BacktrackSpeedometer(private val context: Context) : AbstractSensor(), ISpeedometer {

    private val pathService by lazy { PathService.getInstance(context) }
    private val prefs by lazy { UserPreferences(context) }

    private val scope = CoroutineScope(Dispatchers.Main.immediate)
    private var loadJob: Job? = null
    private var _speed: Speed? = null
    private var lastPointTime: Instant? = null
    private val staleAfter get() = prefs.paths.backtrackRecordFrequency.multipliedBy(2).plus(TIMING_BUFFER)

    override val hasValidReading: Boolean
        get() = prefs.paths.backtrackEnabled && _speed != null

    // WHY: Points are only recorded once the user has moved the minimum distance, so a missing point means they stopped
    override val speed: Speed
        get() {
            val stopped = Speed.from(0f, DistanceUnits.Meters, TimeUnits.Seconds)
            val lastTime = lastPointTime ?: return _speed ?: stopped
            return if (Duration.between(lastTime, Instant.now()) > staleAfter) {
                stopped
            } else {
                _speed ?: stopped
            }
        }

    private fun getSpeed(waypoints: List<PathPoint>): Speed? {
        return if (waypoints.size < 2) {
            null
        } else {
            val last = waypoints.last()
            val secondLast = waypoints[waypoints.size - 2]
            val distance = secondLast.coordinate.distanceTo(last.coordinate)

            val defaultError = Distance.meters(10f)

            val locationIsTheSame = LocationChangedSpecification(
                ApproximateCoordinate.from(
                    secondLast.coordinate,
                    defaultError
                ),
                prefs.odometerDistanceThreshold
            ).not()

            if (locationIsTheSame.isSatisfiedBy(
                    ApproximateCoordinate.from(
                        last.coordinate,
                        defaultError
                    )
                )
            ) {
                return Speed.from(0f, DistanceUnits.Meters, TimeUnits.Seconds)
            }

            val time = Duration.between(secondLast.time ?: return null, last.time ?: return null)
            Speed.from(
                distance / time.seconds.coerceAtLeast(1).toFloat(),
                DistanceUnits.Meters,
                TimeUnits.Seconds
            )
        }
    }

    override fun startImpl() {
        loadJob = scope.launch {
            pathService.backtrackPathIds.collectLatest { id ->
                _speed = null
                lastPointTime = null
                notifyListeners()
                if (id == null) return@collectLatest
                pathService.getWaypointsLive(id).asFlow().collectLatest { points ->
                    val timed = points.filter { it.time != null }.sortedBy { it.time }
                    _speed = getSpeed(timed)
                    val last = timed.lastOrNull()?.time
                    lastPointTime = last
                    notifyListeners()
                    if (last != null && _speed != null) {
                        val remaining = Duration.between(Instant.now(), last.plus(staleAfter))
                        if (!remaining.isNegative) {
                            delay(remaining.toMillis() + 1)
                            notifyListeners()
                        }
                    }
                }
            }
        }
    }

    override fun stopImpl() {
        loadJob?.cancel()
        loadJob = null
        _speed = null
        lastPointTime = null
    }

    private companion object {
        val TIMING_BUFFER: Duration = Duration.ofSeconds(30)
    }
}
