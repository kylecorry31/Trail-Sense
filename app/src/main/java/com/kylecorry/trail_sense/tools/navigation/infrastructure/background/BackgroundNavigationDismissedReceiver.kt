package com.kylecorry.trail_sense.tools.navigation.infrastructure.background

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BackgroundNavigationDismissedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context?, intent: Intent?) {
        context ?: return
        BackgroundNavigationAlerter(context).onDismissed()
    }
}
