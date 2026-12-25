package com.kylecorry.trail_sense.tools.tools.infrastructure

/**
 * @param id identifies the setting within its widget
 * @param options the saved values and their names, where the first is the default
 */
class ToolWidgetSetting(val id: String, val name: String, val options: List<Pair<String, String>>)
