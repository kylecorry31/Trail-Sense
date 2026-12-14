package com.kylecorry.trail_sense.tools.tides.ui

import android.os.Bundle
import android.widget.TextView
import androidx.navigation.fragment.findNavController
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.kylecorry.andromeda.alerts.Alerts
import com.kylecorry.andromeda.core.ui.useCallback
import com.kylecorry.andromeda.core.ui.useService
import com.kylecorry.andromeda.fragments.inBackground
import com.kylecorry.andromeda.fragments.useBackgroundEffect
import com.kylecorry.andromeda.views.list.AndromedaListView
import com.kylecorry.luna.concurrency.ParallelCoroutineRunner
import com.kylecorry.luna.concurrency.onIO
import com.kylecorry.sol.science.oceanography.TideType
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.shared.extensions.TrailSenseReactiveFragment
import com.kylecorry.trail_sense.shared.extensions.useTrigger
import com.kylecorry.trail_sense.shared.sensors.SensorSubsystem
import com.kylecorry.trail_sense.tools.tides.infrastructure.TideService
import com.kylecorry.trail_sense.tools.tides.domain.TideSource
import com.kylecorry.trail_sense.tools.tides.infrastructure.commands.CurrentTideTypeCommand
import com.kylecorry.trail_sense.tools.tides.infrastructure.commands.ToggleTideSourceVisibilityCommand
import com.kylecorry.trail_sense.tools.tides.infrastructure.persistence.TideSourceRepo
import com.kylecorry.trail_sense.tools.tides.ui.mappers.TideSourceAction
import com.kylecorry.trail_sense.tools.tides.ui.mappers.TideSourceListItemMapper
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

class TideListFragment : TrailSenseReactiveFragment(R.layout.fragment_tide_list) {

    private val tideLock = Any()
    private val tideTypeRunner = ParallelCoroutineRunner(4)

    override fun update() {
        val tideList = useView<AndromedaListView>(R.id.tide_list)
        val emptyText = useView<TextView>(R.id.tides_empty_text)
        val addButton = useView<FloatingActionButton>(R.id.add_btn)
        val context = useAndroidContext()

        val formatService = useService<FormatService>()
        val tideRepo = useMemo(context) { TideSourceRepo.getInstance(context) }
        val prefs = useService<UserPreferences>()
        val sensors = useService<SensorSubsystem>()
        val tideTypeCommand = useMemo(context) { CurrentTideTypeCommand(TideService(context)) }

        val (tides, setTides) = useState(emptyList<Pair<TideSource, TideType?>>())
        val (refreshKey, triggerRefresh) = useTrigger()
        val refreshTideSources = useCallback<Unit>(triggerRefresh) {
            triggerRefresh()
        }
        val mapper = useMemo(context, formatService, prefs, tideRepo, refreshTideSources) {
            TideSourceListItemMapper(context) { tide, action ->
                onTideSourceAction(
                    tide,
                    action,
                    tideRepo,
                    formatService,
                    prefs,
                    refreshTideSources
                )
            }
        }

        useBackgroundEffect(
            tideRepo,
            sensors,
            tideTypeCommand,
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
                    val type = tideTypeCommand.execute(tide.first)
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

        useEffect(tideList, emptyText) {
            tideList.emptyView = emptyText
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
        formatService: FormatService,
        refreshTideSources: () -> Unit
    ) {
        Alerts.dialog(
            requireContext(),
            getString(R.string.delete_tide_prompt),
            getTideTitle(tide, formatService)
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
        formatService: FormatService,
        prefs: UserPreferences,
        refreshTideSources: () -> Unit
    ) {
        when (action) {
            TideSourceAction.Select -> selectTide(tide, prefs)
            TideSourceAction.Edit -> editTide(tide)
            TideSourceAction.Delete -> deleteTide(tide, tideRepo, formatService, refreshTideSources)
            TideSourceAction.ToggleVisibility -> toggleVisibility(tide, refreshTideSources)
        }
    }

    private fun toggleVisibility(tide: TideSource, refreshTideSources: () -> Unit) {
        inBackground {
            ToggleTideSourceVisibilityCommand(requireContext()).execute(tide)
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

    private fun getTideTitle(tide: TideSource, formatService: FormatService): String {
        val location = tide.location
        return tide.name
            ?: if (location != null) formatService.formatLocation(location) else getString(
                android.R.string.untitled
            )
    }
}
