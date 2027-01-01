package com.kylecorry.trail_sense.tools.field_guide.ui

import android.os.Bundle
import android.widget.TextView
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.kylecorry.andromeda.alerts.Alerts
import com.kylecorry.andromeda.alerts.toast
import com.kylecorry.andromeda.core.system.GeoUri
import com.kylecorry.andromeda.core.system.Resources
import com.kylecorry.andromeda.core.ui.useCallback
import com.kylecorry.andromeda.core.ui.useService
import com.kylecorry.andromeda.fragments.inBackground
import com.kylecorry.andromeda.fragments.useArgument
import com.kylecorry.andromeda.fragments.useBackgroundMemo
import com.kylecorry.andromeda.views.list.AndromedaListView
import com.kylecorry.andromeda.views.list.ListItem
import com.kylecorry.andromeda.views.list.ListItemTag
import com.kylecorry.andromeda.views.list.ListMenuItem
import com.kylecorry.sol.time.Time.toZonedDateTime
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.shared.extensions.TrailSenseReactiveFragment
import com.kylecorry.trail_sense.shared.extensions.launchAction
import com.kylecorry.trail_sense.shared.extensions.useNavController
import com.kylecorry.trail_sense.shared.extensions.useToolEventListener
import com.kylecorry.trail_sense.shared.extensions.useTrigger
import com.kylecorry.trail_sense.shared.navigateWithAnimation
import com.kylecorry.trail_sense.shared.openTool
import com.kylecorry.trail_sense.shared.views.Toolbar
import com.kylecorry.trail_sense.tools.beacons.domain.BeaconOwner
import com.kylecorry.trail_sense.tools.field_guide.FieldGuideToolRegistration
import com.kylecorry.trail_sense.tools.field_guide.domain.Sighting
import com.kylecorry.trail_sense.tools.field_guide.infrastructure.FieldGuideRepo
import com.kylecorry.trail_sense.tools.field_guide.infrastructure.FieldGuideUtils
import com.kylecorry.trail_sense.tools.navigation.infrastructure.Navigator
import com.kylecorry.trail_sense.tools.tools.infrastructure.Tools

class SightingListFragment : TrailSenseReactiveFragment(R.layout.fragment_sightings_list) {
    override fun update() {
        val listView = useView<AndromedaListView>(R.id.list)
        val emptyTextView = useView<TextView>(R.id.sightings_empty_text)
        val createButtonView = useView<FloatingActionButton>(R.id.create_btn)
        val titleView = useView<Toolbar>(R.id.title)

        val formatter = useService<FormatService>()
        val fieldGuideFormatter = useService<FieldGuideFormatService>()
        val repo = useService<FieldGuideRepo>()
        val navController = useNavController()
        val navigator = useService<Navigator>()
        val context = useAndroidContext()

        val pageId = useArgument<Long>("page_id") ?: 0

        val (refreshKey, triggerRefresh) = useTrigger()
        useToolEventListener(FieldGuideToolRegistration.BROADCAST_SIGHTING_RECORDED) {
            triggerRefresh()
        }

        val page = useBackgroundMemo(repo, pageId, refreshKey, resetOnResume) {
            repo.getPage(pageId)
        }

        val sightings = useMemo(page) {
            page?.sightings?.sortedByDescending { it.time } ?: emptyList()
        }

        val deleteSighting = useCallback(context, repo) { sighting: Sighting ->
            Alerts.dialog(
                context,
                getString(R.string.delete),
                sighting.time?.let { time ->
                    formatter.formatRelativeDateTime(
                        time.toZonedDateTime(),
                        includeSeconds = false
                    )
                }
                    ?: getString(R.string.sighting)) { cancelled ->
                if (!cancelled) {
                    inBackground {
                        repo.deleteSighting(sighting)
                        triggerRefresh()
                    }
                }
            }
        }

        val editSighting = useCallback(navController) { sighting: Sighting ->
            navController.navigateWithAnimation(
                R.id.createFieldGuideSightingFragment, Bundle().apply {
                    putLong("page_id", pageId)
                    putLong("sighting_id", sighting.id)
                }
            )
        }

        val moveSighting = useCallback(repo, fieldGuideFormatter) { sighting: Sighting ->
            FieldGuideUtils.showPageList(this, getString(R.string.move_to)) { newPage ->
                if (newPage.id != sighting.fieldGuidePageId) {
                    launchAction {
                        repo.addSighting(sighting.copy(fieldGuidePageId = newPage.id))
                        triggerRefresh()
                        toast(getString(R.string.moved_to, fieldGuideFormatter.formatName(newPage)))
                    }
                }
            }
        }

        val navigateToSighting =
            useCallback(navigator, navController, page, fieldGuideFormatter) { sighting: Sighting ->
                inBackground {
                    navigator.navigateTo(
                        sighting.location ?: Coordinate.zero,
                        page?.let(fieldGuideFormatter::formatName)?.toString() ?: "",
                        BeaconOwner.FieldGuide,
                        elevation = sighting.altitude
                    )
                    navController.openTool(Tools.NAVIGATION)
                }
            }

        val createBeacon = useCallback(navController, page, fieldGuideFormatter) { sighting: Sighting ->
            val bundle = Bundle().apply {
                putParcelable(
                    "initial_location", GeoUri(
                        sighting.location ?: Coordinate.zero,
                        sighting.altitude,
                        mapOf("label" to (page?.let(fieldGuideFormatter::formatName)?.toString() ?: ""))
                    )
                )
            }
            navController.navigateWithAnimation(R.id.placeBeaconFragment, bundle)
        }

        val sightingListItems = useMemo(
            formatter,
            sightings,
            deleteSighting,
            editSighting,
            moveSighting,
            navigateToSighting,
            createBeacon
        ) {
            sightings.map {
                ListItem(
                    it.id,
                    it.time?.let { time ->
                        formatter.formatRelativeDateTime(
                            time.toZonedDateTime(),
                            includeSeconds = false
                        )
                    }
                        ?: getString(R.string.sighting),
                    it.notes,
                    tags = listOfNotNull(
                        if (it.harvested == true) ListItemTag(
                            getString(R.string.harvested),
                            null,
                            Resources.androidTextColorSecondary(context)
                        ) else null
                    ),
                    menu = listOfNotNull(
                        if (it.location != null) ListMenuItem(getString(R.string.navigate)) {
                            navigateToSighting(it)
                        } else null,
                        if (it.location != null) ListMenuItem(getString(R.string.create_beacon)) {
                            createBeacon(it)
                        } else null,
                        ListMenuItem(getString(R.string.edit)) {
                            editSighting(it)
                        },
                        ListMenuItem(getString(R.string.move_to)) {
                            moveSighting(it)
                        },
                        ListMenuItem(getString(R.string.delete)) {
                            deleteSighting(it)
                        }
                    )
                ) {
                    editSighting(it)
                }
            }
        }

        useEffect(listView, emptyTextView) {
            listView.emptyView = emptyTextView
        }

        useEffect(listView, sightingListItems) {
            listView.setItems(sightingListItems)
        }

        useEffect(createButtonView, pageId, navController) {
            createButtonView.setOnClickListener {
                navController.navigateWithAnimation(
                    R.id.createFieldGuideSightingFragment,
                    Bundle().apply {
                        putLong("page_id", pageId)
                    }
                )
            }
        }

        useEffect(titleView, page) {
            titleView.subtitle.text = page?.let(fieldGuideFormatter::formatName)
        }

    }
}
