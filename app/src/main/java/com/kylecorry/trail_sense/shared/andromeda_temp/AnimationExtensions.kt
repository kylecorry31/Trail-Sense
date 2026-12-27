package com.kylecorry.trail_sense.shared.andromeda_temp

import android.content.Context
import android.provider.Settings

fun Context.areAnimationsEnabled(): Boolean {
    return Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) > 0f
}
