package com.kylecorry.trail_sense.shared.views

import android.os.Build
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.accessibility.AccessibilityManager
import android.widget.FrameLayout
import android.widget.TextView
import androidx.coordinatorlayout.widget.CoordinatorLayout
import com.google.android.material.button.MaterialButton
import com.google.android.material.snackbar.BaseTransientBottomBar
import com.google.android.material.snackbar.ContentViewCallback as SnackbarContentViewCallback
import com.kylecorry.trail_sense.R

class TwoActionSnackbar private constructor(
    parent: ViewGroup,
    content: View
) : BaseTransientBottomBar<TwoActionSnackbar>(
    parent,
    content,
    object : SnackbarContentViewCallback {
        override fun animateContentIn(delay: Int, duration: Int) {
            content.alpha = 0f
            content.animate().alpha(1f).setStartDelay(delay.toLong()).setDuration(duration.toLong()).start()
        }

        override fun animateContentOut(delay: Int, duration: Int) {
            content.animate().alpha(0f).setStartDelay(delay.toLong()).setDuration(duration.toLong()).start()
        }
    }
) {

    data class Action(val label: CharSequence, val onClick: () -> Unit = {})

    override fun getDuration(): Int {
        val duration = super.getDuration()
        if (duration == LENGTH_INDEFINITE) return duration

        val accessibility = context.getSystemService(AccessibilityManager::class.java) ?: return duration
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            return accessibility.getRecommendedTimeoutMillis(
                duration,
                AccessibilityManager.FLAG_CONTENT_TEXT or AccessibilityManager.FLAG_CONTENT_CONTROLS
            )
        }
        return if (accessibility.isTouchExplorationEnabled) LENGTH_INDEFINITE else duration
    }

    companion object {
        fun show(
            anchorView: View,
            message: CharSequence,
            durationMillis: Int,
            primaryAction: Action,
            secondaryAction: Action
        ): TwoActionSnackbar {
            require(durationMillis > 0 || durationMillis == LENGTH_INDEFINITE)
            val parents = generateSequence(anchorView.parent) { it.parent }.filterIsInstance<ViewGroup>()
            val parent = parents.firstOrNull { it is CoordinatorLayout || it.id == android.R.id.content }
                ?: requireNotNull(parents.filterIsInstance<FrameLayout>().lastOrNull())
            val content = LayoutInflater.from(anchorView.context)
                .inflate(R.layout.view_two_action_snackbar, parent, false)
            val snackbar = TwoActionSnackbar(parent, content)
            val primary = content.findViewById<MaterialButton>(R.id.two_action_snackbar_primary)
            val secondary = content.findViewById<MaterialButton>(R.id.two_action_snackbar_secondary)
            content.findViewById<TextView>(R.id.two_action_snackbar_message).text = message

            fun bindAction(button: MaterialButton, action: Action) {
                button.text = action.label
                button.setOnClickListener {
                    primary.isEnabled = false
                    secondary.isEnabled = false
                    snackbar.dispatchDismiss(BaseCallback.DISMISS_EVENT_ACTION)
                    action.onClick()
                }
            }

            bindAction(primary, primaryAction)
            bindAction(secondary, secondaryAction)
            snackbar.setAnchorView(anchorView)
            snackbar.setAnchorViewLayoutListenerEnabled(true)
            snackbar.setDuration(durationMillis)
            snackbar.show()
            return snackbar
        }
    }
}
