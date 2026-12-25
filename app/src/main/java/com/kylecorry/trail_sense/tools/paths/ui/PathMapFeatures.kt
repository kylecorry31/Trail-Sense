package com.kylecorry.trail_sense.tools.paths.ui

import android.content.Context
import android.graphics.Color
import com.kylecorry.andromeda.core.ui.Colors
import com.kylecorry.andromeda.geojson.GeoJsonFeature
import com.kylecorry.andromeda.geojson.GeoJsonFeatureCollection
import com.kylecorry.trail_sense.shared.extensions.lineString
import com.kylecorry.trail_sense.shared.extensions.point
import com.kylecorry.trail_sense.tools.beacons.domain.BeaconIcon

object PathMapFeatures {
    fun create(context: Context, selection: PathSelection): GeoJsonFeatureCollection {
        val path = selection.screen.path
        val points = selection.screen.stats.points
        val waypointFeatures = points.asBeacons(context, path.style.point, selection.point?.id).map {
            GeoJsonFeature.point(
                it.coordinate,
                it.id,
                it.name,
                color = it.color,
                icon = it.icon?.id,
                iconColor = Colors.mostContrastingColor(Color.WHITE, Color.BLACK, it.color),
                size = 8f,
                iconSize = 8f * 0.75f,
                isClickable = true,
                strokeColor = Color.TRANSPARENT
            )
        }
        val endpointFeatures = listOfNotNull(
            points.lastOrNull()?.let {
                GeoJsonFeature.point(
                    it.coordinate,
                    id = "path-start-${path.id}",
                    color = path.style.color,
                    strokeColor = Color.WHITE,
                    strokeWeight = 1f,
                    size = 8f
                )
            },
            points.firstOrNull()?.let {
                GeoJsonFeature.point(
                    it.coordinate,
                    id = "path-end-${path.id}",
                    color = Color.WHITE,
                    icon = BeaconIcon.Flag.id,
                    iconColor = path.style.color,
                    strokeColor = path.style.color,
                    strokeWeight = 1f,
                    size = 12f,
                    iconSize = 8f
                )
            }
        )
        val pathFeature = GeoJsonFeature.lineString(
            points.map { it.coordinate },
            path.id,
            path.name,
            lineStyle = path.style.line,
            color = path.style.color
        )
        return GeoJsonFeatureCollection(endpointFeatures + waypointFeatures + pathFeature)
    }
}
