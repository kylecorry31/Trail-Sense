package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.persistence

import android.annotation.SuppressLint
import android.content.Context
import com.kylecorry.andromeda.preferences.IPreferences
import com.kylecorry.luna.concurrency.onIO
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.main.persistence.AppDatabase
import com.kylecorry.trail_sense.shared.preferences.PreferencesSubsystem
import com.kylecorry.trail_sense.shared.withId
import com.kylecorry.trail_sense.tools.whitenoise.infrastructure.SleepSound
import com.kylecorry.trail_sense.tools.whitenoise.infrastructure.SleepSoundMix
import com.kylecorry.trail_sense.tools.whitenoise.infrastructure.WhiteNoiseService
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private const val KEY_STARTERS_ADDED = "sleep_sound_starter_mixes_added"
private const val KEY_SELECTED_ID = "cache_sleep_sound_mix_id"

class SleepSoundMixRepo internal constructor(
    private val dao: SleepSoundMixDao,
    private val prefs: IPreferences,
    private val getString: (Int) -> String
) {

    private val starterLock = Mutex()

    var selectedId: Long?
        get() = prefs.getString(KEY_SELECTED_ID)?.toLongOrNull()
        set(value) {
            if (value == null) {
                prefs.remove(KEY_SELECTED_ID)
            } else {
                prefs.putString(KEY_SELECTED_ID, value.toString())
            }
        }

    suspend fun getAll(): List<SleepSoundMix> = onIO {
        addStarterMixes()
        val sounds = dao.getSounds().groupBy { it.mixId }
        dao.getMixes().map { mix ->
            val volumes = sounds[mix.id].orEmpty().mapNotNull { stored ->
                SleepSound.entries.withId(stored.soundId)?.let { it to stored.volume }
            }
            SleepSoundMix(mix.id, mix.name, volumes.toMap())
        }
    }

    /**
     * @param mix a mix with an ID of 0 is added as a new one
     * @return the ID of the mix
     */
    suspend fun save(mix: SleepSoundMix): Long = onIO {
        addStarterMixes()
        write(mix)
    }

    suspend fun delete(mix: SleepSoundMix) = onIO {
        dao.delete(SleepSoundMixEntity(mix.id, mix.name))
        if (selectedId == mix.id) {
            selectedId = null
        }
    }

    /** Makes the mix's sounds and volumes the ones which play */
    fun load(mix: SleepSoundMix) {
        selectedId = mix.id
        WhiteNoiseService.setSelectedSounds(prefs, mix.volumes.keys.toList())
        mix.volumes.forEach { (sound, volume) ->
            WhiteNoiseService.setVolume(prefs, sound, volume)
        }
    }

    /** Starts over with pink noise and every sound volume back at its default */
    fun loadNew() {
        selectedId = null
        WhiteNoiseService.setSelectedSounds(prefs, listOf(SleepSound.PinkNoise))
        SleepSound.entries.forEach {
            WhiteNoiseService.setVolume(prefs, it, WhiteNoiseService.DEFAULT_VOLUME)
        }
    }

    private suspend fun addStarterMixes() = starterLock.withLock {
        if (prefs.getBoolean(KEY_STARTERS_ADDED) == true) {
            return@withLock
        }
        getStarterMixes().forEach { write(it) }
        prefs.putBoolean(KEY_STARTERS_ADDED, true)
    }

    private suspend fun write(mix: SleepSoundMix): Long {
        return dao.save(
            SleepSoundMixEntity(mix.id, mix.name),
            mix.volumes.map { SleepSoundMixSoundEntity(0, mix.id, it.key.id, it.value) }
        )
    }

    private fun getStarterMixes(): List<SleepSoundMix> {
        val chirpingInsects = listOf(SleepSound.Crickets, SleepSound.Katydids).atVolume(0.25f)
        val droningInsects = listOf(SleepSound.LowInsects, SleepSound.HighInsects)
        return listOf(
            R.string.sleep_mix_thunderstorm to
                    listOf(SleepSound.Rain, SleepSound.Thunder, SleepSound.Wind).atVolume(0.5f),
            R.string.sleep_mix_campsite to
                    mapOf(SleepSound.Campfire to 0.5f) + chirpingInsects + droningInsects.atVolume(0.25f),
            R.string.sleep_mix_summer_night to chirpingInsects + droningInsects.atVolume(0.5f)
        ).mapIndexed { index, (name, volumes) ->
            SleepSoundMix(index + 1L, getString(name), volumes)
        }
    }

    private fun List<SleepSound>.atVolume(volume: Float) = associateWith { volume }

    companion object {
        @SuppressLint("StaticFieldLeak")
        private var instance: SleepSoundMixRepo? = null

        @Synchronized
        fun getInstance(context: Context): SleepSoundMixRepo {
            return instance ?: context.applicationContext.let { appContext ->
                SleepSoundMixRepo(
                    AppDatabase.getInstance(appContext).sleepSoundMixDao(),
                    PreferencesSubsystem.getInstance(appContext).preferences,
                    appContext::getString
                )
            }.also { instance = it }
        }
    }
}
