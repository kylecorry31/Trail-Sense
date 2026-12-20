package com.kylecorry.trail_sense.shared.automations

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface AutomationDao {
    @Query("SELECT * FROM automations")
    fun getAll(): Flow<List<AutomationEntity>>

    @Upsert
    suspend fun upsert(automation: AutomationEntity)

    @Upsert
    suspend fun upsert(automations: List<AutomationEntity>)

    @Delete
    suspend fun delete(automations: List<AutomationEntity>)

    @Transaction
    suspend fun setSelection(options: List<AutomationEntity>, selected: AutomationEntity?) {
        delete(options.filter { it != selected })
        if (selected != null) upsert(selected)
    }
}
