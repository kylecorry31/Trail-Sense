package com.kylecorry.trail_sense.tools.declination.ui

import android.view.View
import com.kylecorry.andromeda.core.ui.useService
import com.kylecorry.andromeda.fragments.useBackgroundMemo
import com.kylecorry.trail_sense.shared.views.Toolbar
import com.kylecorry.sol.math.arithmetic.Arithmetic
import com.kylecorry.sol.science.geophysics.Geophysics
import com.kylecorry.sol.units.CompassDirection
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.shared.alerts.MultiLoadingIndicator
import com.kylecorry.trail_sense.shared.alerts.ViewLoadingIndicator
import com.kylecorry.trail_sense.shared.extensions.TrailSenseReactiveFragment
import com.kylecorry.trail_sense.shared.extensions.useCoordinateInputView
import com.kylecorry.trail_sense.shared.extensions.useLoadingIndicator
import com.kylecorry.trail_sense.shared.extensions.useLocation
import com.kylecorry.trail_sense.shared.extensions.useLocationErrorBanner

class ToolDeclinationFragment : TrailSenseReactiveFragment(R.layout.fragment_tool_declination) {
    override fun update() {
        val locationView = useCoordinateInputView(R.id.location, lifecycleHookTrigger)
        val titleView = useView<Toolbar>(R.id.title)
        val loadingView = useView<View>(R.id.loading)
        val declinationArrowView = useView<DeclinationView>(R.id.declination)
        val resumed = lifecycleHookTrigger.onResume()
        val current = useLocation(resumed)
        val formatter = useService<FormatService>()
        val (enteredLocation, setEnteredLocation) = useState<Coordinate?>(null)
        val location = enteredLocation ?: current.location
        useLocationErrorBanner(current.takeIf { enteredLocation == null }, resumed)
        val declination = useBackgroundMemo(location) {
            Geophysics.getGeomagneticDeclination(location)
        }
        val loadingIndicator = useMemo(locationView, loadingView) {
            MultiLoadingIndicator(
                listOf(
                    ViewLoadingIndicator(locationView, true),
                    ViewLoadingIndicator(loadingView)
                )
            )
        }

        useLoadingIndicator(enteredLocation == null && !current.isUpToDate, loadingIndicator)

        useEffect(locationView, current.location) {
            if (enteredLocation == null || locationView.coordinate == null) {
                locationView.setOnCoordinateChangeListener(null)
                locationView.coordinate = location
                locationView.setOnCoordinateChangeListener { it?.let(setEnteredLocation) }
            }
        }

        useEffect(titleView, declination, formatter) {
            val actualDeclination = declination ?: 0f

            titleView.title.text = if (Arithmetic.isZero(actualDeclination, 0.05f)) {
                formatter.formatDegrees(actualDeclination, 1)
            } else {
                "${formatter.formatDegrees(actualDeclination, 1)} (${
                    formatter.formatDirection(
                        if (actualDeclination < 0) {
                            CompassDirection.West
                        } else {
                            CompassDirection.East
                        }
                    )
                })"
            }
        }

        useEffect(declinationArrowView, declination) {
            declinationArrowView.declination = declination ?: 0f
        }
    }
}
