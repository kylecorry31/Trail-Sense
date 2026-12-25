package com.kylecorry.trail_sense.shared.views

import android.content.Context
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.view.isInvisible
import com.google.android.material.divider.MaterialDivider
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.FormatService

sealed interface DetailsSection {
    /**
     * @param columns the names of the two columns of values
     * @param rows the label of each row, and its value in each column
     */
    data class Table(val columns: List<String>, val rows: List<Pair<String, List<String>>>) : DetailsSection

    /**
     * @param values up to three labels and their values, which are next to each other
     */
    data class Values(val values: List<Pair<String, String>>) : DetailsSection
}

class DetailsView(context: Context, attrs: AttributeSet?) : LinearLayout(context, attrs) {

    private val formatter = FormatService.getInstance(context)
    private var details = emptyList<DetailsSection>()

    init {
        orientation = VERTICAL
    }

    fun show(details: List<DetailsSection>) {
        if (details == this.details) {
            return
        }
        this.details = details
        removeAllViews()
        for (section in details) {
            addView(MaterialDivider(context))
            when (section) {
                is DetailsSection.Table -> addTable(section)
                is DetailsSection.Values -> addValues(section)
            }
        }
    }

    private fun addTable(table: DetailsSection.Table) {
        val header = addRow(R.layout.view_details_table_header, listOf("") + table.columns)
        header.importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        for ((label, values) in table.rows) {
            val row = addRow(R.layout.view_details_table_row, listOf(label) + values)
            val descriptions = table.columns.zip(values) { column, value -> "$column $value" }
            row.contentDescription = formatter.join(label, *descriptions.toTypedArray())
        }
    }

    private fun addValues(section: DetailsSection.Values) {
        val row = LayoutInflater.from(context).inflate(R.layout.view_details_values, this, false) as ViewGroup
        for (index in 0 until row.childCount) {
            val column = row.getChildAt(index) as ViewGroup
            val value = section.values.getOrNull(index)
            column.isInvisible = value == null
            (column.getChildAt(0) as TextView).text = value?.first
            (column.getChildAt(1) as TextView).text = value?.second
        }
        addView(row)
    }

    private fun addRow(layout: Int, texts: List<String>): ViewGroup {
        val row = LayoutInflater.from(context).inflate(layout, this, false) as ViewGroup
        texts.forEachIndexed { index, text -> (row.getChildAt(index) as TextView).text = text }
        addView(row)
        return row
    }
}
