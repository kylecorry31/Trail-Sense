package com.kylecorry.trail_sense.tools.whitenoise.ui

import android.content.Context
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import com.google.android.material.button.MaterialButton
import androidx.core.view.isVisible
import com.google.android.material.slider.LabelFormatter
import com.google.android.material.slider.Slider
import com.google.android.material.materialswitch.MaterialSwitch
import com.kylecorry.andromeda.alerts.Alerts
import com.kylecorry.andromeda.core.ui.useService
import com.kylecorry.andromeda.fragments.inBackground
import com.kylecorry.andromeda.fragments.useBackgroundMemo
import com.kylecorry.andromeda.pickers.Pickers
import com.kylecorry.luna.time.CoroutineTimer
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.main.getAppService
import com.kylecorry.trail_sense.shared.extensions.TrailSenseReactiveFragment
import com.kylecorry.trail_sense.shared.extensions.useResumeEffect
import com.kylecorry.trail_sense.shared.extensions.useToolEventListener
import com.kylecorry.trail_sense.shared.extensions.useTrigger
import com.kylecorry.trail_sense.shared.permissions.requestNotifications
import com.kylecorry.trail_sense.shared.preferences.PreferencesSubsystem
import com.kylecorry.trail_sense.shared.views.DurationInputView
import com.kylecorry.trail_sense.shared.views.MaterialMultiSpinnerView
import com.kylecorry.trail_sense.shared.views.MaterialSpinnerView
import com.kylecorry.trail_sense.shared.views.TileButton
import com.kylecorry.trail_sense.tools.whitenoise.WhiteNoiseToolRegistration
import com.kylecorry.trail_sense.tools.whitenoise.infrastructure.SleepSound
import com.kylecorry.trail_sense.tools.whitenoise.infrastructure.SleepSoundMix
import com.kylecorry.trail_sense.tools.whitenoise.infrastructure.persistence.SleepSoundMixRepo
import com.kylecorry.trail_sense.tools.whitenoise.infrastructure.WhiteNoiseService
import java.time.Duration
import java.time.Instant

class FragmentToolWhiteNoise :
    TrailSenseReactiveFragment(R.layout.fragment_tool_white_noise) {

    private var isStoppedToApplySleepTimer = false

    override fun update() {
        val whiteNoiseButtonView = useView<TileButton>(R.id.white_noise_btn)
        val sleepTimerSwitchView = useView<MaterialSwitch>(R.id.sleep_timer_switch)
        val sleepTimerPickerView = useView<DurationInputView>(R.id.sleep_timer_picker)
        val mixSelectorView = useView<MaterialSpinnerView>(R.id.mix_spinner)
        val mixMenuView = useView<MaterialButton>(R.id.mix_menu_btn)
        val soundSelectorView = useView<MaterialMultiSpinnerView>(R.id.sound_spinner)
        val overallVolumeView = useView<Slider>(R.id.white_noise_volume)
        val volumeListView = useView<LinearLayout>(R.id.sound_volumes)

        val cache = useService<PreferencesSubsystem>().preferences
        val context = useAndroidContext()

        val soundTypes = useMemo {
            listOf(
                SleepSound.WhiteNoise to getString(R.string.sleep_sound_white_noise),
                SleepSound.PinkNoise to getString(R.string.sleep_sound_pink_noise),
                SleepSound.BrownNoise to getString(R.string.sleep_sound_brown_noise),
                SleepSound.Crickets to getString(R.string.sleep_sound_crickets),
                SleepSound.Katydids to getString(R.string.sleep_sound_katydids),
                SleepSound.LowInsects to getString(R.string.sleep_sound_low_insects),
                SleepSound.HighInsects to getString(R.string.sleep_sound_high_insects),
                SleepSound.OceanWaves to getString(R.string.sleep_sound_ocean_waves),
                SleepSound.Rain to getString(R.string.sleep_sound_rain),
                SleepSound.Stream to getString(R.string.sleep_sound_stream),
                SleepSound.Thunder to getString(R.string.sleep_sound_thunder),
                SleepSound.Wind to getString(R.string.sleep_sound_wind),
                SleepSound.Campfire to getString(R.string.sleep_sound_campfire),
                SleepSound.Fan to getString(R.string.sleep_sound_fan)
            )
        }

        val (isPlaying, setIsPlaying) = useState(WhiteNoiseService.isRunning)
        val (playbackJustFinished, setPlaybackJustFinished) = useState(false)
        val (isTimerRunning, setIsTimerRunning) = useState(false)
        val (selectedSounds, setSelectedSounds) = useState(WhiteNoiseService.getSelectedSounds(cache))
        val (mixesKey, refreshMixes) = useTrigger()
        val (selectionKey, refreshSelection) = useTrigger()
        val (volumeSlidersKey, refreshVolumeSliders) = useTrigger()
        val mixRepo = useService<SleepSoundMixRepo>()
        val mixes = useBackgroundMemo(mixRepo, mixesKey) { mixRepo.getAll() } ?: emptyList()

        useEffect(whiteNoiseButtonView, isPlaying) {
            whiteNoiseButtonView.setState(isPlaying)
        }

        useEffect(mixSelectorView, mixes, selectedSounds, selectionKey) {
            val selectedId = mixRepo.selectedId
            val current = mixes.indexOfFirst { mix ->
                mix.id == selectedId && mix.matches(selectedSounds) {
                    WhiteNoiseService.getVolume(cache, it)
                }
            }
            mixSelectorView.setHint(getString(R.string.sleep_mix))
            mixSelectorView.emptyText = getString(R.string.sleep_mix_custom)
            mixSelectorView.setItems(
                listOf(getString(R.string.sleep_mix_new)) + mixes.map { it.name }
            )
            // WHY: The new mix option is first, so the saved mixes are offset by one
            mixSelectorView.setSelection(if (current == -1) -1 else current + 1, notify = false)
            mixSelectorView.setOnItemSelectedListener { position ->
                loadMix(mixRepo, mixes, position ?: return@setOnItemSelectedListener)
                setSelectedSounds(WhiteNoiseService.getSelectedSounds(cache))
                refreshVolumeSliders()
                refreshSelection()
                restartIfPlaying()
            }
        }

        useEffect(mixMenuView, mixes, selectedSounds) {
            mixMenuView.setOnClickListener {
                val selected = mixes.firstOrNull { it.id == mixRepo.selectedId }
                showMixMenu(mixMenuView, mixRepo, selected, selectedSounds) {
                    refreshMixes()
                    refreshSelection()
                }
            }
        }

        useEffect(soundSelectorView, soundTypes, selectedSounds, cache) {
            soundSelectorView.setHint(getString(R.string.sounds))
            soundSelectorView.setItems(soundTypes.map { it.second })
            soundSelectorView.setSelection(
                soundTypes.indices.filter { soundTypes[it].first in selectedSounds },
                notify = false
            )

            soundSelectorView.setOnSelectionChangeListener { positions ->
                if (positions.isEmpty()) {
                    soundSelectorView.setSelection(
                        listOf(soundTypes.indexOfFirst { it.first == SleepSound.PinkNoise })
                    )
                } else {
                    val sounds = positions.map { soundTypes[it].first }
                    if (sounds.toSet() != selectedSounds.toSet()) {
                        WhiteNoiseService.setSelectedSounds(cache, sounds)
                        setSelectedSounds(sounds)
                        restartIfPlaying()
                    }
                }
            }
        }

        useEffect(overallVolumeView, cache) {
            overallVolumeView.value = WhiteNoiseService.getOverallVolume(cache)
            overallVolumeView.addOnChangeListener { _, value, fromUser ->
                if (fromUser) {
                    WhiteNoiseService.setOverallVolume(cache, value)
                }
            }
        }

        useEffect(volumeListView, soundTypes, selectedSounds, volumeSlidersKey, cache) {
            volumeListView.removeAllViews()
            if (selectedSounds.size < 2) {
                return@useEffect
            }
            soundTypes.filter { it.first in selectedSounds }.forEach { (sound, name) ->
                val label = TextView(context)
                label.text = name
                volumeListView.addView(label)

                val slider = Slider(context)
                slider.contentDescription = name
                slider.labelBehavior = LabelFormatter.LABEL_GONE
                slider.value = WhiteNoiseService.getVolume(cache, sound)
                slider.addOnChangeListener { _, value, fromUser ->
                    if (fromUser) {
                        WhiteNoiseService.setVolume(cache, sound, value)
                        refreshSelection()
                    }
                }
                volumeListView.addView(slider)
            }
        }

        useEffect(context, cache, sleepTimerSwitchView, sleepTimerPickerView) {
            val stopTime = cache.getInstant(WhiteNoiseService.CACHE_KEY_OFF_TIME)
            sleepTimerSwitchView.isChecked = stopTime != null && stopTime > Instant.now()
            sleepTimerPickerView.isVisible = sleepTimerSwitchView.isChecked

            sleepTimerSwitchView.setOnCheckedChangeListener { _, isChecked ->
                stopToApplySleepTimer(context)
                sleepTimerPickerView.isVisible = isChecked
            }

            sleepTimerPickerView.setOnDurationChangeListener {
                stopToApplySleepTimer(context)
            }
        }

        useEffect(context, whiteNoiseButtonView, sleepTimerSwitchView, sleepTimerPickerView) {
            whiteNoiseButtonView.setOnClickListener {
                if (WhiteNoiseService.isRunning) {
                    WhiteNoiseService.stop(requireContext())
                } else {
                    val duration = sleepTimerPickerView.duration
                    val useSleepTimer = sleepTimerSwitchView.isChecked
                    requestNotifications {
                        WhiteNoiseService.play(context, null, if (useSleepTimer) duration else null)
                    }
                }
            }
        }

        useEffectWithCleanup(sleepTimerPickerView, cache, isPlaying, resetOnResume) {
            val stopTime = cache.getInstant(WhiteNoiseService.CACHE_KEY_OFF_TIME)
            val now = Instant.now()
            if (stopTime != null && stopTime > now) {
                setIsTimerRunning(true)
                val updateCountdown = {
                    val currentTime = Instant.now()
                    if (stopTime > currentTime) {
                        sleepTimerPickerView.updateDuration(Duration.between(currentTime, stopTime))
                    } else {
                        setPlaybackJustFinished(true)
                    }
                }
                updateCountdown()

                val timer = CoroutineTimer { updateCountdown() }
                // WHY: Aligned to the second so the countdown updates in sync with the white noise timer
                val initialDelayMillis = Duration.between(now, stopTime).toMillis() % 1000
                timer.interval(1000, initialDelayMillis = initialDelayMillis)
                return@useEffectWithCleanup {
                    updateCountdown()
                    timer.stop()
                }
            } else if (isTimerRunning) {
                // WHY: The timer may have ended while the tool was closed, so the finished event was missed
                setIsTimerRunning(false)
                setPlaybackJustFinished(true)
            }
            return@useEffectWithCleanup {}
        }

        useToolEventListener(WhiteNoiseToolRegistration.BROADCAST_PLAYBACK_FINISHED) {
            if (isStoppedToApplySleepTimer) {
                isStoppedToApplySleepTimer = false
            } else {
                setPlaybackJustFinished(true)
            }
        }

        useToolEventListener(WhiteNoiseToolRegistration.BROADCAST_PLAYBACK_STATE_CHANGED) {
            setIsPlaying(isPlaybackRunning())
        }

        useResumeEffect {
            setIsPlaying(WhiteNoiseService.isRunning)
        }

        // WHY: The timer is cleared even when the user stops playback
        useEffect(sleepTimerSwitchView, sleepTimerPickerView, playbackJustFinished) {
            if (playbackJustFinished) {
                sleepTimerSwitchView.isChecked = false
                sleepTimerPickerView.isVisible = false
                sleepTimerPickerView.updateDuration(null)
                setIsTimerRunning(false)
                setPlaybackJustFinished(false)
            }
        }
    }

    private fun loadMix(repo: SleepSoundMixRepo, mixes: List<SleepSoundMix>, position: Int) {
        // WHY: The new mix option is first, so the saved mixes are offset by one
        if (position == 0) {
            repo.loadNew()
        } else {
            mixes.getOrNull(position - 1)?.let { repo.load(it) }
        }
    }

    private fun isPlaybackRunning(): Boolean {
        // WHY: A missed finished event must not make the next real one be ignored
        if (WhiteNoiseService.isRunning) {
            isStoppedToApplySleepTimer = false
        }
        return WhiteNoiseService.isRunning
    }

    private fun stopToApplySleepTimer(context: Context) {
        // WHY: The timer only applies when playback starts, and the stop must not clear the timer being set
        if (WhiteNoiseService.isRunning) {
            isStoppedToApplySleepTimer = true
        }
        WhiteNoiseService.stop(context)
    }

    private fun restartIfPlaying() {
        // WHY: Starting a running service swaps the sounds without clearing the sleep timer
        if (WhiteNoiseService.isRunning) {
            WhiteNoiseService.start(requireContext())
        }
    }

    private fun showMixMenu(
        anchor: View,
        repo: SleepSoundMixRepo,
        mix: SleepSoundMix?,
        sounds: List<SleepSound>,
        onChange: () -> Unit
    ) {
        val cache = getAppService<PreferencesSubsystem>().preferences
        val volumes = { sounds.associateWith { WhiteNoiseService.getVolume(cache, it) } }
        val actions = mutableListOf(
            getString(R.string.sleep_mix_save_as_new) to {
                askForMixName(getString(R.string.sleep_mix_save_as_new), null) { name ->
                    inBackground {
                        repo.selectedId = repo.save(SleepSoundMix(0, name, volumes()))
                        onChange()
                    }
                }
            }
        )
        if (mix != null) {
            actions.add(getString(R.string.sleep_mix_update, mix.name) to {
                inBackground {
                    repo.save(mix.copy(volumes = volumes()))
                    onChange()
                }
            })
            actions.add(getString(R.string.rename) to {
                askForMixName(getString(R.string.rename), mix.name) { name ->
                    inBackground {
                        repo.save(mix.copy(name = name))
                        onChange()
                    }
                }
            })
            actions.add(getString(R.string.delete) to { confirmDelete(repo, mix, onChange) })
        }

        Pickers.menu(anchor, actions.map { it.first }) {
            actions[it].second()
            true
        }
    }

    private fun askForMixName(title: String, name: String?, onName: (String) -> Unit) {
        Pickers.text(
            requireContext(),
            title,
            null,
            name,
            hint = getString(R.string.name)
        ) {
            val newName = it?.trim()
            if (!newName.isNullOrEmpty()) {
                onName(newName)
            }
        }
    }

    private fun confirmDelete(repo: SleepSoundMixRepo, mix: SleepSoundMix, onDelete: () -> Unit) {
        Alerts.dialog(
            requireContext(),
            getString(R.string.sleep_mix_delete),
            mix.name
        ) { cancelled ->
            if (!cancelled) {
                inBackground {
                    repo.delete(mix)
                    onDelete()
                }
            }
        }
    }

}
