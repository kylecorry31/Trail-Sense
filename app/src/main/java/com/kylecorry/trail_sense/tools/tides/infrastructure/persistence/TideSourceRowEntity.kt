package com.kylecorry.trail_sense.tools.tides.infrastructure.persistence

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.kylecorry.sol.science.oceanography.Tide
import com.kylecorry.trail_sense.shared.data.Identifiable
import java.time.Instant
import java.time.ZoneId

@Entity(tableName = "tide_table_rows", indices = [Index(value = ["table_id"])])
data class TideSourceRowEntity(
    @PrimaryKey(autoGenerate = true) @ColumnInfo(name = "_id") override val id: Long,
    @ColumnInfo(name = "table_id") val sourceId: Long,
    @ColumnInfo(name = "time") val time: Instant,
    @ColumnInfo(name = "high") val isHigh: Boolean,
    @ColumnInfo(name = "height") val heightMeters: Float?
) : Identifiable {

    fun toTide(): Tide {
        return Tide(
            time.atZone(ZoneId.systemDefault()),
            isHigh,
            heightMeters
        )
    }

    companion object {
        fun from(id: Long, sourceId: Long, tide: Tide): TideSourceRowEntity {
            return TideSourceRowEntity(
                id,
                sourceId,
                tide.time.toInstant(),
                tide.isHigh,
                tide.height
            )
        }
    }

}
