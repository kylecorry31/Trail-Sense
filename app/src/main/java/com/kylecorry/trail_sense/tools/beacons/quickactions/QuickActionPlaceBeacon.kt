package com.kylecorry.trail_sense.tools.beacons.quickactions

import android.os.Bundle
import com.kylecorry.trail_sense.shared.quickactions.QuickActionButtonView
import androidx.fragment.app.Fragment
import androidx.navigation.fragment.findNavController
import com.google.android.material.snackbar.Snackbar
import com.kylecorry.andromeda.alerts.Alerts
import com.kylecorry.andromeda.fragments.inBackground
import com.kylecorry.luna.result.unwrap
import com.kylecorry.luna.result.unwrapError
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.CustomUiUtils
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.shared.QuickActionButton
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.shared.extensions.withCancelableLoading
import com.kylecorry.trail_sense.shared.navigateWithAnimation
import com.kylecorry.trail_sense.shared.sensors.CurrentLocationError
import com.kylecorry.trail_sense.shared.sensors.SensorService
import com.kylecorry.trail_sense.shared.sensors.SensorSubsystem
import com.kylecorry.trail_sense.tools.beacons.domain.Beacon
import com.kylecorry.trail_sense.tools.beacons.infrastructure.persistence.BeaconService
import com.kylecorry.trail_sense.tools.beacons.ui.list.BeaconListFragment
import java.time.ZonedDateTime
import kotlinx.coroutines.launch

class QuickActionPlaceBeacon(btn: QuickActionButtonView, fragment: Fragment) :
    QuickActionButton(btn, fragment) {

    override fun onCreate() {
        super.onCreate()
        setIcon(R.drawable.ic_location)
    }

    override fun onClick() {
        super.onClick()
        fragment.inBackground {

            var wasSuccessful = false
            var error: CurrentLocationError? = null
            var id = 0L
            val job = launch {
                val result = SensorSubsystem.getInstance(fragment.requireContext())
                    .getCurrentLocationAndElevation(SensorService.EXTENDED_GPS_READ_TIMEOUT)
                if (result.isErr) {
                    error = result.unwrapError()
                    return@launch
                }
                val (location, elevation) = result.unwrap()

                val formatter = FormatService.getInstance(fragment.requireContext())
                val time = formatter.formatDateTime(ZonedDateTime.now())

                val prefs = UserPreferences(fragment.requireContext())
                val beaconService = BeaconService(fragment.requireContext())
                id = beaconService.add(
                    Beacon(
                        0,
                        time,
                        location,
                        elevation = elevation.meters().value,
                        color = prefs.beacons.defaultBeaconColor.color,
                    )
                )

                wasSuccessful = true
            }


            Alerts.withCancelableLoading(
                fragment.requireContext(),
                context.getString(R.string.creating_beacon),
                onCancel = { job.cancel() }) {
                job.join()
                error?.let {
                    if (it == CurrentLocationError.NoGPSSignal) {
                        CustomUiUtils.snackbar(
                            fragment,
                            getErrorMessage(it),
                            duration = Snackbar.LENGTH_LONG,
                            action = fragment.getString(R.string.retry)
                        ) {
                            onClick()
                        }
                    } else {
                        CustomUiUtils.snackbar(fragment, getErrorMessage(it), Snackbar.LENGTH_LONG)
                    }
                }
                if (wasSuccessful) {
                    CustomUiUtils.snackbar(
                        fragment,
                        fragment.getString(R.string.beacon_created),
                        duration = Snackbar.LENGTH_LONG,
                        action = fragment.getString(R.string.view)
                    ) {
                        fragment.findNavController().navigateWithAnimation(
                            R.id.beaconDetailsFragment,
                            Bundle().apply {
                                putLong("beacon_id", id)
                            }
                        )
                    }

                    if (fragment is BeaconListFragment) {
                        fragment.refresh()
                    }
                }
            }

        }
    }

    private fun getErrorMessage(error: CurrentLocationError): String {
        return when (error) {
            CurrentLocationError.LocationNotSet -> fragment.getString(R.string.location_not_set)
            CurrentLocationError.LocationDisabled -> fragment.getString(R.string.location_disabled)
            CurrentLocationError.NoGPSSignal -> fragment.getString(R.string.no_gps_signal)
        }
    }

    override fun onLongClick(): Boolean {
        super.onLongClick()
        fragment.findNavController().navigateWithAnimation(R.id.beacon_list)
        return true
    }

}
