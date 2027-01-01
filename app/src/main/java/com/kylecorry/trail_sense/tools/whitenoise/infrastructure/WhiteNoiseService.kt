package com.kylecorry.trail_sense.tools.whitenoise.infrastructure

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.kylecorry.andromeda.background.services.AndromedaService
import com.kylecorry.andromeda.background.services.ForegroundInfo
import com.kylecorry.andromeda.core.cache.DependencyRegistry
import com.kylecorry.luna.time.CoroutineTimer
import com.kylecorry.andromeda.notify.Notify
import com.kylecorry.andromeda.preferences.IPreferences
import com.kylecorry.andromeda.sound.ISoundPlayer
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.main.getAppService
import com.kylecorry.trail_sense.shared.extensions.tryStartForegroundOrNotify
import com.kylecorry.trail_sense.shared.logging.Logger
import com.kylecorry.trail_sense.shared.preferences.PreferencesSubsystem
import com.kylecorry.trail_sense.shared.withId
import com.kylecorry.trail_sense.tools.tools.infrastructure.Tools
import com.kylecorry.trail_sense.tools.whitenoise.WhiteNoiseToolRegistration
import com.kylecorry.trail_sense.tools.whitenoise.infrastructure.streams.MixedSampleStream
import java.time.Duration
import java.time.Instant

class WhiteNoiseService : AndromedaService() {

    private var soundPlayer: ISoundPlayer? = null
    private var lastFailure: Instant? = null
    private val cache by lazy { PreferencesSubsystem.getInstance(this).preferences }

    private val offTimer = CoroutineTimer {
        stopSelf()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        getAppService<Logger>().info(TAG, "Started (restarted by system: ${intent == null})")
        if (intent == null && hasSleepTimerExpired()) {
            stopSelf()
            return START_NOT_STICKY
        }
        return tryStartForegroundOrNotify {
            super.onStartCommand(intent, flags, startId)
            isRunning = true
            Tools.broadcast(WhiteNoiseToolRegistration.BROADCAST_PLAYBACK_STATE_CHANGED)
            val stopAt = cache.getInstant(CACHE_KEY_OFF_TIME)
            if (stopAt != null && Instant.now() < stopAt) {
                offTimer.stop()
                offTimer.once(Duration.between(Instant.now(), stopAt))
            }

            playSelectedSounds()
            START_STICKY
        }
    }

    private fun hasSleepTimerExpired(): Boolean {
        val stopAt = cache.getInstant(CACHE_KEY_OFF_TIME) ?: return false
        return stopAt <= Instant.now()
    }

    private fun playSelectedSounds() {
        soundPlayer?.fadeOff(true)
        soundPlayer = createSoundPlayer()
        soundPlayer?.fadeOn()
    }

    private fun onPlaybackFailed() {
        val now = Instant.now()
        val failedRecently = lastFailure?.let { Duration.between(it, now) < FAILURE_WINDOW } == true
        lastFailure = now
        getAppService<Logger>().warn(TAG, "Playback failed (failed recently: $failedRecently)")
        if (failedRecently) {
            stopSelf()
            return
        }
        try {
            playSelectedSounds()
        } catch (e: UnsupportedOperationException) {
            getAppService<Logger>().warn(TAG, "Unable to restart playback", e)
            stopSelf()
        }
    }

    private fun createSoundPlayer(): ISoundPlayer {
        val sounds = getSelectedSounds(cache)
        val stream = SleepSoundFactory().getSleepSounds(
            sounds,
            getVolumes(cache, sounds),
            getOverallVolume(cache)
        )
        mix = stream
        mixedSounds = sounds
        return SampleStreamSoundPlayer(stream, ::onPlaybackFailed) { isLowLatency }
    }

    override fun getForegroundInfo(): ForegroundInfo {
        val notification = Notify.persistent(
            this,
            NOTIFICATION_CHANNEL_ID,
            getString(R.string.tool_white_noise_title),
            getString(R.string.tap_to_turn_off),
            R.drawable.ic_tool_white_noise,
            intent = WhiteNoiseOffReceiver.pendingIntent(this),
            showForegroundImmediate = true
        )
        return ForegroundInfo(NOTIFICATION_ID, notification)
    }

    override fun onDestroy() {
        getAppService<Logger>().info(TAG, "Stopped")
        offTimer.stop()
        isRunning = false
        mix = null
        soundPlayer?.fadeOff(true)
        stopService(true)
        clearSleepTimer(this)
        Tools.broadcast(WhiteNoiseToolRegistration.BROADCAST_PLAYBACK_STATE_CHANGED)
        Tools.broadcast(WhiteNoiseToolRegistration.BROADCAST_PLAYBACK_FINISHED)
        super.onDestroy()
    }

    companion object {
        const val NOTIFICATION_ID = 9874333
        private const val TAG = "WhiteNoiseService"
        private val FAILURE_WINDOW = Duration.ofSeconds(10)
        const val NOTIFICATION_CHANNEL_ID = "white_noise"
        const val CACHE_KEY_OFF_TIME = "cache_white_noise_off_at"

        private const val CACHE_KEY_SLEEP_SOUND_IDS = "cache_sleep_sound_ids"

        fun getSelectedSounds(cache: IPreferences): List<SleepSound> {
            return cache.getString(CACHE_KEY_SLEEP_SOUND_IDS)
                .orEmpty()
                .split(",")
                .mapNotNull { id -> id.toLongOrNull()?.let { SleepSound.entries.withId(it) } }
                .ifEmpty { listOf(SleepSound.PinkNoise) }
        }

        fun setSelectedSounds(cache: IPreferences, sounds: List<SleepSound>) {
            cache.putString(CACHE_KEY_SLEEP_SOUND_IDS, sounds.joinToString(",") { it.id.toString() })
        }

        var isRunning = false
            private set

        @Volatile
        var isLowLatency = false

        private const val CACHE_KEY_VOLUME_PREFIX = "cache_sleep_sound_volume_"
        const val DEFAULT_VOLUME = 0.5f
        private const val CACHE_KEY_OVERALL_VOLUME = "cache_white_noise_volume"
        private const val DEFAULT_OVERALL_VOLUME = 1f

        private var mix: MixedSampleStream? = null
        private var mixedSounds: List<SleepSound> = emptyList()

        fun getVolume(cache: IPreferences, sound: SleepSound): Float {
            return cache.getFloat(CACHE_KEY_VOLUME_PREFIX + sound.id) ?: DEFAULT_VOLUME
        }

        fun setVolume(cache: IPreferences, sound: SleepSound, volume: Float) {
            cache.putFloat(CACHE_KEY_VOLUME_PREFIX + sound.id, volume)
            updateGains(cache)
        }

        fun getOverallVolume(cache: IPreferences): Float {
            return cache.getFloat(CACHE_KEY_OVERALL_VOLUME) ?: DEFAULT_OVERALL_VOLUME
        }

        fun setOverallVolume(cache: IPreferences, volume: Float) {
            cache.putFloat(CACHE_KEY_OVERALL_VOLUME, volume)
            updateGains(cache)
        }

        private fun updateGains(cache: IPreferences) {
            mix?.setGains(
                SleepSoundFactory().getGains(
                    mixedSounds,
                    getVolumes(cache, mixedSounds),
                    getOverallVolume(cache)
                )
            )
        }

        private fun getVolumes(cache: IPreferences, sounds: List<SleepSound>): List<Float> {
            // WHY: A sound playing alone has no slider of its own, so a volume set for a mix must not apply
            return if (sounds.size == 1) {
                listOf(DEFAULT_VOLUME)
            } else {
                sounds.map { getVolume(cache, it) }
            }
        }

        fun intent(context: Context): Intent {
            return Intent(context, WhiteNoiseService::class.java)
        }

        fun play(
            context: Context,
            sleepSound: SleepSound? = null,
            duration: Duration? = null
        ) {
            val cache = DependencyRegistry.get<PreferencesSubsystem>().preferences
            if (duration != null && !duration.isZero) {
                cache.putInstant(CACHE_KEY_OFF_TIME, Instant.now().plus(duration))
            } else {
                clearSleepTimer(context)
            }

            if (sleepSound != null) {
                setSelectedSounds(cache, listOf(sleepSound))
            }
            start(context)
        }

        fun start(context: Context) {
            try {
                ContextCompat.startForegroundService(context, intent(context))
            } catch (ignored: Exception) {
            }
        }

        fun stop(context: Context) {
            context.stopService(intent(context))
        }

        fun clearSleepTimer(context: Context) {
            PreferencesSubsystem.getInstance(context).preferences.remove(CACHE_KEY_OFF_TIME)
        }
    }

}
