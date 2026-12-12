package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.persistence

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert

@Dao
interface SleepSoundMixDao {
    @Query("SELECT * FROM sleep_sound_mixes ORDER BY _id")
    suspend fun getMixes(): List<SleepSoundMixEntity>

    @Query("SELECT * FROM sleep_sound_mix_sounds ORDER BY _id")
    suspend fun getSounds(): List<SleepSoundMixSoundEntity>

    @Upsert
    suspend fun upsert(mix: SleepSoundMixEntity): Long

    @Insert
    suspend fun insert(sounds: List<SleepSoundMixSoundEntity>)

    @Delete
    suspend fun deleteMix(mix: SleepSoundMixEntity)

    @Query("DELETE FROM sleep_sound_mix_sounds WHERE mix_id = :mixId")
    suspend fun deleteSounds(mixId: Long)

    /**
     * Replaces the mix and all of its sounds. The mix ID of each sound is ignored.
     *
     * @return the ID of the mix
     */
    @Transaction
    suspend fun save(mix: SleepSoundMixEntity, sounds: List<SleepSoundMixSoundEntity>): Long {
        val newId = upsert(mix)
        val id = if (mix.id == 0L) newId else mix.id
        deleteSounds(id)
        insert(sounds.map { it.copy(mixId = id) })
        return id
    }

    @Transaction
    suspend fun delete(mix: SleepSoundMixEntity) {
        deleteSounds(mix.id)
        deleteMix(mix)
    }
}
