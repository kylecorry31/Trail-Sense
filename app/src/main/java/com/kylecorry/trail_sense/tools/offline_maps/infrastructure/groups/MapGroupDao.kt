package com.kylecorry.trail_sense.tools.offline_maps.infrastructure.groups

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.kylecorry.trail_sense.tools.offline_maps.infrastructure.groups.MapGroupEntity

@Dao
interface MapGroupDao {
    @Query("SELECT * FROM map_groups WHERE parent IS :parent")
    suspend fun getAllWithParent(parent: Long?): List<MapGroupEntity>

    @Query("SELECT * FROM map_groups WHERE _id = :id LIMIT 1")
    suspend fun get(id: Long): MapGroupEntity?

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
        SELECT d.root AS groupId, COALESCE(m.created_on, m._id) AS createdOnOrId
        FROM descendants d JOIN maps m ON m.parent = d.id
        UNION ALL
        SELECT d.root AS groupId, f.created_on AS createdOnOrId
        FROM descendants d JOIN offline_map_files f ON f.parent = d.id
        """
    )
    suspend fun getAllContents(parent: Long?): List<GroupedMapEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(group: MapGroupEntity): Long

    @Delete
    suspend fun delete(group: MapGroupEntity)

    @Update
    suspend fun update(group: MapGroupEntity)
}
