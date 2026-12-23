package com.kylecorry.trail_sense.tools.solarpanel.ui

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import com.kylecorry.andromeda.alerts.Alerts
import com.kylecorry.andromeda.fragments.BoundFragment
import com.kylecorry.andromeda.fragments.inBackground
import com.kylecorry.andromeda.fragments.observe
import com.kylecorry.andromeda.sense.level.Level
import com.kylecorry.sol.math.trigonometry.Trigonometry.deltaAngle
import com.kylecorry.sol.units.Bearing
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.databinding.FragmentToolSolarPanelBinding
import com.kylecorry.trail_sense.shared.CustomUiUtils
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.shared.declination.DeclinationFactory
import com.kylecorry.trail_sense.shared.sensors.SensorService
import com.kylecorry.trail_sense.tools.solarpanel.domain.SolarPanelService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Duration
import kotlin.math.absoluteValue

class FragmentToolSolarPanel : BoundFragment<FragmentToolSolarPanelBinding>() {

    private val solarPanelService = SolarPanelService()
    private val sensorService by lazy { SensorService(requireContext()) }
    private val gps by lazy { sensorService.getGPS(SensorService.SINGLE_FIX_GPS_FREQUENCY, tag = "FragmentToolSolarPanel") }
    private val compass by lazy { sensorService.getCompass() }
    private val orientation by lazy { Level(sensorService.getOrientation()) }
    private val formatService by lazy { FormatService.getInstance(requireContext()) }
    private val declination by lazy { DeclinationFactory().getDeclinationStrategy(prefs, gps) }
    private val prefs by lazy { UserPreferences(requireContext()) }

    private var position: Pair<Float, Bearing>? = null
    private var nowDuration = Duration.ofHours(2)
    private var alignToRestOfDay = true

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        updateButtonState()
        binding.solarTodayBtn.setOnClickListener {
            position = null
            alignToRestOfDay = true
            updatePosition()
            updateButtonState()
        }
        binding.solarNowBtn.setOnClickListener {
            val wasAligningToRestOfDay = alignToRestOfDay
            CustomUiUtils.pickDuration(
                requireContext(),
                nowDuration,
                getString(R.string.duration_of_charge)
            ) {
                if (it != null) {
                    nowDuration = it
                    position = null
                    alignToRestOfDay = false
                    updatePosition()
                } else {
                    alignToRestOfDay = wasAligningToRestOfDay
                }
                updateButtonState()
            }
        }
        Alerts.dialog(
            requireContext(),
            getString(R.string.tool_solar_panel_title),
            getString(R.string.solar_panel_instructions),
            cancelText = null
        )

        binding.accuracyView.setSensors(null, compass)

        observe(compass) {}
        observe(orientation) {}

        scheduleUpdates(INTERVAL_30_FPS)
        throttleUpdates(16)
    }

    override fun onResume() {
        super.onResume()
        if (position == null) {
            gps.start(this::onGPSUpdate)
        }
    }

    override fun onPause() {
        super.onPause()
        gps.stop(this::onGPSUpdate)
    }

    private fun getDeclination(): Float {
        return declination.getDeclination()
    }

    private fun onGPSUpdate(): Boolean {
        updatePosition()
        return false
    }

    private fun updatePosition() {
        inBackground {
            withContext(Dispatchers.IO) {
                position = solarPanelService.getBestPosition(
                    gps.location,
                    if (alignToRestOfDay) Duration.ofDays(1) else nowDuration,
                    restrictToToday = alignToRestOfDay
                )
            }
        }
    }

    private fun updateButtonState() {
        binding.solarModeControls.check(
            if (alignToRestOfDay) R.id.solar_today_btn else R.id.solar_now_btn
        )
    }

    override fun onUpdate() {
        binding.solarNowBtn.text = formatService.formatDuration(nowDuration)

        if (position == null) {
            binding.solarContent.isVisible = false
            binding.solarLoading.isVisible = true
        }

        val solarPosition = position ?: return

        if (prefs.compass.useTrueNorth) {
            compass.declination = getDeclination()
        } else {
            compass.declination = 0f
        }

        binding.solarContent.isVisible = true
        binding.solarLoading.isVisible = false
        val declinationOffset = if (prefs.compass.useTrueNorth) {
            0f
        } else {
            -getDeclination()
        }
        val desiredAzimuth = solarPosition.second.withDeclination(declinationOffset).inverse()
        val azimuthDiff = deltaAngle(desiredAzimuth.value, compass.rawBearing)
        val azimuthAligned = azimuthDiff.absoluteValue < AZIMUTH_THRESHOLD
        binding.azimuthComplete.visibility = if (azimuthAligned) View.VISIBLE else View.INVISIBLE
        binding.currentAzimuth.text =
            formatService.formatDegrees(compass.rawBearing, replace360 = true)
        binding.desiredAzimuth.text =
            formatService.formatDegrees(desiredAzimuth.value, replace360 = true)
        binding.arrowLeft.visibility =
            if (!azimuthAligned && azimuthDiff < 0) View.VISIBLE else View.INVISIBLE
        binding.arrowRight.visibility =
            if (!azimuthAligned && azimuthDiff > 0) View.VISIBLE else View.INVISIBLE

        val altitudeDiff = solarPosition.first - orientation.y
        val altitudeAligned = altitudeDiff.absoluteValue < ALTITUDE_THRESHOLD
        binding.altitudeComplete.visibility = if (altitudeAligned) View.VISIBLE else View.INVISIBLE
        binding.currentAltitude.text = formatService.formatDegrees(orientation.y)
        binding.desiredAltitude.text = formatService.formatDegrees(solarPosition.first)
        binding.arrowUp.visibility =
            if (!altitudeAligned && altitudeDiff > 0) View.VISIBLE else View.INVISIBLE
        binding.arrowDown.visibility =
            if (!altitudeAligned && altitudeDiff < 0) View.VISIBLE else View.INVISIBLE

        val energy = solarPanelService.getSolarEnergy(
            gps.location,
            orientation.y,
            compass.bearing.inverse(),
            if (alignToRestOfDay) Duration.ofDays(1) else nowDuration,
            restrictToToday = alignToRestOfDay
        )
        binding.energy.text =
            getString(R.string.up_to_amount, formatService.formatSolarEnergy(energy))
    }

    companion object {
        private const val AZIMUTH_THRESHOLD = 5
        private const val ALTITUDE_THRESHOLD = 5
    }

    override fun generateBinding(
        layoutInflater: LayoutInflater,
        container: ViewGroup?
    ): FragmentToolSolarPanelBinding {
        return FragmentToolSolarPanelBinding.inflate(layoutInflater, container, false)
    }

}
