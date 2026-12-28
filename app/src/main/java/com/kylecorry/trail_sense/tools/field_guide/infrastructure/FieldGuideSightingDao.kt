package com.kylecorry.trail_sense.tools.field_guide.infrastructure

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Query
import androidx.room.Upsert

@Dao
interface FieldGuideSightingDao {
    @Query("SELECT * FROM field_guide_sightings WHERE _id = :id LIMIT 1")
    suspend fun getSighting(id: Long): FieldGuideSightingEntity?

    @Query("SELECT * FROM field_guide_sightings WHERE field_guide_page_id = :fieldGuidePageId")
    suspend fun getSightingsForPage(fieldGuidePageId: Long): List<FieldGuideSightingEntity>

    @Query("""SELECT * FROM field_guide_sightings WHERE show_on_map = 1
        AND latitude BETWEEN :south AND :north AND
        ((:west <= :east AND longitude BETWEEN :west AND :east) OR
        (:west > :east AND (longitude >= :west OR longitude <= :east)))""")
    suspend fun getMapSightings(north: Double, east: Double, south: Double, west: Double): List<FieldGuideSightingEntity>

    @Query("SELECT * FROM field_guide_sightings")
    suspend fun getAllSightings(): List<FieldGuideSightingEntity>

    @Query("SELECT DISTINCT field_guide_page_id FROM field_guide_sightings WHERE field_guide_page_id < 0")
    suspend fun getBuiltInPageIds(): List<Long>

    @Query("UPDATE field_guide_sightings SET field_guide_page_id = :toPageId WHERE field_guide_page_id = :fromPageId")
    suspend fun moveSightings(fromPageId: Long, toPageId: Long)

    @Delete
    suspend fun delete(sighting: FieldGuideSightingEntity)

    @Query("DELETE FROM field_guide_sightings WHERE field_guide_page_id = :fieldGuidePageId")
    suspend fun deleteAllSightingsForPage(fieldGuidePageId: Long)

    @Upsert
    suspend fun upsert(sighting: FieldGuideSightingEntity): Long
}
