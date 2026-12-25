package com.kylecorry.trail_sense.tools.ruler.quickactions

import android.view.ViewGroup
import androidx.coordinatorlayout.widget.CoordinatorLayout
import androidx.fragment.app.Fragment
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.navigation.fragment.findNavController
import com.kylecorry.andromeda.core.system.Resources
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.QuickActionButton
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.shared.openTool
import com.kylecorry.trail_sense.shared.quickactions.QuickActionButtonView
import com.kylecorry.trail_sense.tools.ruler.ui.RulerView
import com.kylecorry.trail_sense.tools.tools.infrastructure.Tools

class QuickActionRuler(
    btn: QuickActionButtonView,
    fragment: Fragment,
) : QuickActionButton(btn, fragment) {
    private val prefs by lazy { UserPreferences(context) }

    private val root by lazy {
        fragment.requireActivity().findViewById<CoordinatorLayout>(R.id.coordinator)
    }

    private val visibleRuler: RulerView?
        get() = root.findViewById(R.id.quick_action_ruler)

    override fun onCreate() {
        super.onCreate()
        setIcon(R.drawable.ruler)
    }

    override fun onResume() {
        super.onResume()
        setState(visibleRuler != null)
    }

    override fun onClick() {
        super.onClick()
        if (visibleRuler != null) {
            hideRuler()
        } else {
            showRuler()
        }
    }

    override fun onLongClick(): Boolean {
        super.onLongClick()
        fragment.findNavController().openTool(Tools.RULER)
        return true
    }

    private fun showRuler() {
        val ruler = RulerView(context)
        ruler.id = R.id.quick_action_ruler
        ruler.setBackgroundColor(
            Resources.getAndroidColorAttr(
                context,
                com.google.android.material.R.attr.colorSurfaceContainer
            )
        )
        ruler.layoutParams = CoordinatorLayout.LayoutParams(
            Resources.dp(context, 80f).toInt(),
            ViewGroup.LayoutParams.MATCH_PARENT
        ).apply {
            bottomMargin = root.findViewById<ViewGroup>(R.id.bottom_navigation).height
        }
        ruler.metric = prefs.baseDistanceUnits.isMetric
        ruler.setOnTouchListener { hideRuler() }
        root.addView(ruler)
        setState(true)

        fragment.viewLifecycleOwner.lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onPause(owner: LifecycleOwner) {
                owner.lifecycle.removeObserver(this)
                hideRuler()
            }
        })
    }

    private fun hideRuler() {
        visibleRuler?.let { root.removeView(it) }
        setState(false)
    }
}
