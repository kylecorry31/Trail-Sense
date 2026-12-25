package com.kylecorry.trail_sense.tools.tools.widgets

import android.content.Context
import android.content.res.Configuration
import android.widget.RemoteViews
import androidx.annotation.DrawableRes
import androidx.annotation.LayoutRes
import androidx.core.graphics.drawable.toBitmap
import com.kylecorry.andromeda.core.system.Resources
import com.kylecorry.andromeda.views.remote.setImageViewResourceAsIcon
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.main.getAppService
import com.kylecorry.trail_sense.shared.UserPreferences

object WidgetHelper {

    fun createThemedRemoteViews(
        context: Context,
        theme: WidgetTheme?,
        @LayoutRes layoutId: Int
    ): RemoteViews {
        val frameLayoutId = if (useDynamicColors()) theme?.layoutId else theme?.staticLayoutId
        applyTheme(context, theme)

        val frame =
            RemoteViews(context.packageName, frameLayoutId ?: R.layout.widget_theme_in_app)
        val child = RemoteViews(context.packageName, layoutId)
        frame.removeAllViews(R.id.widget_frame)
        frame.addView(R.id.widget_frame, child)
        return frame
    }

    fun createThemedContext(context: Context, theme: WidgetTheme, isNight: Boolean): Context {
        val nightMode = if (isNight) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
        val configuration = Configuration(context.resources.configuration).apply {
            uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or nightMode
        }
        return context.createConfigurationContext(configuration).also { applyTheme(it, theme) }
    }

    private fun applyTheme(context: Context, theme: WidgetTheme?) {
        val themeId = if (useDynamicColors()) theme?.themeId else theme?.staticThemeId
        if (themeId != null) {
            Resources.reloadTheme(context, themeId)
        }
    }

    private fun useDynamicColors(): Boolean {
        val prefs = getAppService<UserPreferences>()
        return !prefs.useAppThemeForWidgets || prefs.useDynamicColors
    }

    // WHY: On some devices Icon.createWithResource doesn't render vector drawables in RemoteViews, so the compatibility setting rasterizes them
    fun setIcon(
        context: Context,
        views: RemoteViews,
        viewId: Int,
        @DrawableRes resourceId: Int,
        sizeDp: Float = 32f
    ) {
        if (getAppService<UserPreferences>().useWidgetIconCompatibilityMode) {
            val size = Resources.dp(context, sizeDp).toInt()
            val bitmap = Resources.drawable(context, resourceId)?.toBitmap(size, size)
            views.setImageViewBitmap(viewId, bitmap)
        } else {
            views.setImageViewResourceAsIcon(context, viewId, resourceId)
        }
    }

}
