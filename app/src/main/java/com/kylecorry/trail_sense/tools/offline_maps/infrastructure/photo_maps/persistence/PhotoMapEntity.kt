package com.kylecorry.trail_sense.tools.offline_maps.infrastructure.photo_maps.persistence

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.kylecorry.andromeda.core.units.PercentCoordinate
import com.kylecorry.sol.math.geometry.Size
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.tools.offline_maps.domain.OfflineMapFile
import com.kylecorry.trail_sense.tools.offline_maps.domain.photo_maps.PhotoMap
import com.kylecorry.trail_sense.tools.offline_maps.domain.photo_maps.PhotoMapGeoreference
import com.kylecorry.trail_sense.tools.offline_maps.domain.photo_maps.calibration.MapCalibrationPoint
import com.kylecorry.trail_sense.tools.offline_maps.domain.photo_maps.projections.MapProjectionType
import java.time.Instant

/**
 * @param imageWidth the width of the image in pixels, or null if it hasn't been read since the map was last saved
 * @param imageHeight the height of the image in pixels, or null if it hasn't been read since the map was last saved
 */
@Entity(tableName = "maps", indices = [Index(value = ["parent"])])
data class PhotoMapEntity(
    @ColumnInfo(name = "name") val name: String,
    @ColumnInfo(name = "filename") val filename: String,
    @ColumnInfo(name = "latitude1") val latitude1: Double?,
    @ColumnInfo(name = "longitude1") val longitude1: Double?,
    @ColumnInfo(name = "percentX1") val percentX1: Float?,
    @ColumnInfo(name = "percentY1") val percentY1: Float?,
    @ColumnInfo(name = "latitude2") val latitude2: Double?,
    @ColumnInfo(name = "longitude2") val longitude2: Double?,
    @ColumnInfo(name = "percentX2") val percentX2: Float?,
    @ColumnInfo(name = "percentY2") val percentY2: Float?,
    @ColumnInfo(name = "warped") val warped: Boolean,
    @ColumnInfo(name = "rotated") val rotated: Boolean,
    @ColumnInfo(name = "projection") val projection: MapProjectionType = MapProjectionType.Mercator,
    @ColumnInfo(name = "rotation") val rotation: Int = 0,
    @ColumnInfo(name = "parent") val parent: Long? = null,
    @ColumnInfo(name = "pdfWidth") val pdfWidth: Int? = null,
    @ColumnInfo(name = "pdfHeight") val pdfHeight: Int? = null,
    @ColumnInfo(name = "visible") val visible: Boolean = true,
    @ColumnInfo(name = "created_on") val createdOn: Long? = null,
    @ColumnInfo(name = "image_width") val imageWidth: Int? = null,
    @ColumnInfo(name = "image_height") val imageHeight: Int? = null,
) {
    @PrimaryKey(autoGenerate = true)
    @ColumnInfo(name = "_id")
    var id: Long = 0

    fun toMap(): PhotoMap {
        val points = mutableListOf<MapCalibrationPoint>()

        if (percentX1 != null && percentY1 != null && longitude1 != null && latitude1 != null) {
            points.add(
                MapCalibrationPoint(
                    Coordinate(latitude1, longitude1),
                    PercentCoordinate(percentX1, percentY1)
                )
            )
        }

        if (percentX2 != null && percentY2 != null && longitude2 != null && latitude2 != null) {
            points.add(
                MapCalibrationPoint(
                    Coordinate(latitude2, longitude2),
                    PercentCoordinate(percentX2, percentY2)
                )
            )
        }

        // WHY: Placeholder metadata that the repo populates
        val metadata = PhotoMapGeoreference(
            Size(0f, 0f),
            if (pdfWidth != null && pdfHeight != null) Size(
                pdfWidth.toFloat(),
                pdfHeight.toFloat()
            ) else null,
            projectionType = projection,
            isWarpingCompleted = warped,
            rotation = rotation / 10f,
            calibrationPoints = points
        )

        return PhotoMap(
            id,
            name,
            listOf(
                OfflineMapFile(filename, 0, PhotoMap.FILE_ROLE_IMAGE)
            ),
            metadata,
            parent,
            visible,
            createdOn = createdOn?.let { Instant.ofEpochMilli(it) })
    }

    companion object {
        fun from(map: PhotoMap): PhotoMapEntity {
            val metadata = map.georeference
            return PhotoMapEntity(
                map.name,
                map.imageFile.path,
                if (metadata.calibrationPoints.isNotEmpty()) metadata.calibrationPoints[0].location.latitude else null,
                if (metadata.calibrationPoints.isNotEmpty()) metadata.calibrationPoints[0].location.longitude else null,
                if (metadata.calibrationPoints.isNotEmpty()) metadata.calibrationPoints[0].imageLocation.x else null,
                if (metadata.calibrationPoints.isNotEmpty()) metadata.calibrationPoints[0].imageLocation.y else null,
                if (metadata.calibrationPoints.size > 1) metadata.calibrationPoints[1].location.latitude else null,
                if (metadata.calibrationPoints.size > 1) metadata.calibrationPoints[1].location.longitude else null,
                if (metadata.calibrationPoints.size > 1) metadata.calibrationPoints[1].imageLocation.x else null,
                if (metadata.calibrationPoints.size > 1) metadata.calibrationPoints[1].imageLocation.y else null,
                metadata.isWarpingCompleted,
                metadata.rotation != 0f,
                metadata.projectionType,
                (metadata.rotation * 10).toInt(),
                map.parentId,
                metadata.unscaledPdfSize?.width?.toInt(),
                metadata.unscaledPdfSize?.height?.toInt(),
                map.visible,
                map.createdOn?.toEpochMilli()
                // WHY: The image size is intentionally not written back, the image may have changed so it must be read again
            ).also {
                it.id = map.id
            }
        }
    }

}
