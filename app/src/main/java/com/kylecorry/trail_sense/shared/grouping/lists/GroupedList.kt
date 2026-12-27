package com.kylecorry.trail_sense.shared.grouping.lists

import com.kylecorry.trail_sense.shared.grouping.Groupable

/**
 * @param summaries the summary of every item nested at any depth in a group, by group ID
 */
class GroupedList<T : Groupable, Summary>(
    val items: List<T>,
    private val summaries: Map<Long, List<Summary>>,
    private val summarize: (T) -> Summary
) {

    operator fun plus(item: T): GroupedList<T, Summary> {
        return GroupedList(items + item, summaries, summarize)
    }

    fun <Value : Comparable<Value>> sortedBy(aggregate: (List<Summary>) -> Value): List<T> {
        return withValues(aggregate).sortedBy { it.second }.map { it.first }
    }

    fun <Value : Comparable<Value>> sortedByDescending(aggregate: (List<Summary>) -> Value): List<T> {
        return withValues(aggregate).sortedByDescending { it.second }.map { it.first }
    }

    private fun <Value> withValues(aggregate: (List<Summary>) -> Value): List<Pair<T, Value>> {
        return items.map { item ->
            val contents = if (item.isGroup) summaries[item.id].orEmpty() else listOf(summarize(item))
            item to aggregate(contents)
        }
    }
}
