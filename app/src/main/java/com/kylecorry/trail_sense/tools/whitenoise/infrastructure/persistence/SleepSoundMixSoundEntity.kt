package com.kylecorry.trail_sense.tools.whitenoise.infrastructure.persistence

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "sleep_sound_mix_sounds", indices = [Index(value = ["mix_id"])])
data class SleepSoundMixSoundEntity(
    @PrimaryKey(autoGenerate = true) @ColumnInfo(name = "_id") val id: Long,
    @ColumnInfo(name = "mix_id") val mixId: Long,
    @ColumnInfo(name = "sound_id") val soundId: Long,
    @ColumnInfo(name = "volume") val volume: Float
)
