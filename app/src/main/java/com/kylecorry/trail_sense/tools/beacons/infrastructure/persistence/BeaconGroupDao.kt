package com.kylecorry.trail_sense.tools.beacons.infrastructure.persistence

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update

@Dao
interface BeaconGroupDao {
    @Query("SELECT * FROM beacon_groups WHERE parent IS :parent")
    suspend fun getAllWithParent(parent: Long?): List<BeaconGroupEntity>

    @Query("SELECT * FROM beacon_groups WHERE _id = :id LIMIT 1")
    suspend fun get(id: Long): BeaconGroupEntity?

    /**
     * @return every item nested at any depth in each group directly inside the parent
     */
    @Query(
        """
        WITH RECURSIVE descendants(root, id) AS (
            SELECT _id, _id FROM beacon_groups WHERE parent IS :parent
            UNION
            SELECT d.root, g._id FROM beacon_groups g JOIN descendants d ON g.parent = d.id
        )
        SELECT d.root AS groupId, i._id AS id, i.latitude, i.longitude
        FROM descendants d JOIN beacons i ON i.beacon_group_id = d.id
        WHERE i.`temporary` = 0
        """
    )
    suspend fun getAllContents(parent: Long?): List<GroupedBeaconEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(beaconGroup: BeaconGroupEntity): Long

    @Delete
    suspend fun delete(beaconGroup: BeaconGroupEntity)

    @Update
    suspend fun update(beaconGroup: BeaconGroupEntity)
}
