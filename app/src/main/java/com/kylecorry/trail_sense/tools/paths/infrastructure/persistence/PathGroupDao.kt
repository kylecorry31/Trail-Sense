package com.kylecorry.trail_sense.tools.paths.infrastructure.persistence

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update

@Dao
interface PathGroupDao {

    @Query("SELECT * FROM path_groups WHERE parent IS :parent")
    suspend fun getAllWithParent(parent: Long?): List<PathGroupEntity>

    @Query("SELECT * FROM path_groups WHERE _id = :id LIMIT 1")
    suspend fun get(id: Long): PathGroupEntity?

    /**
     * @return every item nested at any depth in each group directly inside the parent
     */
    @Query(
        """
        WITH RECURSIVE descendants(root, id) AS (
            SELECT _id, _id FROM path_groups WHERE parent IS :parent
            UNION
            SELECT d.root, g._id FROM path_groups g JOIN descendants d ON g.parent = d.id
        )
        SELECT d.root AS groupId, i._id AS id, i.distance, i.north, i.east, i.south, i.west
        FROM descendants d JOIN paths i ON i.parentId = d.id
        """
    )
    suspend fun getAllContents(parent: Long?): List<GroupedPathEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(group: PathGroupEntity): Long

    @Delete
    suspend fun delete(group: PathGroupEntity)

    @Update
    suspend fun update(group: PathGroupEntity)
}
