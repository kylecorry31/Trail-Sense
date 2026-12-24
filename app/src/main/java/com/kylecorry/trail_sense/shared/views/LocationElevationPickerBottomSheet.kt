package com.kylecorry.trail_sense.shared.views

import android.os.Bundle
import android.view.View
import com.kylecorry.sol.math.MathExtensions.roundPlaces
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.sol.units.Distance
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.Units
import com.kylecorry.trail_sense.shared.extensions.TrailSenseReactiveBottomSheetFragment
import com.kylecorry.trail_sense.shared.extensions.useBindCoordinateAndElevationViews
import com.kylecorry.trail_sense.shared.extensions.useCoordinateInputView
import com.kylecorry.trail_sense.shared.extensions.useElevationInputView

class LocationElevationPickerBottomSheet :
    TrailSenseReactiveBottomSheetFragment(R.layout.fragment_location_elevation_picker_bottom_sheet) {

    var location: Coordinate? = null
    var elevation: Distance? = null
    var onLocationChange: (Coordinate?) -> Unit = {}
    var onElevationChange: (Distance?) -> Unit = {}

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        // WHY: A recreated sheet has lost the location and listeners which its owner gave it
        if (savedInstanceState != null) {
            dismiss()
        }
    }

    override fun update() {
        val titleView = useView<Toolbar>(R.id.location_elevation_picker_title)
        val locationInput = useCoordinateInputView(R.id.location, lifecycleHookTrigger)
        val elevationInput = useElevationInputView(R.id.elevation, lifecycleHookTrigger)
        useBindCoordinateAndElevationViews(locationInput, elevationInput)

        useEffect(titleView) {
            titleView.rightButton.setOnClickListener { dismiss() }
        }

        useEffect(locationInput, elevationInput) {
            locationInput.coordinate = location
            elevationInput.elevation = elevation?.let {
                Distance.from(it.value.roundPlaces(Units.getDecimalPlaces(it.units)), it.units)
            }

            locationInput.setOnCoordinateChangeListener {
                location = it
                onLocationChange(it)
            }

            elevationInput.setOnElevationChangeListener {
                elevation = it
                onElevationChange(it)
            }
        }
    }
}
