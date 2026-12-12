package com.kylecorry.trail_sense.tools.tides.infrastructure.persistence

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update

@Dao
interface TideSourceDao {

    @Query("SELECT * FROM tide_tables")
    suspend fun getTideSources(): List<TideSourceEntity>

    @Query("SELECT * FROM tide_tables WHERE _id = :id")
    suspend fun getTideSource(id: Long): TideSourceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(source: TideSourceEntity): Long

    @Update
    suspend fun update(source: TideSourceEntity)

    @Delete
    suspend fun delete(source: TideSourceEntity)

    @Query("SELECT * FROM tide_table_rows WHERE table_id = :sourceId")
    suspend fun getTideSourceRows(sourceId: Long): List<TideSourceRowEntity>

    @Delete
    suspend fun delete(row: TideSourceRowEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(row: TideSourceRowEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun bulkInsert(rows: List<TideSourceRowEntity>)

    @Query("DELETE FROM tide_table_rows WHERE table_id = :sourceId")
    suspend fun deleteRowsForSource(sourceId: Long)
}
