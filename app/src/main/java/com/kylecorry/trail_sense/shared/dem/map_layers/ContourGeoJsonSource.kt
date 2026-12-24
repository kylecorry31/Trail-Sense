package com.kylecorry.trail_sense.shared.dem.map_layers

import android.content.Context

import android.os.Bundle
import com.kylecorry.andromeda.core.cache.DependencyRegistry
import com.kylecorry.andromeda.core.math.DecimalFormatter
import com.kylecorry.andromeda.geojson.GeoJsonFeature
import com.kylecorry.andromeda.geojson.GeoJsonFeatureCollection
import com.kylecorry.andromeda.geojson.GeoJsonObject
import com.kylecorry.sol.science.geology.CoordinateBounds
import com.kylecorry.sol.units.Distance
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.shared.dem.DEM
import com.kylecorry.trail_sense.shared.dem.colors.ElevationColorMapFactory
import com.kylecorry.trail_sense.shared.dem.colors.ElevationColorStrategy
import com.kylecorry.trail_sense.shared.extensions.lineString
import com.kylecorry.trail_sense.shared.map_layers.ui.layers.geojson.sources.GeoJsonSource
import com.kylecorry.trail_sense.shared.map_layers.ui.layers.getPreferences
import com.kylecorry.trail_sense.shared.withId
import com.kylecorry.trail_sense.tools.paths.domain.LineStyle
import kotlin.math.roundToInt

class ContourGeoJsonSource : GeoJsonSource {

    private val units = DependencyRegistry.get<UserPreferences>().baseDistanceUnits

    private val validIntervals by lazy {
        if (units.isMetric) {
            mapOf(
                11 to 200f,
                12 to 100f,
                13 to 50f,
                14 to 50f,
                15 to 50f,
                16 to 10f,
                17 to 10f,
                18 to 10f,
                19 to 10f
            )
        } else {
            mapOf(
                11 to Distance.feet(1000f).meters().value,
                12 to Distance.feet(500f).meters().value,
                13 to Distance.feet(200f).meters().value,
                14 to Distance.feet(200f).meters().value,
                15 to Distance.feet(200f).meters().value,
                16 to Distance.feet(40f).meters().value,
                17 to Distance.feet(40f).meters().value,
                18 to Distance.feet(40f).meters().value,
                19 to Distance.feet(40f).meters().value
            )
        }
    }

    private val showLabelsOnAllContoursZoomLevels = setOf(
        11, 14, 15, 19
    )

    override suspend fun load(
        context: Context,
        bounds: CoordinateBounds,
        zoom: Int,
        params: Bundle
    ): GeoJsonObject? {
        val preferences = params.getPreferences()
        val strategyId = preferences.getString(COLOR)?.toLongOrNull()
        val colorScale = ElevationColorMapFactory().getElevationColorMap(
            ElevationColorStrategy.entries.withId(strategyId ?: 0) ?: DEFAULT_COLOR
        )
        val contourZoom = zoom.coerceAtMost(MAX_ZOOM)
        val interval = validIntervals[contourZoom] ?: return null
        val contours = DEM.getContourLines(
            bounds,
            interval,
            DEM.CONTOUR_ZOOM_TO_RESOLUTION[contourZoom] ?: return null
        )
        var i = -10000L

        val features = contours.flatMap { level ->
            val isImportantLine = (level.elevation / interval).roundToInt() % 5 == 0
            val name = DecimalFormatter.format(
                Distance.meters(level.elevation).convertTo(units).value, 0
            )
            val color = colorScale.getElevationColor(level.elevation)
            level.lines.map { line ->
                GeoJsonFeature.lineString(
                    line,
                    i++,
                    name = if (isImportantLine || showLabelsOnAllContoursZoomLevels.contains(
                            contourZoom
                        )
                    ) {
                        name
                    } else {
                        null
                    },
                    color = color,
                    lineStyle = LineStyle.Solid,
                    thicknessScale = if (isImportantLine) {
                        0.45f
                    } else {
                        0.25f
                    }
                )
            }
        }

        return GeoJsonFeatureCollection(features)
    }

    companion object {
        const val SOURCE_ID = "contour"
        private const val MAX_ZOOM = 19
        const val DEFAULT_SHOW_LABELS = true
        const val COLOR = "color"
        val DEFAULT_COLOR = ElevationColorStrategy.Brown
    }
}
