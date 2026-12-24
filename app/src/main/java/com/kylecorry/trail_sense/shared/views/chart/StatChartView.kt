package com.kylecorry.trail_sense.shared.views.chart

import android.content.Context
import android.util.AttributeSet
import android.view.LayoutInflater
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.IdRes
import androidx.core.view.children
import androidx.core.view.updateLayoutParams
import com.google.android.flexbox.FlexboxLayout
import com.kylecorry.andromeda.core.system.Resources
import com.kylecorry.andromeda.core.ui.Colors.withAlpha
import com.kylecorry.andromeda.views.chart.Chart
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.views.SelectableStatCardView
import com.kylecorry.trail_sense.shared.views.chart.data.MarkerChartLayer

data class ChartStat(@param:IdRes val id: Int, val name: String, val value: String)

class StatChartView(context: Context, attrs: AttributeSet?) : LinearLayout(context, attrs) {

    val chart: Chart
    val selectionLabel: ChartMarkerLabelView
    val source: TextView
    val marker: MarkerChartLayer
    private val statCards: FlexboxLayout

    init {
        orientation = VERTICAL
        inflate(context, R.layout.view_stat_chart, this)
        chart = findViewById(R.id.chart)
        selectionLabel = findViewById(R.id.chart_selection)
        source = findViewById(R.id.chart_source)
        statCards = findViewById(R.id.chart_stats)
        marker = MarkerChartLayer(Resources.androidTextColorPrimary(context).withAlpha(90)) {
            selectionLabel.moveTo(chart, it)
        }
        chart.setShouldRerenderEveryCycle(false)
    }

    fun showStats(stats: List<ChartStat>, @IdRes selectedId: Int, onSelect: (id: Int) -> Unit) {
        if (stats.map { it.id } != statCards.children.map { it.id }.toList()) {
            createCards(stats)
        }
        stats.forEach { stat ->
            val card = statCards.findViewById<SelectableStatCardView>(stat.id)
            card.show(stat.value, stat.name)
            card.isChecked = stat.id == selectedId
            card.setOnClickListener { onSelect(stat.id) }
        }
    }

    private fun createCards(stats: List<ChartStat>) {
        val columns = if (stats.size <= MAX_COLUMNS) stats.size else 2
        val inflater = LayoutInflater.from(context)
        statCards.removeAllViews()
        stats.forEach {
            val card = inflater.inflate(R.layout.view_stat_chart_stat, statCards, false)
            card.id = it.id
            card.updateLayoutParams<FlexboxLayout.LayoutParams> {
                flexBasisPercent = 1f / columns - ROUNDING_MARGIN
            }
            statCards.addView(card)
        }
    }

    private companion object {
        const val MAX_COLUMNS = 3

        // WHY: Flexbox rounds each width to a pixel, so exact fractions can add up to more than the row and wrap
        const val ROUNDING_MARGIN = 0.01f
    }
}
