package com.kylecorry.trail_sense.shared.views

import android.content.Context
import android.util.AttributeSet
import android.view.View
import android.widget.CheckBox
import android.widget.TextView
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.core.view.isVisible
import com.kylecorry.andromeda.alerts.Alerts
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.databinding.ViewErrorBannerBinding
import com.kylecorry.trail_sense.shared.ErrorBannerReason
import com.kylecorry.trail_sense.shared.UserPreferences

class ErrorBannerView(context: Context, attrs: AttributeSet?) : ConstraintLayout(context, attrs) {

    private val binding: ViewErrorBannerBinding

    private val errors: MutableList<UserError> = mutableListOf()

    private val prefs by lazy { UserPreferences(this.context) }

    var onVisibilityChange: () -> Unit = {}

    private var onAction: (() -> Unit)? = null

    init {
        inflate(context, R.layout.view_error_banner, this)
        binding = ViewErrorBannerBinding.bind(this)
        binding.errorBanner.setOnClickListener {
            val error = synchronized(this) {
                errors.firstOrNull()
            }
            if (error != null) {
                showDetails(error)
            }
        }
        binding.errorAction.setOnClickListener {
            onAction?.invoke()
        }
        binding.errorClose.setOnClickListener {
            val reason = synchronized(this) {
                errors.firstOrNull()?.reason
            }
            if (reason != null) {
                dismiss(reason)
            }
        }
    }

    fun report(error: UserError) {
        if (!prefs.errors.canShowError(error.reason)) {
            return
        }
        synchronized(this) {
            errors.removeAll { it.reason == error.reason }
            errors.add(error)
            errors.sortBy { it.reason.id }
        }
        displayNextError()
        show()
    }

    fun dismiss(reason: ErrorBannerReason) {
        synchronized(this) {
            errors.removeAll { it.reason == reason }
        }
        displayNextError()
    }

    fun dismissAll() {
        synchronized(this) {
            errors.clear()
        }
        displayNextError()
    }

    private fun displayNextError() {
        val first = synchronized(this) {
            errors.firstOrNull()
        }
        if (first != null) {
            displayError(first)
        } else {
            onAction = null
            hide()
        }
    }

    private fun displayError(error: UserError) {
        binding.errorText.text = error.title
        binding.errorAction.text = error.action
        binding.errorIcon.setImageResource(error.icon)
        onAction = error.onAction
        binding.errorAction.isVisible = !error.action.isNullOrEmpty()
    }

    private fun showDetails(error: UserError) {
        val view = inflate(context, R.layout.view_error_banner_details, null)
        val doNotShowAgain = view.findViewById<CheckBox>(R.id.do_not_show_again)
        view.findViewById<TextView>(R.id.error_subtitle).text = error.subtitle
        view.findViewById<View>(R.id.error_subtitle_scroll).isVisible = error.subtitle != null
        Alerts.dialog(
            context,
            error.title,
            contentView = view
        ) { cancelled ->
            if (!cancelled && doNotShowAgain.isChecked) {
                prefs.errors.setCanShowError(error.reason, false)
                dismiss(error.reason)
            }
        }
    }

    fun show() {
        isVisible = true
        onVisibilityChange()
    }

    fun hide() {
        isVisible = false
        onVisibilityChange()
    }

}
