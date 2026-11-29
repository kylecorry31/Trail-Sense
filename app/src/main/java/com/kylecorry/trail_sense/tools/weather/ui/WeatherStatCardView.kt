package com.kylecorry.trail_sense.tools.weather.ui

import android.content.Context
import android.util.AttributeSet
import android.widget.TextView
import androidx.core.view.isVisible
import com.google.android.material.card.MaterialCardView
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.tools.weather.ui.fields.WeatherStat

class WeatherStatCardView(context: Context, attrs: AttributeSet?) : MaterialCardView(context, attrs) {

    private val title: TextView
    private val value: TextView
    private val description: TextView

    init {
        inflate(context, R.layout.view_weather_stat_card, this)
        title = findViewById(R.id.stat_title)
        value = findViewById(R.id.stat_value)
        description = findViewById(R.id.stat_description)
    }

    /**
     * Hides the card when [stat] is null
     */
    fun show(stat: WeatherStat?) {
        isVisible = stat != null
        stat ?: return
        title.text = stat.title
        value.text = stat.value
        description.text = stat.description
        description.isVisible = stat.description != null
        setOnClickListener(stat.onClick?.let { onClick -> OnClickListener { onClick() } })
        isClickable = stat.onClick != null
        description.setOnClickListener(stat.onDescriptionClick?.let { onClick -> OnClickListener { onClick() } })
        description.isClickable = stat.onDescriptionClick != null
    }
}
