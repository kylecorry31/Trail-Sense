package com.kylecorry.trail_sense.tools.offline_maps.infrastructure.trail_maps.persistence

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Query
import androidx.room.Upsert

@Dao
interface TrailMapDao {
    @Query("SELECT * FROM offline_map_files")
    suspend fun getAllSync(): List<TrailMapEntity>

    @Query("SELECT * FROM offline_map_files WHERE parent IS :parent")
    suspend fun getAllWithParent(parent: Long?): List<TrailMapEntity>

    @Query("SELECT * FROM offline_map_files WHERE _id = :id")
    suspend fun get(id: Long): TrailMapEntity?

    /**
     * @return every map nested at any depth in each group directly inside the parent
     */
    @Query(
        """
        WITH RECURSIVE descendants(root, id) AS (
            SELECT _id, _id FROM map_groups WHERE parent IS :parent
            UNION
            SELECT d.root, g._id FROM map_groups g JOIN descendants d ON g.parent = d.id
        )
        SELECT d.root AS groupId, m.north, m.east, m.south, m.west
        FROM descendants d JOIN offline_map_files m ON m.parent = d.id
        """
    )
    suspend fun getAllInChildGroups(parent: Long?): List<GroupedTrailMapBounds>

    @Query(
        """
        WITH RECURSIVE descendants(id) AS (
            SELECT _id FROM map_groups WHERE parent IS :parent
            UNION
            SELECT g._id FROM map_groups g JOIN descendants d ON g.parent = d.id
        )
        SELECT * FROM offline_map_files
        WHERE parent IS :parent OR parent IN (SELECT id FROM descendants)
        """
    )
    suspend fun getAllNested(parent: Long?): List<TrailMapEntity>

    @Upsert
    suspend fun upsert(file: TrailMapEntity): Long

    @Delete
    suspend fun delete(file: TrailMapEntity)

    @Query("DELETE FROM offline_map_files WHERE parent IS :parent")
    suspend fun deleteInGroup(parent: Long?)
}
