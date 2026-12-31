package com.kylecorry.trail_sense.tools.whitenoise.ui

import android.content.Context
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import com.google.android.material.button.MaterialButton
import androidx.core.view.isVisible
import com.google.android.material.materialswitch.MaterialSwitch
import com.kylecorry.andromeda.alerts.Alerts
import com.kylecorry.andromeda.core.ui.useService
import com.kylecorry.andromeda.fragments.inBackground
import com.kylecorry.andromeda.fragments.useBackgroundMemo
import com.kylecorry.andromeda.pickers.Pickers
import com.kylecorry.luna.time.CoroutineTimer
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.main.getAppService
import com.kylecorry.trail_sense.shared.CustomUiUtils
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.shared.extensions.TrailSenseReactiveFragment
import com.kylecorry.trail_sense.shared.extensions.usePauseEffect
import com.kylecorry.trail_sense.shared.extensions.useResumeEffect
import com.kylecorry.trail_sense.shared.extensions.useToolEventListener
import com.kylecorry.trail_sense.shared.extensions.useTrigger
import com.kylecorry.trail_sense.shared.permissions.requestNotifications
import com.kylecorry.trail_sense.shared.preferences.PreferencesSubsystem
import com.kylecorry.trail_sense.shared.views.LabeledSliderView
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
        val mixNameView = useView<TextView>(R.id.mix_name)
        val statusView = useView<TextView>(R.id.white_noise_status)
        val mixMenuView = useView<MaterialButton>(R.id.mix_menu_btn)
        val chooseSoundsView = useView<MaterialButton>(R.id.choose_sounds_btn)
        val singleSoundView = useView<TextView>(R.id.single_sound)
        val volumeListView = useView<LinearLayout>(R.id.sound_volumes)
        val overallVolumeView = useView<LabeledSliderView>(R.id.overall_volume)
        val sleepTimerDurationView = useView<TextView>(R.id.sleep_timer_duration)
        val sleepTimerEditView = useView<MaterialButton>(R.id.sleep_timer_edit_btn)
        val sleepTimerSwitchView = useView<MaterialSwitch>(R.id.sleep_timer_switch)
        val playButtonView = useView<MaterialButton>(R.id.play_btn)
        val stopButtonView = useView<MaterialButton>(R.id.stop_btn)

        val cache = useService<PreferencesSubsystem>().preferences
        val formatter = useService<FormatService>()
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
        val (isTimerEnabled, setIsTimerEnabled) = useState(false)
        val (timerDuration, setTimerDuration) = useState<Duration?>(null)
        val (stopTime, setStopTime) = useState<Instant?>(null)
        val (timeRemaining, setTimeRemaining) = useState<Duration?>(null)
        val (timerSwitchKey, refreshTimerSwitch) = useTrigger()
        val (selectedSounds, setSelectedSounds) = useState(WhiteNoiseService.getSelectedSounds(cache))
        val (mixesKey, refreshMixes) = useTrigger()
        val (selectionKey, refreshSelection) = useTrigger()
        val (volumeSlidersKey, refreshVolumeSliders) = useTrigger()
        val mixRepo = useService<SleepSoundMixRepo>()
        val mixes = useBackgroundMemo(mixRepo, mixesKey) { mixRepo.getAll() } ?: emptyList()

        useEffect(playButtonView, stopButtonView, isPlaying) {
            playButtonView.isVisible = !isPlaying
            stopButtonView.isVisible = isPlaying
        }

        useEffect(statusView, formatter, isPlaying, stopTime) {
            statusView.text = getStatus(formatter, isPlaying, stopTime)
        }

        useEffect(mixNameView, mixes, selectedSounds, selectionKey) {
            val current = getCurrentMix(mixRepo, mixes, selectedSounds)
            mixNameView.text = current?.name ?: getString(R.string.sleep_mix_custom)
            mixNameView.setOnClickListener {
                pickMix(mixRepo, mixes, current) {
                    setSelectedSounds(WhiteNoiseService.getSelectedSounds(cache))
                    refreshVolumeSliders()
                    refreshSelection()
                    restartIfPlaying()
                }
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

        useEffect(chooseSoundsView, soundTypes, selectedSounds, cache) {
            chooseSoundsView.setOnClickListener {
                pickSounds(soundTypes, selectedSounds) { sounds ->
                    WhiteNoiseService.setSelectedSounds(cache, sounds)
                    setSelectedSounds(sounds)
                    restartIfPlaying()
                }
            }
        }

        useEffect(
            singleSoundView,
            volumeListView,
            soundTypes,
            selectedSounds,
            volumeSlidersKey,
            cache
        ) {
            val sounds = soundTypes.filter { it.first in selectedSounds }
            // WHY: A sound playing alone ignores its own volume, so only the overall volume applies
            singleSoundView.isVisible = sounds.size == 1
            singleSoundView.text = sounds.first().second
            volumeListView.isVisible = sounds.size > 1
            showSoundVolumes(volumeListView, sounds) { refreshSelection() }
        }

        useEffect(overallVolumeView, cache) {
            showVolume(
                overallVolumeView,
                getString(R.string.sleep_sounds_all),
                WhiteNoiseService.getOverallVolume(cache)
            ) {
                WhiteNoiseService.setOverallVolume(cache, it)
            }
        }

        val setSleepTimer = { isEnabled: Boolean, duration: Duration? ->
            stopToApplySleepTimer(context)
            setStopTime(null)
            setIsTimerEnabled(isEnabled)
            setTimerDuration(duration)
        }

        val currentTimer = timeRemaining ?: timerDuration

        val pickSleepTimer = {
            CustomUiUtils.pickDuration(
                context,
                currentTimer,
                getString(R.string.sleep_timer),
                showSeconds = true
            ) { duration ->
                if (duration == null || duration.isZero) {
                    refreshTimerSwitch()
                } else {
                    setSleepTimer(true, duration)
                }
            }
        }

        useEffect(
            sleepTimerDurationView,
            sleepTimerEditView,
            formatter,
            isTimerEnabled,
            currentTimer
        ) {
            sleepTimerDurationView.text = currentTimer?.takeIf { isTimerEnabled }
                ?.let { formatter.formatDuration(it, includeSeconds = true) }
                ?: getString(R.string.off)
            sleepTimerEditView.isVisible = isTimerEnabled
            sleepTimerEditView.setOnClickListener { pickSleepTimer() }
        }

        useEffect(sleepTimerSwitchView, isTimerEnabled, timerDuration, timerSwitchKey) {
            // WHY: Set before the state so that syncing the switch isn't handled as a user change
            sleepTimerSwitchView.setOnCheckedChangeListener { _, isChecked ->
                when {
                    isChecked == isTimerEnabled -> Unit
                    isChecked && timerDuration == null -> pickSleepTimer()
                    else -> setSleepTimer(isChecked, timerDuration)
                }
            }
            sleepTimerSwitchView.isChecked = isTimerEnabled
        }

        useEffect(context, playButtonView, isTimerEnabled, currentTimer) {
            playButtonView.setOnClickListener {
                requestNotifications {
                    WhiteNoiseService.play(context, null, if (isTimerEnabled) currentTimer else null)
                }
            }
        }

        useEffect(context, stopButtonView) {
            stopButtonView.setOnClickListener { WhiteNoiseService.stop(context) }
        }

        useEffect(cache, isPlaying, resetOnResume) {
            val newStopTime = cache.getInstant(WhiteNoiseService.CACHE_KEY_OFF_TIME)
                ?.takeIf { it > Instant.now() }
            if (newStopTime != null) {
                setIsTimerEnabled(true)
            } else if (stopTime != null) {
                // WHY: The timer may have ended while the tool was closed, so the finished event was missed
                setPlaybackJustFinished(true)
            }
            setStopTime(newStopTime)
        }

        useEffectWithCleanup(stopTime, resetOnResume) {
            if (stopTime == null) {
                setTimeRemaining(null)
                return@useEffectWithCleanup {}
            }
            val updateCountdown = {
                val now = Instant.now()
                if (stopTime > now) {
                    setTimeRemaining(Duration.between(now, stopTime))
                } else {
                    setPlaybackJustFinished(true)
                }
            }
            updateCountdown()

            val timer = CoroutineTimer { updateCountdown() }
            // WHY: Aligned to the second so the countdown updates in sync with the white noise timer
            val initialDelayMillis = Duration.between(Instant.now(), stopTime).toMillis() % 1000
            timer.interval(1000, initialDelayMillis = initialDelayMillis.coerceAtLeast(0))
            return@useEffectWithCleanup { timer.stop() }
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
            WhiteNoiseService.isLowLatency = true
        }

        usePauseEffect {
            WhiteNoiseService.isLowLatency = false
        }

        // WHY: The timer is cleared even when the user stops playback
        useEffect(playbackJustFinished) {
            if (playbackJustFinished) {
                setIsTimerEnabled(false)
                setTimerDuration(null)
                setStopTime(null)
                setPlaybackJustFinished(false)
            }
        }
    }

    private fun getStatus(
        formatter: FormatService,
        isPlaying: Boolean,
        stopTime: Instant?
    ): String {
        return when {
            !isPlaying -> getString(R.string.off)
            stopTime == null -> getString(R.string.sleep_sounds_playing)
            else -> getString(
                R.string.sleep_sounds_playing_until,
                formatter.formatTime(stopTime, includeSeconds = false)
            )
        }
    }

    private fun pickSounds(
        soundTypes: List<Pair<SleepSound, String>>,
        selected: List<SleepSound>,
        onChange: (List<SleepSound>) -> Unit
    ) {
        Pickers.items(
            requireContext(),
            getString(R.string.sounds),
            soundTypes.map { it.second },
            soundTypes.indices.filter { soundTypes[it].first in selected }
        ) { positions ->
            positions ?: return@items
            val sounds = positions.map { soundTypes[it].first }
                .ifEmpty { listOf(SleepSound.PinkNoise) }
            if (sounds.toSet() != selected.toSet()) {
                onChange(sounds)
            }
        }
    }

    private fun showSoundVolumes(
        listView: LinearLayout,
        sounds: List<Pair<SleepSound, String>>,
        onChange: () -> Unit
    ) {
        val cache = getAppService<PreferencesSubsystem>().preferences
        listView.removeAllViews()
        sounds.forEach { (sound, name) ->
            val slider = LabeledSliderView(requireContext())
            showVolume(slider, name, WhiteNoiseService.getVolume(cache, sound)) {
                WhiteNoiseService.setVolume(cache, sound, it)
                onChange()
            }
            listView.addView(slider)
        }
    }

    private fun showVolume(
        slider: LabeledSliderView,
        name: String,
        volume: Float,
        onChange: (Float) -> Unit
    ) {
        val formatter = getAppService<FormatService>()
        slider.label = name
        slider.value = volume
        slider.valueFormatter = { formatter.formatPercentage(it * 100) }
        slider.setOnUserChangeListener(onChange)
    }

    private fun getCurrentMix(
        repo: SleepSoundMixRepo,
        mixes: List<SleepSoundMix>,
        sounds: List<SleepSound>
    ): SleepSoundMix? {
        val cache = getAppService<PreferencesSubsystem>().preferences
        return mixes.firstOrNull { it.id == repo.selectedId }
            ?.takeIf { mix -> mix.matches(sounds) { WhiteNoiseService.getVolume(cache, it) } }
    }

    private fun pickMix(
        repo: SleepSoundMixRepo,
        mixes: List<SleepSoundMix>,
        current: SleepSoundMix?,
        onLoad: () -> Unit
    ) {
        val options = listOf(null) + mixes
        Pickers.item(
            requireContext(),
            getString(R.string.sleep_mix),
            options.map { it?.name ?: getString(R.string.sleep_mix_new) },
            if (current == null) -1 else options.indexOf(current)
        ) { position ->
            position ?: return@item
            val mix = options[position]
            if (mix == null) repo.loadNew() else repo.load(mix)
            onLoad()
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
