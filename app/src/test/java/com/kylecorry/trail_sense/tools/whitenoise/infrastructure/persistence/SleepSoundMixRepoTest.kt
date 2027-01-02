package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.persistence

import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.settings.migrations.InMemoryPreferences
import com.kylecorry.trail_sense.tools.whitenoise.infrastructure.SleepSound
import com.kylecorry.trail_sense.tools.whitenoise.infrastructure.SleepSoundMix
import com.kylecorry.trail_sense.tools.whitenoise.infrastructure.WhiteNoiseService
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

internal class SleepSoundMixRepoTest {

    private val prefs = InMemoryPreferences()
    private val dao = FakeSleepSoundMixDao()
    private val repo = createRepo()
    private val volumes = mapOf(SleepSound.Rain to 0.7f, SleepSound.Fan to 0.2f)

    @Test
    fun `starts with the starter mixes`() = runBlocking<Unit> {
        val mixes = repo.getAll()

        assertEquals(
            listOf(
                R.string.sleep_mix_thunderstorm,
                R.string.sleep_mix_campsite,
                R.string.sleep_mix_summer_night
            ).map { it.toString() },
            mixes.map { it.name }
        )
        assertEquals(0.5f, mixes[1].volumes[SleepSound.Campfire])
        listOf(mixes[1], mixes[2]).forEach {
            assertEquals(0.25f, it.volumes[SleepSound.Crickets])
            assertEquals(0.25f, it.volumes[SleepSound.Katydids])
        }
    }

    @Test
    fun `remembers added mixes after the starters`() = runBlocking<Unit> {
        val id = repo.save(SleepSoundMix(0, "Mine", volumes))

        val mixes = createRepo().getAll()

        assertEquals(4, mixes.size)
        assertEquals(SleepSoundMix(id, "Mine", volumes), mixes.last())
    }

    @Test
    fun `saves changes to a mix`() = runBlocking<Unit> {
        val mix = repo.getAll()[2].copy(name = "Renamed", volumes = volumes)

        assertEquals(mix.id, repo.save(mix))

        assertEquals(mix, createRepo().getAll()[2])
    }

    @Test
    fun `deleted starters do not come back`() = runBlocking<Unit> {
        repo.getAll().forEach { repo.delete(it) }

        assertEquals(emptyList<SleepSoundMix>(), createRepo().getAll())
    }

    @Test
    fun `forgets the selected mix when it is deleted`() = runBlocking<Unit> {
        val mix = repo.getAll().first()
        repo.selectedId = mix.id
        assertEquals(mix.id, createRepo().selectedId)

        repo.delete(mix)

        assertNull(repo.selectedId)
    }

    @Test
    fun `loads the sounds and volumes of a mix`() {
        repo.load(SleepSoundMix(7, "Mine", volumes))

        assertEquals(7L, repo.selectedId)
        assertEquals(volumes.keys.toList(), WhiteNoiseService.getSelectedSounds(prefs))
        assertEquals(
            volumes.values.toList(),
            volumes.keys.map { WhiteNoiseService.getVolume(prefs, it) }
        )
    }

    @Test
    fun `starts a new mix with pink noise and default volumes`() {
        repo.load(SleepSoundMix(7, "Mine", volumes))

        repo.loadNew()

        assertNull(repo.selectedId)
        assertEquals(listOf(SleepSound.PinkNoise), WhiteNoiseService.getSelectedSounds(prefs))
        SleepSound.entries.forEach {
            assertEquals(0.5f, WhiteNoiseService.getVolume(prefs, it))
        }
    }

    private fun createRepo() = SleepSoundMixRepo(dao, prefs) { it.toString() }

    private class FakeSleepSoundMixDao : SleepSoundMixDao {
        private val mixes = sortedMapOf<Long, SleepSoundMixEntity>()
        private val sounds = mutableListOf<SleepSoundMixSoundEntity>()

        override suspend fun getMixes() = mixes.values.toList()

        override suspend fun getSounds() = sounds.toList()

        override suspend fun upsert(mix: SleepSoundMixEntity): Long {
            val isUpdate = mix.id in mixes
            val id = if (mix.id == 0L) (mixes.keys.maxOrNull() ?: 0L) + 1 else mix.id
            mixes[id] = mix.copy(id = id)
            return if (isUpdate) -1 else id
        }

        override suspend fun insert(sounds: List<SleepSoundMixSoundEntity>) {
            this.sounds.addAll(sounds)
        }

        override suspend fun deleteMix(mix: SleepSoundMixEntity) {
            mixes.remove(mix.id)
        }

        override suspend fun deleteSounds(mixId: Long) {
            sounds.removeAll { it.mixId == mixId }
        }
    }
}
