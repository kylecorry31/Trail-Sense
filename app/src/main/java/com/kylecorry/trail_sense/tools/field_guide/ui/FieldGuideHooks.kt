package com.kylecorry.trail_sense.tools.field_guide.ui

import android.content.Context
import android.text.style.TextAppearanceSpan
import androidx.annotation.StringRes
import androidx.core.text.buildSpannedString
import androidx.core.text.inSpans
import com.kylecorry.andromeda.core.ui.ReactiveComponent
import com.kylecorry.andromeda.core.ui.useCallback
import com.kylecorry.andromeda.core.ui.useService
import com.kylecorry.andromeda.fragments.useBackgroundCallback
import com.kylecorry.andromeda.views.list.AndromedaListView
import com.kylecorry.andromeda.views.list.ListItem
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.extensions.useSearch
import com.kylecorry.trail_sense.shared.views.SearchView
import com.kylecorry.trail_sense.tools.field_guide.domain.FieldGuidePage
import com.kylecorry.trail_sense.tools.field_guide.domain.FieldGuidePageTag
import com.kylecorry.trail_sense.tools.field_guide.domain.FieldGuideService

fun ReactiveComponent.useLoadPages(
    filter: String,
    tagFilter: FieldGuidePageTag?
): Pair<List<FieldGuidePage>, () -> Unit> {
    val service = useService<FieldGuideService>()
    val (pages, setPages) = useState(listOf<FieldGuidePage>())
    val reloadCallback = useBackgroundCallback {
        setPages(service.getAllPages())
    }
    val reload = useCallback<Unit>(reloadCallback) {
        reloadCallback()
    }

    val filteredPages = useMemo(pages, filter, tagFilter) {
        service.filterPages(pages, filter, tagFilter)
    }

    useEffect(reload) {
        reload()
    }

    return filteredPages to reload
}

private val headingTags = listOf(
    FieldGuidePageTag.Plant,
    FieldGuidePageTag.Fungus,
    FieldGuidePageTag.Animal,
    FieldGuidePageTag.Mammal,
    FieldGuidePageTag.Bird,
    FieldGuidePageTag.Reptile,
    FieldGuidePageTag.Amphibian,
    FieldGuidePageTag.Fish,
    FieldGuidePageTag.Invertebrate,
    FieldGuidePageTag.Rock,
    FieldGuidePageTag.Weather,
    FieldGuidePageTag.Other
)

private fun getSectionHeader(context: Context, @StringRes title: Int): ListItem {
    return ListItem(
        -title.toLong(),
        buildSpannedString {
            inSpans(TextAppearanceSpan(context, com.google.android.material.R.style.TextAppearance_Material3_TitleSmall)) {
                append(context.getString(title))
            }
        }
    )
}

data class FieldGuidePageListResult(
    val tagFilter: FieldGuidePageTag?,
    val reload: () -> Unit,
    val clearFilters: () -> Boolean
)

fun ReactiveComponent.useFieldGuidePageList(
    listView: AndromedaListView,
    searchView: SearchView,
    handleAction: (FieldGuidePageListItemActionType, FieldGuidePage) -> Unit,
    showMenu: Boolean = true,
    showRecentSightings: Boolean = false
): FieldGuidePageListResult {
    val context = useAndroidContext()
    val viewLifecycleOwner = useLifecycleOwner()
    val formatter = useService<FieldGuideFormatService>()
    val service = useService<FieldGuideService>()

    val (tagFilter, setTagFilter) = useState<FieldGuidePageTag?>(null)
    val (filter, setFilter) = useState("")
    val (pages, reloadPages) = useLoadPages(filter, tagFilter)

    useSearch(searchView, setFilter)

    useEffect(
        pages,
        filter,
        tagFilter,
        listView,
        context,
        viewLifecycleOwner,
        formatter,
        service,
        handleAction,
        showMenu,
        showRecentSightings
    ) {
        val tagMapper = FieldGuidePageTagListItemMapper(context, setTagFilter)

        val pageMapper = FieldGuidePageListItemMapper(
            context,
            viewLifecycleOwner,
            formatter,
            action = handleAction,
            showMenu = showMenu
        )

        if (tagFilter == null && filter.isBlank()) {
            val items = headingTags.map { tag ->
                val numPages = pages.count { it.tags.contains(tag) }
                tag to numPages
            }
            val categoryItems = items.map(tagMapper::map)
            val recentItems = if (showRecentSightings) {
                service.getRecentlySightedPages(pages).map(pageMapper::map)
            } else {
                emptyList()
            }
            listView.setItems(
                if (recentItems.isEmpty()) {
                    categoryItems
                } else {
                    listOf(getSectionHeader(context, R.string.recent_sightings)) + recentItems +
                            getSectionHeader(context, R.string.categories) + categoryItems
                }
            )
        } else {
            listView.setItems(pages, pageMapper)
        }
    }

    val clearFilters = useCallback<Boolean>(tagFilter, filter) {
        setTagFilter(null)
        setFilter("")
        tagFilter != null || filter.isNotBlank()
    }

    return useMemo(reloadPages, clearFilters, tagFilter) {
        FieldGuidePageListResult(tagFilter, reloadPages, clearFilters)
    }
}
