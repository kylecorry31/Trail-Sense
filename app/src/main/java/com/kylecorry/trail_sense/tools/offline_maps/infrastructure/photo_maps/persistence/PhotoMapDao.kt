package com.kylecorry.trail_sense.tools.offline_maps.infrastructure.photo_maps.persistence

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Query
import androidx.room.Upsert

@Dao
interface PhotoMapDao {
    @Query("SELECT * FROM maps")
    suspend fun getAll(): List<PhotoMapEntity>

    @Query("SELECT * FROM maps where parent IS :parent")
    suspend fun getAllWithParent(parent: Long?): List<PhotoMapEntity>

    @Query("SELECT * FROM maps WHERE _id = :id LIMIT 1")
    suspend fun get(id: Long): PhotoMapEntity?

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
        SELECT d.root AS groupId, m.*
        FROM descendants d JOIN maps m ON m.parent = d.id
        """
    )
    suspend fun getAllInChildGroups(parent: Long?): List<GroupedPhotoMapEntity>

    @Query(
        """
        WITH RECURSIVE descendants(id) AS (
            SELECT _id FROM map_groups WHERE parent IS :parent
            UNION
            SELECT g._id FROM map_groups g JOIN descendants d ON g.parent = d.id
        )
        SELECT * FROM maps
        WHERE parent IS :parent OR parent IN (SELECT id FROM descendants)
        """
    )
    suspend fun getAllNested(parent: Long?): List<PhotoMapEntity>

    @Upsert
    suspend fun upsert(map: PhotoMapEntity): Long

    @Query("UPDATE maps SET image_width = :width, image_height = :height WHERE _id = :id")
    suspend fun updateImageSize(id: Long, width: Int, height: Int)

    @Delete
    suspend fun delete(map: PhotoMapEntity)
}
