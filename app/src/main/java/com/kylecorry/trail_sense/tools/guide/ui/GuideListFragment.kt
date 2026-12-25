package com.kylecorry.trail_sense.tools.guide.ui

import androidx.fragment.app.FragmentContainerView
import androidx.fragment.app.commit
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.extensions.TrailSenseReactiveFragment
import com.kylecorry.trail_sense.shared.views.SearchView
import com.kylecorry.trail_sense.tools.guide.domain.UserGuideCategory
import com.kylecorry.trail_sense.tools.guide.infrastructure.Guides
import com.kylecorry.trail_sense.tools.guide.infrastructure.UserGuideSearch

class GuideListFragment : TrailSenseReactiveFragment(R.layout.fragment_guide_list) {

    override fun update() {
        val searchView = useView<SearchView>(R.id.searchbox)
        val listContainerView = useView<FragmentContainerView>(R.id.guide_fragment)

        val context = useAndroidContext()
        val guides = useMemo(context) { Guides.guides(context) }
        val (query, setQuery) = useState("")
        val (listFragment, setListFragment) = useState<GuideListPreferenceFragment?>(null)

        val guideSearch = useMemo(context, guides) {
            UserGuideSearch(context, guides.flatMap { it.guides })
        }

        val filteredGuides = useMemo(context, guides, guideSearch, query) {
            if (query.isBlank()) {
                guides
            } else {
                listOf(
                    UserGuideCategory(
                        context.getString(R.string.tool_user_guide_title),
                        guideSearch.search(query)
                    )
                )
            }
        }

        useEffect(searchView) {
            searchView.setOnSearchListener {
                setQuery(it)
            }
        }

        // WHY: A new fragment is needed for each view since the old one is destroyed with its container
        useEffect(listContainerView) {
            val fragment = GuideListPreferenceFragment()
            childFragmentManager.commit {
                replace(listContainerView.id, fragment)
            }
            setListFragment(fragment)
        }

        useEffect(listFragment, filteredGuides) {
            listFragment?.updateList(filteredGuides)
        }
    }
}
