package com.kylecorry.trail_sense.tools.paths.infrastructure.persistence

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.kylecorry.sol.math.Range
import com.kylecorry.sol.science.geology.CoordinateBounds
import com.kylecorry.sol.units.Distance
import com.kylecorry.trail_sense.shared.colors.AppColor
import com.kylecorry.trail_sense.shared.data.Identifiable
import com.kylecorry.trail_sense.tools.paths.domain.LineStyle
import com.kylecorry.trail_sense.tools.paths.domain.Path
import com.kylecorry.trail_sense.tools.paths.domain.PathMetadata
import com.kylecorry.trail_sense.tools.paths.domain.PathOwner
import com.kylecorry.trail_sense.tools.paths.domain.PathPointColoringStyle
import com.kylecorry.trail_sense.tools.paths.domain.PathStyle
import java.time.Instant

@Entity(tableName = "paths", indices = [Index(value = ["parentId"])])
data class PathEntity(
    @ColumnInfo(name = "name") val name: String?,
    @ColumnInfo(name = "lineStyle") val lineStyle: LineStyle,
    @ColumnInfo(name = "pointStyle") val pointStyle: PathPointColoringStyle,
    @ColumnInfo(name = "color") val color: AppColor,
    @ColumnInfo(name = "visible") val visible: Boolean,
    @ColumnInfo(name = "temporary") val temporary: Boolean = false,
    @ColumnInfo(name = "distance") val distance: Float,
    @ColumnInfo(name = "numWaypoints") val numWaypoints: Int,
    @ColumnInfo(name = "startTime") val startTime: Long?,
    @ColumnInfo(name = "endTime") val endTime: Long?,
    @ColumnInfo(name = "north") val north: Double,
    @ColumnInfo(name = "east") val east: Double,
    @ColumnInfo(name = "south") val south: Double,
    @ColumnInfo(name = "west") val west: Double,
    @ColumnInfo(name = "parentId") val parentId: Long?,
    @ColumnInfo(name = "owner", defaultValue = "1") val owner: PathOwner
) : Identifiable {
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "_id")
    override var id: Long = 0L

    fun toPath(): Path {
        return Path(
            id,
            name,
            PathStyle(
                lineStyle,
                pointStyle,
                color.color,
                visible
            ),
            PathMetadata(
                Distance.meters(distance),
                numWaypoints,
                if (startTime != null && endTime != null) Range(
                    Instant.ofEpochMilli(startTime),
                    Instant.ofEpochMilli(endTime)
                ) else null,
                CoordinateBounds(north, east, south, west)
            ),
            temporary,
            parentId = parentId,
            owner = owner
        )
    }

    companion object {
        fun from(path: Path): PathEntity {
            return PathEntity(
                path.name,
                path.style.line,
                path.style.point,
                AppColor.values().firstOrNull { it.color == path.style.color } ?: AppColor.Gray,
                path.style.visible,
                path.temporary,
                path.metadata.distance.meters().value,
                path.metadata.waypoints,
                path.metadata.times?.start?.toEpochMilli(),
                path.metadata.times?.end?.toEpochMilli(),
                path.metadata.bounds.north,
                path.metadata.bounds.east,
                path.metadata.bounds.south,
                path.metadata.bounds.west,
                path.parentId,
                path.owner
            ).also {
                it.id = path.id
            }
        }
    }


}
