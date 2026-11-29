package com.kylecorry.trail_sense.tools.weather.ui

import android.content.Context
import android.content.res.ColorStateList
import android.util.AttributeSet
import android.widget.Button
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.core.widget.TextViewCompat
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.card.MaterialCardView
import com.kylecorry.andromeda.alerts.Alerts
import com.kylecorry.andromeda.core.system.Resources
import com.kylecorry.andromeda.core.ui.setCompoundDrawables
import com.kylecorry.andromeda.views.chart.Chart
import com.kylecorry.sol.science.meteorology.PressureCharacteristic
import com.kylecorry.sol.science.meteorology.PressureTendency
import com.kylecorry.sol.units.Pressure
import com.kylecorry.sol.units.PressureUnits
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.shared.Units
import com.kylecorry.trail_sense.tools.weather.domain.isHigh
import com.kylecorry.trail_sense.tools.weather.domain.isLow
import java.time.Duration

class PressureCardView(context: Context, attrs: AttributeSet?) : MaterialCardView(context, attrs) {

    val chart: Chart
    val marker: TextView

    var range: Duration = RANGES.last()
        set(value) {
            val closest = RANGES.firstOrNull { it >= value } ?: RANGES.last()
            field = closest
            rangeGroup.check(rangeButtons[RANGES.indexOf(closest)].id)
        }

    private val formatter by lazy { FormatService.getInstance(context) }
    private val title: TextView
    private val value: TextView
    private val tendencyName: TextView
    private val tendencyAmount: TextView
    private val system: TextView
    private val rangeGroup: MaterialButtonToggleGroup
    private val rangeButtons: List<Button>
    private var onRangeChanged: ((Duration) -> Unit)? = null

    init {
        inflate(context, R.layout.view_pressure_card, this)
        chart = findViewById(R.id.chart)
        marker = findViewById(R.id.pressure_marker)
        title = findViewById(R.id.pressure_title)
        value = findViewById(R.id.pressure_value)
        tendencyName = findViewById(R.id.pressure_tendency_name)
        tendencyAmount = findViewById(R.id.pressure_tendency)
        system = findViewById(R.id.pressure_system)
        rangeGroup = findViewById(R.id.pressure_range)
        rangeButtons = listOf(
            findViewById(R.id.pressure_range_6h),
            findViewById(R.id.pressure_range_12h),
            findViewById(R.id.pressure_range_24h),
            findViewById(R.id.pressure_range_48h)
        )
        rangeButtons.zip(RANGES).forEach { (button, range) ->
            button.text = formatter.formatDuration(range, short = true)
        }
        rangeGroup.check(rangeButtons[RANGES.indexOf(range)].id)
        rangeGroup.addOnButtonCheckedListener { _, checkedId, isChecked ->
            val selected = RANGES[rangeButtons.indexOfFirst { it.id == checkedId }]
            if (isChecked && selected != range) {
                range = selected
                onRangeChanged?.invoke(range)
            }
        }
    }

    fun setOnRangeChangedListener(listener: (Duration) -> Unit) {
        onRangeChanged = listener
    }

    fun show(pressure: Pressure?, tendency: PressureTendency, units: PressureUnits, isSeaLevel: Boolean) {
        title.text = context.getString(if (isSeaLevel) R.string.pref_use_sea_level_pressure_title else R.string.pressure)
        value.text = pressure?.let {
            formatter.formatPressure(it.convertTo(units), Units.getDecimalPlaces(units))
        } ?: context.getString(R.string.dash)
        showTendency(tendency, units)
        showSystem(pressure)
    }

    private fun showTendency(tendency: PressureTendency, units: PressureUnits) {
        tendencyName.text = formatCharacteristic(tendency.characteristic)
        tendencyName.setCompoundDrawables(
            size = Resources.dp(context, 16f).toInt(),
            left = PressureCharacteristicImageMapper().getImageResource(tendency.characteristic)
        )
        TextViewCompat.setCompoundDrawableTintList(
            tendencyName,
            ColorStateList.valueOf(tendencyName.currentTextColor)
        )
        tendencyAmount.text = context.getString(
            R.string.pressure_tendency_format_2,
            formatter.formatPressure(
                Pressure.hpa(tendency.amount).convertTo(units),
                Units.getDecimalPlaces(units) + 1
            )
        )
    }

    private fun showSystem(pressure: Pressure?) {
        val pressureSystem = when {
            pressure == null -> null
            pressure.isHigh() -> R.string.high_pressure to R.string.high_pressure_system_description
            pressure.isLow() -> R.string.low_pressure to R.string.low_pressure_system_description
            else -> null
        }
        system.isVisible = pressureSystem != null
        pressureSystem ?: return
        val (name, description) = pressureSystem
        system.text = context.getString(R.string.pressure_system_value, context.getString(name))
        system.setOnClickListener {
            Alerts.dialog(context, context.getString(name), context.getString(description), cancelText = null)
        }
    }

    private fun formatCharacteristic(characteristic: PressureCharacteristic): String {
        return context.getString(
            when (characteristic) {
                PressureCharacteristic.FallingFast -> R.string.pressure_falling_fast
                PressureCharacteristic.Falling -> R.string.pressure_falling
                PressureCharacteristic.Steady -> R.string.pressure_steady
                PressureCharacteristic.Rising -> R.string.pressure_rising
                PressureCharacteristic.RisingFast -> R.string.pressure_rising_fast
            }
        )
    }

    companion object {
        private val RANGES = listOf(6L, 12L, 24L, 48L).map { Duration.ofHours(it) }
    }
}
