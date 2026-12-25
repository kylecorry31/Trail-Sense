package com.kylecorry.trail_sense.tools.tools.widgets

import android.content.Context
import com.kylecorry.andromeda.core.cache.DependencyRegistry
import com.kylecorry.andromeda.preferences.SharedPreferences
import com.kylecorry.luna.text.toLongCompat
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.data.Identifiable
import com.kylecorry.trail_sense.shared.preferences.PreferencesSubsystem
import com.kylecorry.trail_sense.shared.withId
import com.kylecorry.trail_sense.tools.tools.infrastructure.ToolWidget

enum class WidgetTheme(
    override val id: Long,
    val themeId: Int?,
    val layoutId: Int?,
    val staticThemeId: Int? = themeId,
    val staticLayoutId: Int? = layoutId
) : Identifiable {
    System(
        1,
        R.style.WidgetTheme,
        R.layout.widget_theme_system,
        R.style.WidgetThemeStatic,
        R.layout.widget_theme_system_static
    ),
    TransparentBlack(
        2,
        R.style.WidgetTheme_TransparentBlack,
        R.layout.widget_theme_transparent_black,
        R.style.WidgetThemeStatic_TransparentBlack,
        R.layout.widget_theme_transparent_black_static
    ),
    TransparentWhite(
        3,
        R.style.WidgetTheme_TransparentWhite,
        R.layout.widget_theme_transparent_white,
        R.style.WidgetThemeStatic_TransparentWhite,
        R.layout.widget_theme_transparent_white_static
    ),
}

class WidgetPreferences(
    private val context: Context,
    private val widget: ToolWidget,
    private val appWidgetId: Int
) {

    private val prefs = SharedPreferences(
        context,
        "${context.packageName}_widget_preferences",
        commitChanges = true
    )

    private val appPrefs = DependencyRegistry.get<PreferencesSubsystem>().preferences

    fun setTheme(theme: WidgetTheme) {
        prefs.putLong(getThemeKey(appWidgetId), theme.id)
    }

    fun getTheme(): WidgetTheme {
        val colorId =
            prefs.getLong(getThemeKey(appWidgetId))
                ?: appPrefs.getString(context.getString(R.string.pref_default_widget_theme))
                    ?.toLongCompat()
                ?: WidgetTheme.System.id
        return WidgetTheme.entries.withId(colorId) ?: WidgetTheme.System
    }

    fun setSetting(id: String, value: String) {
        prefs.putString(getSettingKey(appWidgetId, id), value)
    }

    fun getSetting(id: String): String {
        return prefs.getString(getSettingKey(appWidgetId, id))
            ?: widget.settings.first { it.id == id }.options.first().first
    }

    fun clear() {
        prefs.remove(getThemeKey(appWidgetId))
        widget.settings.forEach { prefs.remove(getSettingKey(appWidgetId, it.id)) }
    }

    private fun getThemeKey(appWidgetId: Int) = "pref_background_color_$appWidgetId"

    private fun getSettingKey(appWidgetId: Int, id: String) = "pref_setting_${appWidgetId}_$id"
}
