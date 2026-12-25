package com.kylecorry.trail_sense.tools.tools.widgets

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import androidx.activity.enableEdgeToEdge
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updateLayoutParams
import com.kylecorry.andromeda.core.system.Resources
import com.kylecorry.andromeda.fragments.AndromedaActivity
import com.kylecorry.andromeda.fragments.ColorTheme
import com.kylecorry.andromeda.fragments.inBackground
import com.kylecorry.trail_sense.shared.views.Toolbar
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.views.MaterialSpinnerView
import com.kylecorry.trail_sense.tools.tools.infrastructure.Tools

class ToolWidgetConfigureActivity : AndromedaActivity() {

    private var appWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID

    override fun onCreate(savedInstanceState: Bundle?) {
        setColorTheme(ColorTheme.System, true)
        enableEdgeToEdge()

        super.onCreate(savedInstanceState)

        setContentView(R.layout.activity_tool_widget_configure)

        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.root)) { v, windowInsets ->
            val insets =
                windowInsets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout())
            v.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                topMargin = insets.top
                bottomMargin = insets.bottom
                leftMargin = insets.left
                rightMargin = insets.right
            }
            windowInsets
        }

        appWidgetId = intent?.extras?.getInt(
            AppWidgetManager.EXTRA_APPWIDGET_ID,
            AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID

        val resultValue = Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
        setResult(RESULT_CANCELED, resultValue)

        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) {
            finish()
            return
        }
        val widget = Tools.getWidgetFromAppWidgetId(this, appWidgetId)
        if (widget == null) {
            finish()
            return
        }

        val prefs = WidgetPreferences(this, widget, appWidgetId)
        val title = findViewById<Toolbar>(R.id.configure_widget_title)
        val spinner = findViewById<MaterialSpinnerView>(R.id.theme)
        val save = findViewById<Button>(R.id.button_save)

        title.title.text = widget.name
        spinner.setHint(getString(R.string.pref_theme_title))

        val items = listOf(
            WidgetTheme.System to getString(R.string.theme_system),
            WidgetTheme.TransparentBlack to getString(
                R.string.theme_transparent_type,
                getString(R.string.widget_theme_black_text)
            ),
            WidgetTheme.TransparentWhite to getString(
                R.string.theme_transparent_type,
                getString(R.string.widget_theme_white_text)
            )
        )

        spinner.setItems(items.map { it.second })
        spinner.setSelection(items.indexOfFirst { it.first == prefs.getTheme() })

        // WHY: Android restores text by view ID, and every spinner contains the same IDs
        findViewById<View>(R.id.root).isSaveFromParentEnabled = false

        val settingsView = findViewById<LinearLayout>(R.id.settings)
        val settingSpinners = widget.settings.map { setting ->
            val settingSpinner = MaterialSpinnerView(this, null)
            settingSpinner.setHint(setting.name)
            settingSpinner.setItems(setting.options.map { it.second })
            settingSpinner.setSelection(
                setting.options.indexOfFirst { it.first == prefs.getSetting(setting.id) }
            )
            settingsView.addView(
                settingSpinner,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = Resources.dp(this@ToolWidgetConfigureActivity, 16f).toInt() }
            )
            setting to settingSpinner
        }

        save.setOnClickListener {
            val theme = items.getOrElse(spinner.selectedItemPosition) { items[0] }.first
            prefs.setTheme(theme)
            settingSpinners.forEach { (setting, settingSpinner) ->
                val option = setting.options.getOrElse(settingSpinner.selectedItemPosition) { setting.options[0] }
                prefs.setSetting(setting.id, option.first)
            }
            inBackground {
                val widgetProvider =
                    widget.widgetClass.getConstructor().newInstance() as? AppWidgetBase
                widgetProvider?.let {
                    AppWidgetBase.forceUpdate(
                        this@ToolWidgetConfigureActivity,
                        it,
                        appWidgetId
                    )
                }

                val resultValue =
                    Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                setResult(RESULT_OK, resultValue)
                finish()
            }
        }
    }
}
