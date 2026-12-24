package com.kylecorry.trail_sense.shared.views

import android.content.Context
import android.util.AttributeSet
import android.widget.TextView
import com.google.android.material.card.MaterialCardView
import com.kylecorry.trail_sense.R

class SelectableStatCardView(context: Context, attrs: AttributeSet?) :
    MaterialCardView(context, attrs) {

    private val valueView: TextView
    private val nameView: TextView

    init {
        inflate(context, R.layout.view_selectable_stat_card, this)
        valueView = findViewById(R.id.stat_value)
        nameView = findViewById(R.id.stat_name)
    }

    fun show(value: String, name: String) {
        valueView.text = value
        nameView.text = name
    }
}
