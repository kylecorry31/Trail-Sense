package com.kylecorry.trail_sense.shared.text

import android.content.Context
import android.text.SpannableStringBuilder
import android.text.style.ImageSpan
import androidx.core.text.inSpans
import com.kylecorry.andromeda.core.system.Resources
import com.kylecorry.andromeda.core.ui.Colors
import com.kylecorry.trail_sense.R

fun SpannableStringBuilder.appendHiddenIndicator(context: Context) {
    val icon = Resources.drawable(context, R.drawable.ic_not_visible)?.mutate() ?: return
    val size = Resources.dp(context, 16f).toInt()
    icon.setBounds(0, 0, size, size)
    Colors.setImageColor(icon, Resources.androidTextColorSecondary(context))
    inSpans(ImageSpan(icon, ImageSpan.ALIGN_BOTTOM)) {
        append(context.getString(R.string.hidden))
    }
    append("  ")
}
