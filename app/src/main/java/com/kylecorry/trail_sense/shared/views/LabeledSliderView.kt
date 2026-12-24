package com.kylecorry.trail_sense.shared.views

import android.content.Context
import android.content.res.ColorStateList
import android.util.AttributeSet
import android.widget.FrameLayout
import android.widget.TextView
import com.google.android.material.slider.Slider
import com.kylecorry.andromeda.core.system.Resources
import com.kylecorry.andromeda.core.ui.Colors.withAlpha
import com.kylecorry.trail_sense.R
import kotlin.math.min

class LabeledSliderView(context: Context, attrs: AttributeSet? = null) :
    FrameLayout(context, attrs) {

    private val slider: Slider
    private val labelView: TextView
    private val valueView: TextView
    private val thumbTint: ColorStateList
    private val fadedThumbTint: ColorStateList
    private val thumbGap = Resources.dp(context, THUMB_GAP_DP)
    private var listener: ((value: Float) -> Unit)? = null

    var label: CharSequence
        get() = labelView.text
        set(value) {
            labelView.text = value
            slider.contentDescription = value
        }

    var valueFrom: Float
        get() = slider.valueFrom
        set(value) {
            slider.valueFrom = value
        }

    var valueTo: Float
        get() = slider.valueTo
        set(value) {
            slider.valueTo = value
        }

    var value: Float
        get() = slider.value
        set(value) {
            slider.value = value
        }

    var valueFormatter: (value: Float) -> String = { it.toString() }
        set(value) {
            field = value
            slider.setLabelFormatter { value(it) }
            updateValueText()
        }

    init {
        inflate(context, R.layout.view_labeled_slider, this)
        slider = findViewById(R.id.labeled_slider_slider)
        labelView = findViewById(R.id.labeled_slider_label)
        valueView = findViewById(R.id.labeled_slider_value)
        thumbTint = slider.thumbTintList
        fadedThumbTint = ColorStateList.valueOf(thumbTint.defaultColor.withAlpha(FADED_THUMB_ALPHA))
        slider.addOnChangeListener { _, value, fromUser ->
            updateValueText()
            if (fromUser) {
                listener?.invoke(value)
            }
        }
    }

    fun setOnUserChangeListener(listener: ((value: Float) -> Unit)?) {
        this.listener = listener
    }

    override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
        super.onLayout(changed, left, top, right, bottom)
        keepTextReadable()
    }

    private fun updateValueText() {
        valueView.text = valueFormatter(slider.value)
        keepTextReadable()
    }

    private fun keepTextReadable() {
        val percent = (slider.value - slider.valueFrom) / (slider.valueTo - slider.valueFrom)
        val sliderStart = (slider.width - width) / -2f
        val thumb = sliderStart + slider.trackSidePadding + percent * slider.trackWidth

        val labelStart = (labelView.layoutParams as LayoutParams).marginStart
        val labelEnd = labelStart + getTextWidth(labelView)
        val thumbRadius = slider.thumbWidth / 2f
        val isThumbBehindLabel = thumb + thumbRadius > labelStart && thumb - thumbRadius < labelEnd
        slider.thumbTintList = if (isThumbBehindLabel) fadedThumbTint else thumbTint

        val valueEnd = width - (valueView.layoutParams as LayoutParams).marginEnd
        val valueStart = valueEnd - getTextWidth(valueView)
        val valueOffset = if (thumb + thumbGap > valueStart) min(0f, thumb - thumbGap - valueEnd) else 0f
        valueView.translationX = if (layoutDirection == LAYOUT_DIRECTION_RTL) -valueOffset else valueOffset
    }

    private fun getTextWidth(view: TextView): Float {
        return view.paint.measureText(view.text.toString())
    }

    companion object {
        private const val THUMB_GAP_DP = 12f
        private const val FADED_THUMB_ALPHA = 128
    }
}
