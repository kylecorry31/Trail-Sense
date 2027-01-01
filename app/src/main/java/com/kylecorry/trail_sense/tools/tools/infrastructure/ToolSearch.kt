package com.kylecorry.trail_sense.tools.tools.infrastructure

import android.content.Context
import com.kylecorry.trail_sense.shared.text.search.SearchItem
import com.kylecorry.trail_sense.shared.text.search.TitleKeywordSearch

class ToolSearch(context: Context) {

    private val keywords = ToolKeywordLoader.load(context)
    private val search = TitleKeywordSearch(Tools.getTools(context)) { tool ->
        SearchItem(
            tool.id.toString(),
            tool.name,
            keywords[tool.id] ?: emptySet()
        )
    }

    fun search(query: String): List<Tool> {
        return search.search(query)
    }
}
