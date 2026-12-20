package com.kylecorry.trail_sense.tools.paths.ui

import android.content.res.ColorStateList
import com.google.android.material.button.MaterialButton
import com.google.android.material.color.MaterialColors

fun MaterialButton.setRecommended(recommended: Boolean) {
    val (background, foreground) = if (recommended) {
        androidx.appcompat.R.attr.colorPrimary to com.google.android.material.R.attr.colorOnPrimary
    } else {
        com.google.android.material.R.attr.colorSecondaryContainer to
                com.google.android.material.R.attr.colorOnSecondaryContainer
    }
    backgroundTintList = ColorStateList.valueOf(MaterialColors.getColor(this, background))
    setTextColor(MaterialColors.getColor(this, foreground))
}
