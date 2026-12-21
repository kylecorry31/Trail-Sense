package com.kylecorry.trail_sense.tools.beacons.infrastructure.persistence

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.shared.colors.AppColor
import com.kylecorry.trail_sense.tools.beacons.domain.Beacon
import com.kylecorry.trail_sense.tools.beacons.domain.BeaconIcon
import com.kylecorry.trail_sense.tools.beacons.domain.BeaconOwner

@Entity(
    tableName = "beacons",
    indices = [
        Index(value = ["beacon_group_id"]),
        Index(value = ["temporary", "owner"])
    ]
)
data class BeaconEntity(
    @ColumnInfo(name = "name") val name: String,
    @ColumnInfo(name = "latitude") val latitude: Double,
    @ColumnInfo(name = "longitude") val longitude: Double,
    @ColumnInfo(name = "visible") val visible: Boolean,
    @ColumnInfo(name = "comment") val comment: String?,
    @ColumnInfo(name = "beacon_group_id") val beaconGroupId: Long?,
    @ColumnInfo(name = "elevation") val elevation: Float?,
    @ColumnInfo(name = "temporary") val temporary: Boolean,
    @ColumnInfo(name = "owner") val owner: BeaconOwner,
    @ColumnInfo(name = "color") val color: AppColor,
    @ColumnInfo(name = "icon") val icon: BeaconIcon?,
    @ColumnInfo(name = "images") val images: String?
) {

    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "_id")
    var id: Long = 0

    val coordinate: Coordinate
        get() = Coordinate(latitude, longitude)

    val imagePaths: List<String>
        get() = images?.split(',')?.filter { it.isNotBlank() } ?: emptyList()

    fun toBeacon(): Beacon {
        return Beacon(
            id,
            name,
            coordinate,
            visible,
            comment,
            beaconGroupId,
            elevation,
            temporary = temporary,
            color = color.color,
            owner = owner,
            icon = icon,
            images = imagePaths
        )
    }


    companion object {
        fun from(beacon: Beacon): BeaconEntity {
            return BeaconEntity(
                beacon.name,
                beacon.coordinate.latitude,
                beacon.coordinate.longitude,
                beacon.visible,
                beacon.comment,
                beacon.parentId,
                beacon.elevation,
                beacon.temporary,
                beacon.owner,
                AppColor.values().firstOrNull { it.color == beacon.color } ?: AppColor.Orange,
                beacon.icon,
                beacon.images.joinToString(",").ifEmpty { null }
            ).also {
                it.id = beacon.id
            }
        }
    }

}
