package com.kylecorry.trail_sense.tools.guide.infrastructure

import android.content.Context
import com.kylecorry.trail_sense.shared.text.search.SearchItem
import com.kylecorry.trail_sense.shared.text.search.TitleKeywordSearch
import com.kylecorry.trail_sense.tools.guide.domain.UserGuide
import com.kylecorry.trail_sense.tools.tools.infrastructure.ToolKeywordLoader

class UserGuideSearch(context: Context, guides: List<UserGuide>) {

    private val keywords = ToolKeywordLoader.load(context)
    private val search = TitleKeywordSearch(guides) { guide ->
        SearchItem(
            guide.contents.toString(),
            guide.name,
            keywords[guide.toolId] ?: emptySet()
        )
    }

    fun search(query: String): List<UserGuide> {
        return search.search(query)
    }
}
