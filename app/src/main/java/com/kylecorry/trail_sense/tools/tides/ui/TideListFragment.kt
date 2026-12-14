package com.kylecorry.trail_sense.tools.tides.ui

import android.os.Bundle
import androidx.navigation.fragment.findNavController
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.kylecorry.andromeda.alerts.Alerts
import com.kylecorry.andromeda.core.ui.useCallback
import com.kylecorry.andromeda.core.ui.useService
import com.kylecorry.andromeda.fragments.inBackground
import com.kylecorry.andromeda.fragments.useBackgroundEffect
import com.kylecorry.andromeda.views.list.AndromedaListView
import com.kylecorry.luna.concurrency.ParallelCoroutineRunner
import com.kylecorry.luna.concurrency.onDefault
import com.kylecorry.luna.concurrency.onIO
import com.kylecorry.sol.science.oceanography.TideType
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.shared.extensions.TrailSenseReactiveFragment
import com.kylecorry.trail_sense.shared.extensions.useTrigger
import com.kylecorry.trail_sense.shared.sensors.SensorSubsystem
import com.kylecorry.trail_sense.tools.tides.infrastructure.TideService
import com.kylecorry.trail_sense.tools.tides.domain.TideSource
import com.kylecorry.trail_sense.tools.tides.infrastructure.persistence.TideSourceRepo
import com.kylecorry.trail_sense.tools.tides.ui.mappers.TideSourceAction
import com.kylecorry.trail_sense.tools.tides.ui.mappers.TideSourceListItemMapper
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.time.ZonedDateTime

class TideListFragment : TrailSenseReactiveFragment(R.layout.fragment_tide_list) {

    private val tideLock = Any()
    private val tideTypeRunner = ParallelCoroutineRunner(4)

    override fun update() {
        val tideList = useView<AndromedaListView>(R.id.tide_list)
        val addButton = useView<FloatingActionButton>(R.id.add_btn)
        val context = useAndroidContext()

        val formatter = useMemo(context) { TideFormatService(context) }
        val tideRepo = useMemo(context) { TideSourceRepo.getInstance(context) }
        val prefs = useService<UserPreferences>()
        val sensors = useService<SensorSubsystem>()
        val tideService = useMemo(context) { TideService(context) }

        val (tides, setTides) = useState(emptyList<Pair<TideSource, TideType?>>())
        val (refreshKey, triggerRefresh) = useTrigger()
        val refreshTideSources = useCallback<Unit>(triggerRefresh) {
            triggerRefresh()
        }
        val mapper = useMemo(context, formatter, prefs, tideRepo, refreshTideSources) {
            TideSourceListItemMapper(context) { tide, action ->
                onTideSourceAction(
                    tide,
                    action,
                    tideRepo,
                    formatter,
                    prefs,
                    refreshTideSources
                )
            }
        }

        useBackgroundEffect(
            tideRepo,
            sensors,
            tideService,
            refreshKey,
            setTides,
            lifecycleHookTrigger.onResume(),
            cancelWhenRerun = true
        ) {
            val location = sensors.lastKnownLocation
            var tides = tideRepo.getTideSources().sortedWith(compareBy({ it.isEditable }, { tide ->
                tide.location?.distanceTo(location) ?: Float.POSITIVE_INFINITY
            })).map { it to (null as TideType?) }
            setTides(tides)

            tideTypeRunner.run(tides.mapIndexed { index, tide ->
                {
                    val type = onDefault {
                        tideService.getPredictor(tide.first).getCurrentTide(ZonedDateTime.now())
                    }
                    currentCoroutineContext().ensureActive()
                    synchronized(tideLock) {
                        tides = tides.toMutableList().also {
                            it[index] = tide.first to type
                        }
                        setTides(tides)
                    }
                }
            })
        }

        useEffect(addButton) {
            addButton.setOnClickListener {
                createTide()
            }
        }

        useEffect(
            tideList,
            tides,
            mapper,
            lifecycleHookTrigger.onResume()
        ) {
            tideList.setItems(tides, mapper)
        }
    }

    private fun deleteTide(
        tide: TideSource,
        tideRepo: TideSourceRepo,
        formatter: TideFormatService,
        refreshTideSources: () -> Unit
    ) {
        Alerts.dialog(
            requireContext(),
            getString(R.string.delete_tide_prompt),
            formatter.formatSourceName(tide)
        ) { cancelled ->
            if (!cancelled) {
                inBackground {
                    onIO {
                        tideRepo.deleteTideSource(tide)
                    }

                    refreshTideSources()
                }
            }
        }
    }

    private fun onTideSourceAction(
        tide: TideSource,
        action: TideSourceAction,
        tideRepo: TideSourceRepo,
        formatter: TideFormatService,
        prefs: UserPreferences,
        refreshTideSources: () -> Unit
    ) {
        when (action) {
            TideSourceAction.Select -> selectTide(tide, prefs)
            TideSourceAction.Edit -> editTide(tide)
            TideSourceAction.Delete -> deleteTide(tide, tideRepo, formatter, refreshTideSources)
            TideSourceAction.ToggleVisibility -> toggleVisibility(tide, tideRepo, refreshTideSources)
        }
    }

    private fun toggleVisibility(tide: TideSource, tideRepo: TideSourceRepo, refreshTideSources: () -> Unit) {
        inBackground {
            onIO {
                tideRepo.addTideSource(tide.copy(isVisible = !tide.isVisible))
            }
            refreshTideSources()
        }
    }

    private fun editTide(tide: TideSource) {
        findNavController().navigate(
            R.id.action_tideList_to_createTide,
            Bundle().apply {
                putLong("edit_tide_id", tide.id)
            }
        )
    }

    private fun createTide() {
        findNavController().navigate(R.id.action_tideList_to_createTide)
    }

    private fun selectTide(tide: TideSource, prefs: UserPreferences) {
        prefs.tides.lastTide = tide.id
        findNavController().navigateUp()
    }
}
