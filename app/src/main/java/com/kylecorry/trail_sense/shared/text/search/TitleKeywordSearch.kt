package com.kylecorry.trail_sense.shared.text.search

class TitleKeywordSearch<T>(
    private val items: List<T>,
    private val toSearchItem: (T) -> SearchItem
) {

    private val strategy = AggregateSearchStrategy(
        TitleMatchSearchStrategy(TextMatchStrategy.StartsWith) to 0.5f,
        TitleMatchSearchStrategy(TextMatchStrategy.Contains) to 0.2f,
        KeywordMatchSearchStrategy() to 0.2f,
        MultilingualFuzzySearchStrategy() to 0.1f
    )

    fun search(query: String): List<T> {
        if (query.isBlank()) return emptyList()

        val scored = items.mapNotNull { item ->
            val score = strategy.getSearchScore(query, toSearchItem(item))
            if (score > 0f) item to score else null
        }.sortedByDescending { it.second }

        return scored
            .filter { it.second > 0.1f }
            .map { it.first }
    }
}
