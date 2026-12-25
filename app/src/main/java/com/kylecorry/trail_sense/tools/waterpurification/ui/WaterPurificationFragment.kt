package com.kylecorry.trail_sense.tools.waterpurification.ui

import androidx.core.view.isVisible
import com.kylecorry.andromeda.core.sensors.IAltimeter
import com.kylecorry.andromeda.core.ui.useService
import com.kylecorry.luna.concurrency.onDefault
import com.kylecorry.sol.units.Distance
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.databinding.FragmentToolWaterPurificationBinding
import com.kylecorry.trail_sense.main.getAppService
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.shared.extensions.TrailSenseReactiveFragment
import com.kylecorry.trail_sense.shared.extensions.useBinding
import com.kylecorry.trail_sense.shared.extensions.useClick
import com.kylecorry.trail_sense.shared.extensions.useLoaded
import com.kylecorry.trail_sense.shared.extensions.useRender
import com.kylecorry.trail_sense.shared.extensions.useSettings
import com.kylecorry.trail_sense.shared.permissions.requestNotifications
import com.kylecorry.trail_sense.shared.sensors.SensorService
import com.kylecorry.trail_sense.tools.waterpurification.domain.WaterService
import com.kylecorry.trail_sense.tools.waterpurification.infrastructure.WaterPurificationTimerService
import java.time.Duration
import java.time.Instant
import kotlinx.coroutines.withTimeoutOrNull

class WaterPurificationFragment :
    TrailSenseReactiveFragment(R.layout.fragment_tool_water_purification, forcedInterval = 500) {

    override fun update() {
        val binding = useBinding(FragmentToolWaterPurificationBinding::bind)

        val formatter = useService<FormatService>()
        val sensors = useService<SensorService>()
        val altimeter = useMemo(sensors) { sensors.getAltimeter(tag = "WaterPurificationFragment") }

        val (selection, setSelection) = useState(BoilTimeSelection.Auto)
        val timerEnd = useSettings { waterBoilTimer.timerEnd }
        val boilTime = useLoaded(altimeter, selection, resetOnResume) { getBoilTime(altimeter, selection) }
        val screen = WaterPurificationScreen.from(Instant.now(), timerEnd, boilTime)

        useEffect(binding) {
            getSelection(binding.timeChips.checkedButtonId)?.let(setSelection)
            binding.timeChips.addOnButtonCheckedListener { _, checkedId, isChecked ->
                if (isChecked) {
                    getSelection(checkedId)?.let(setSelection)
                }
            }
        }

        useRender(formatter) {
            binding.chip1Min.text = formatter.formatDuration(Duration.ofMinutes(1), short = true)
            binding.chip3Min.text = formatter.formatDuration(Duration.ofMinutes(3), short = true)
        }

        useClick(binding.boilButton) {
            when (screen) {
                WaterPurificationScreen.Loading -> Unit
                is WaterPurificationScreen.Ready -> requestNotifications { startTimer(screen.boilTime) }
                is WaterPurificationScreen.Running -> stopTimer()
            }
        }

        useRender(screen) {
            val isLoading = screen is WaterPurificationScreen.Loading
            binding.boilLoading.isVisible = isLoading
            binding.timeLeft.isVisible = !isLoading
            binding.boilButton.isVisible = !isLoading
            binding.timeChips.isVisible = screen !is WaterPurificationScreen.Running

            when (screen) {
                WaterPurificationScreen.Loading -> Unit

                is WaterPurificationScreen.Ready -> {
                    binding.timeLeft.text = screen.boilTime.seconds.toString()
                    binding.boilButton.text = getString(R.string.start)
                }

                is WaterPurificationScreen.Running -> {
                    binding.timeLeft.text = screen.secondsLeft.toString()
                    binding.boilButton.text = getString(android.R.string.cancel)
                }
            }
        }
    }

    private fun startTimer(boilTime: Duration) {
        stopTimer()
        getAppService<UserPreferences>().waterBoilTimer.timerEnd = Instant.now().plus(boilTime)
        WaterPurificationTimerService.start(requireContext(), boilTime.seconds)
    }

    private fun stopTimer() {
        getAppService<UserPreferences>().waterBoilTimer.timerEnd = null
        WaterPurificationTimerService.stop(requireContext())
    }

    private fun getSelection(chipId: Int): BoilTimeSelection? {
        return when (chipId) {
            R.id.chip_auto -> BoilTimeSelection.Auto
            R.id.chip_1_min -> BoilTimeSelection.LowAltitude
            R.id.chip_3_min -> BoilTimeSelection.HighAltitude
            else -> null
        }
    }

    private suspend fun getBoilTime(altimeter: IAltimeter, selection: BoilTimeSelection): Duration = onDefault {
        when (selection) {
            BoilTimeSelection.Auto -> {
                if (!altimeter.hasValidReading) {
                    withTimeoutOrNull(ALTITUDE_TIMEOUT.toMillis()) { altimeter.read() }
                }
                val altitude = if (altimeter.hasValidReading) Distance.meters(altimeter.altitude) else null
                WaterService().getPurificationTime(altitude)
            }

            BoilTimeSelection.LowAltitude -> Duration.ofMinutes(1)
            BoilTimeSelection.HighAltitude -> Duration.ofMinutes(3)
        }
    }

    companion object {
        private val ALTITUDE_TIMEOUT = Duration.ofSeconds(10)
    }
}
