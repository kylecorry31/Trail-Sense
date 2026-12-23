package com.kylecorry.trail_sense.shared.extensions

import android.graphics.Bitmap
import android.graphics.Color
import com.kylecorry.andromeda.geojson.GeoJsonBoundingBox
import com.kylecorry.andromeda.geojson.GeoJsonFeature
import com.kylecorry.andromeda.geojson.GeoJsonFeatureCollection
import com.kylecorry.andromeda.geojson.GeoJsonGeometry
import com.kylecorry.andromeda.geojson.GeoJsonGeometryCollection
import com.kylecorry.andromeda.geojson.GeoJsonLineString
import com.kylecorry.andromeda.geojson.GeoJsonMultiLineString
import com.kylecorry.andromeda.geojson.GeoJsonMultiPoint
import com.kylecorry.andromeda.geojson.GeoJsonMultiPolygon
import com.kylecorry.andromeda.geojson.GeoJsonObject
import com.kylecorry.andromeda.geojson.GeoJsonPoint
import com.kylecorry.andromeda.geojson.GeoJsonPolygon
import com.kylecorry.andromeda.geojson.GeoJsonPosition
import com.kylecorry.sol.science.geology.CoordinateBounds
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.shared.map_layers.ui.layers.SizeUnit
import com.kylecorry.trail_sense.tools.paths.domain.LineStyle
import java.util.UUID

fun GeoJsonObject.normalize(): List<GeoJsonFeature> {
    return when (this) {
        is GeoJsonFeatureCollection -> normalize()
        is GeoJsonFeature -> normalize()
        is GeoJsonGeometry -> normalize().map { GeoJsonFeature(null, it, null, it.boundingBox) }
        else -> emptyList()
    }
}

fun GeoJsonFeatureCollection.normalize(): List<GeoJsonFeature> {
    return features.flatMap { it.normalize() }
}

fun GeoJsonFeature.normalize(): List<GeoJsonFeature> {
    if (geometry == null) {
        return emptyList()
    }
    return geometry!!.normalize().map {
        GeoJsonFeature(id, it, properties, it.boundingBox ?: boundingBox)
    }
}

fun GeoJsonGeometry.normalize(): List<GeoJsonGeometry> {
    val geometry = mutableListOf<GeoJsonGeometry>()
    when (this) {
        is GeoJsonGeometryCollection -> {
            geometry.addAll(this.geometries)
        }

        is GeoJsonMultiLineString -> {
            lines?.forEach {
                geometry.add(GeoJsonLineString(it, boundingBox))
            }
        }

        is GeoJsonMultiPoint -> {
            points?.forEach {
                geometry.add(GeoJsonPoint(it, boundingBox))
            }
        }

        is GeoJsonMultiPolygon -> {
            polygons?.forEach {
                geometry.add(GeoJsonPolygon(it, boundingBox))
            }
        }

        else -> {
            geometry.add(this)
        }
    }
    return geometry
}

fun GeoJsonFeature.getNumberProperty(property: String): Number? {
    return properties?.get(property) as? Number
}

fun GeoJsonFeature.getIntProperty(property: String): Int? {
    return getNumberProperty(property)?.toInt()
}

fun GeoJsonFeature.getStringProperty(property: String): String? {
    return properties?.get(property) as? String
}

fun GeoJsonFeature.getBooleanProperty(property: String): Boolean? {
    return properties?.get(property) as? Boolean
}

fun GeoJsonFeature.getFloatProperty(property: String): Float? {
    val property = getNumberProperty(property)?.toFloat() ?: return null
    return if (!property.isFinite()) {
        null
    } else {
        property
    }
}

fun GeoJsonFeature.getLongProperty(property: String): Long? {
    return getNumberProperty(property)?.toLong()
}

fun GeoJsonFeature.getColor(): Int? {
    return getIntProperty(GEO_JSON_PROPERTY_COLOR)
}

fun GeoJsonFeature.getName(): String? {
    return getStringProperty(GEO_JSON_PROPERTY_NAME)?.take(GEO_JSON_NAME_MAX_LENGTH)
}

fun GeoJsonFeature.getDescription(): String? {
    return getStringProperty(GEO_JSON_PROPERTY_DESCRIPTION)
}

fun GeoJsonFeature.getStrokeColor(): Int? {
    return getIntProperty(GEO_JSON_PROPERTY_STROKE_COLOR)
}

fun GeoJsonFeature.getRotateWithUserAzimuth(): Boolean {
    return getBooleanProperty(GEO_JSON_PROPERTY_ROTATE_WITH_USER_AZIMUTH) ?: false
}

fun GeoJsonFeature.getRotation(): Float? {
    return getFloatProperty(GEO_JSON_PROPERTY_ROTATION)
}

fun GeoJsonFeature.getMoveWithUserLocation(): Boolean {
    return getBooleanProperty(GEO_JSON_PROPERTY_MOVE_WITH_USER_LOCATION) ?: false
}

fun GeoJsonFeature.getScaleToLocationAccuracy(): Boolean {
    return getBooleanProperty(GEO_JSON_PROPERTY_SCALE_TO_LOCATION_ACCURACY) ?: false
}

fun GeoJsonFeature.getBitmap(): Bitmap? {
    return properties?.get(GEO_JSON_PROPERTY_BITMAP) as? Bitmap
}

fun GeoJsonFeature.getIcon(): Long? {
    return getLongProperty(GEO_JSON_PROPERTY_ICON)
}

fun GeoJsonFeature.getIconColor(): Int? {
    return getIntProperty(GEO_JSON_PROPERTY_ICON_COLOR)
}

fun GeoJsonFeature.getIconSize(): Float? {
    return getFloatProperty(GEO_JSON_PROPERTY_ICON_SIZE)?.coerceAtLeast(0f)
}

fun GeoJsonFeature.getOpacity(): Int {
    return getIntProperty(GEO_JSON_PROPERTY_OPACITY)?.coerceIn(0, 255) ?: 255
}

fun GeoJsonFeature.getSize(): Float? {
    return getFloatProperty(GEO_JSON_PROPERTY_SIZE)?.coerceAtLeast(0f)
}

fun GeoJsonFeature.getStrokeWeight(): Float? {
    return getFloatProperty(GEO_JSON_PROPERTY_STROKE_WEIGHT)?.coerceAtLeast(0f)
}

fun GeoJsonFeature.getLayerId(): String? {
    return getStringProperty(GEO_JSON_PROPERTY_LAYER_ID)
}


fun GeoJsonFeature.getSizeUnit(): SizeUnit {
    return when (getStringProperty(GEO_JSON_PROPERTY_SIZE_UNIT)) {
        GEO_JSON_PROPERTY_SIZE_UNIT_METERS -> SizeUnit.Meters
        GEO_JSON_PROPERTY_SIZE_UNIT_PIXELS -> SizeUnit.Pixels
        else -> SizeUnit.DensityPixels
    }
}

fun GeoJsonFeature.isClickable(): Boolean {
    return getBooleanProperty(GEO_JSON_PROPERTY_IS_CLICKABLE) ?: false
}

fun GeoJsonFeature.getMarkerShape(): String? {
    return getStringProperty(GEO_JSON_PROPERTY_MARKER_SHAPE)
}


fun GeoJsonFeature.getLineStyle(): LineStyle? {
    val lineStyleId = getStringProperty(GEO_JSON_PROPERTY_LINE_STYLE)
    return LineStyle.entries.firstOrNull { it.stringId == lineStyleId }
}

fun GeoJsonFeature.Companion.lineString(
    points: List<Coordinate>,
    id: Long? = null,
    name: String? = null,
    lineStyle: LineStyle = LineStyle.Solid,
    color: Int = Color.WHITE,
    thicknessScale: Float = 1f,
    bounds: CoordinateBounds? = CoordinateBounds.from(points),
    description: String? = null,
    isClickable: Boolean = false,
    layerId: String? = null,
    additionalProperties: Map<String, Any?> = emptyMap()
): GeoJsonFeature {
    return GeoJsonFeature(
        id,
        GeoJsonLineString(points.map { point ->
            GeoJsonPosition(point.longitude, point.latitude)
        }),
        mapOf(
            GEO_JSON_PROPERTY_NAME to name,
            GEO_JSON_PROPERTY_LINE_STYLE to lineStyle.stringId,
            GEO_JSON_PROPERTY_COLOR to color,
            GEO_JSON_PROPERTY_STROKE_WEIGHT to DEFAULT_LINE_STRING_STROKE_WEIGHT_DP * thicknessScale,
            GEO_JSON_PROPERTY_DESCRIPTION to description,
            GEO_JSON_PROPERTY_IS_CLICKABLE to isClickable,
            GEO_JSON_PROPERTY_LAYER_ID to layerId
        ) + additionalProperties,
        boundingBox = bounds?.let { createBoundingBox(it) }
    )
}

fun GeoJsonFeature.Companion.point(
    point: Coordinate,
    id: Any? = null,
    name: String? = null,
    color: Int? = null,
    icon: Long? = null,
    iconColor: Int? = null,
    markerShape: String? = GEO_JSON_PROPERTY_MARKER_SHAPE_CIRCLE,
    isClickable: Boolean = false,
    strokeColor: Int? = null,
    strokeWeight: Float? = null,
    opacity: Int? = null,
    size: Float? = null,
    iconSize: Float? = size,
    sizeUnit: String? = null,
    rotation: Float? = null,
    rotateWithUserAzimuth: Boolean = false,
    moveWithUserLocation: Boolean = false,
    scaleToLocationAccuracy: Boolean = false,
    bitmap: Bitmap? = null,
    layerId: String? = null,
    bounds: CoordinateBounds? = CoordinateBounds(
        point.latitude,
        point.longitude,
        point.latitude,
        point.longitude
    ),
    additionalProperties: Map<String, Any?> = emptyMap()
): GeoJsonFeature {
    val boundingBox = bounds?.let { createBoundingBox(it) }
    return GeoJsonFeature(
        id,
        GeoJsonPoint(GeoJsonPosition(point.longitude, point.latitude), boundingBox),
        mapOf(
            GEO_JSON_PROPERTY_NAME to name,
            GEO_JSON_PROPERTY_SIZE to size,
            GEO_JSON_PROPERTY_SIZE_UNIT to sizeUnit,
            GEO_JSON_PROPERTY_ICON to icon,
            GEO_JSON_PROPERTY_ICON_SIZE to iconSize,
            GEO_JSON_PROPERTY_ICON_COLOR to iconColor,
            GEO_JSON_PROPERTY_COLOR to color,
            GEO_JSON_PROPERTY_MARKER_SHAPE to markerShape,
            GEO_JSON_PROPERTY_IS_CLICKABLE to isClickable,
            GEO_JSON_PROPERTY_STROKE_COLOR to strokeColor,
            GEO_JSON_PROPERTY_STROKE_WEIGHT to strokeWeight,
            GEO_JSON_PROPERTY_OPACITY to opacity,
            GEO_JSON_PROPERTY_ROTATE_WITH_USER_AZIMUTH to rotateWithUserAzimuth,
            GEO_JSON_PROPERTY_ROTATION to rotation,
            GEO_JSON_PROPERTY_MOVE_WITH_USER_LOCATION to moveWithUserLocation,
            GEO_JSON_PROPERTY_SCALE_TO_LOCATION_ACCURACY to scaleToLocationAccuracy,
            GEO_JSON_PROPERTY_BITMAP to bitmap,
            GEO_JSON_PROPERTY_LAYER_ID to layerId
        ) + additionalProperties,
        boundingBox = boundingBox
    )
}

fun GeoJsonFeature.Companion.polygon(
    rings: List<List<Coordinate>>,
    id: Long? = null,
    name: String? = null,
    color: Int? = null,
    strokeColor: Int? = null,
    strokeWeight: Float? = null,
    opacity: Int? = null,
    bounds: CoordinateBounds? = CoordinateBounds.from(rings.flatten()),
    additionalProperties: Map<String, Any?> = emptyMap()
): GeoJsonFeature {
    val boundingBox = bounds?.let { createBoundingBox(it) }
    return GeoJsonFeature(
        id,
        GeoJsonPolygon(rings.map { ring ->
            ring.map { point -> GeoJsonPosition(point.longitude, point.latitude) }
        }, boundingBox),
        mapOf(
            GEO_JSON_PROPERTY_NAME to name,
            GEO_JSON_PROPERTY_COLOR to color,
            GEO_JSON_PROPERTY_STROKE_COLOR to strokeColor,
            GEO_JSON_PROPERTY_STROKE_WEIGHT to strokeWeight,
            GEO_JSON_PROPERTY_OPACITY to opacity
        ) + additionalProperties,
        boundingBox = boundingBox
    )
}

private fun createBoundingBox(bounds: CoordinateBounds): GeoJsonBoundingBox {
    return GeoJsonBoundingBox(bounds.west, bounds.south, bounds.east, bounds.north)
}

const val GEO_JSON_PROPERTY_COLOR = "color"
const val GEO_JSON_PROPERTY_STROKE_COLOR = "strokeColor"
const val GEO_JSON_PROPERTY_STROKE_WEIGHT = "strokeWeight"
const val GEO_JSON_PROPERTY_NAME = "name"
const val GEO_JSON_PROPERTY_DESCRIPTION = "description"
const val GEO_JSON_PROPERTY_MARKER_SHAPE = "markerShape"
const val GEO_JSON_PROPERTY_MARKER_SHAPE_NONE = "none"
const val GEO_JSON_PROPERTY_MARKER_SHAPE_CIRCLE = "circle"
const val GEO_JSON_PROPERTY_ICON = "icon"
const val GEO_JSON_PROPERTY_ICON_COLOR = "iconColor"
const val GEO_JSON_PROPERTY_ICON_SIZE = "iconSize"
const val GEO_JSON_PROPERTY_SIZE = "size"
const val GEO_JSON_PROPERTY_OPACITY = "opacity"
const val GEO_JSON_PROPERTY_LINE_STYLE = "lineStyle"
const val GEO_JSON_PROPERTY_IS_CLICKABLE = "isClickable"
const val GEO_JSON_PROPERTY_SIZE_UNIT = "sizeUnit"
const val GEO_JSON_PROPERTY_SIZE_UNIT_PIXELS = "px"
const val GEO_JSON_PROPERTY_SIZE_UNIT_DENSITY_PIXELS = "dp"
const val GEO_JSON_PROPERTY_SIZE_UNIT_METERS = "m"
const val GEO_JSON_PROPERTY_ROTATE_WITH_USER_AZIMUTH = "rotateWithUserAzimuth"
const val GEO_JSON_PROPERTY_ROTATION = "rotation"
const val GEO_JSON_PROPERTY_MOVE_WITH_USER_LOCATION = "moveWithUserLocation"
const val GEO_JSON_PROPERTY_SCALE_TO_LOCATION_ACCURACY = "scaleToLocationAccuracy"
val GEO_JSON_PROPERTY_BITMAP = UUID.randomUUID().toString()
val GEO_JSON_PROPERTY_LAYER_ID = UUID.randomUUID().toString()
const val DEFAULT_LINE_STRING_STROKE_WEIGHT_DP = 2.25f
const val GEO_JSON_NAME_MAX_LENGTH = 200
