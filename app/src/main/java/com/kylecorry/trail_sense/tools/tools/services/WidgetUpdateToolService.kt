package com.kylecorry.trail_sense.tools.tools.services

import android.content.Context
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.settings.SettingsToolRegistration
import com.kylecorry.trail_sense.tools.tools.infrastructure.ToolService
import com.kylecorry.trail_sense.tools.tools.infrastructure.Tools
import java.time.Duration

class WidgetUpdateToolService(private val context: Context) : ToolService {

    override val id: String = SettingsToolRegistration.SERVICE_WIDGET_UPDATER

    override val name: String = context.getString(R.string.widget_updater)

    override fun getFrequency(): Duration {
        return WidgetUpdateWorker.FREQUENCY
    }

    override fun isRunning(): Boolean {
        return isEnabled() && !isBlocked()
    }

    override fun isEnabled(): Boolean {
        return Tools.hasAnyWidgetsOnHomeScreen(context)
    }

    override fun isBlocked(): Boolean {
        return false
    }

    override suspend fun enable() {
        restart()
    }

    override suspend fun disable() {
        stop()
    }

    override suspend fun restart() {
        if (isEnabled() && !isBlocked()) {
            WidgetUpdateWorker.start(context)
        } else {
            stop()
        }
    }

    override suspend fun stop() {
        WidgetUpdateWorker.stop(context)
    }
}
