package com.kylecorry.trail_sense.tools.map.map_layers

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Path
import android.os.Bundle
import androidx.core.graphics.createBitmap
import com.kylecorry.andromeda.canvas.CanvasDrawer
import com.kylecorry.andromeda.canvas.StrokeJoin
import com.kylecorry.andromeda.core.cache.DependencyRegistry
import com.kylecorry.andromeda.core.system.Resources
import com.kylecorry.andromeda.geojson.GeoJsonFeature
import com.kylecorry.andromeda.geojson.GeoJsonFeatureCollection
import com.kylecorry.andromeda.geojson.GeoJsonObject
import com.kylecorry.sol.science.geology.CoordinateBounds
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.main.getAppService
import com.kylecorry.trail_sense.shared.CustomUiUtils.getPrimaryMarkerColor
import com.kylecorry.trail_sense.shared.extensions.point
import com.kylecorry.trail_sense.shared.map_layers.ui.layers.geojson.sources.GeoJsonSource
import com.kylecorry.trail_sense.shared.map_layers.ui.layers.getPreferences
import com.kylecorry.trail_sense.shared.map_layers.ui.layers.MapLayerParams
import com.kylecorry.trail_sense.shared.colors.AppColor
import com.kylecorry.trail_sense.shared.sensors.LocationSubsystem
import com.kylecorry.trail_sense.shared.sensors.SensorService
import java.time.Duration

class MyLocationGeoJsonSource : GeoJsonSource {

    private var arrowBitmap: Bitmap? = null
    private var arrowBitmapKey: ArrowBitmapKey? = null
    private val hasCompass = DependencyRegistry.get<SensorService>().hasCompass()

    override suspend fun load(
        context: Context,
        bounds: CoordinateBounds,
        zoom: Int,
        params: Bundle
    ): GeoJsonObject {
        val preferences = params.getPreferences()
        val drawAccuracy = preferences.getBoolean(
            SHOW_ACCURACY,
            DEFAULT_SHOW_ACCURACY
        )
        val largeIndicator = preferences.getBoolean(
            LARGE_INDICATOR,
            DEFAULT_LARGE_INDICATOR
        )
        val userLocationSizeDp = if (largeIndicator) LARGE_SIZE_DP else DEFAULT_SIZE_DP
        val strokeWeight = if (largeIndicator) 3f else 2f
        val isStale = getAppService<LocationSubsystem>().isLocationStale
        val color = if (isStale) {
            AppColor.Gray.color
        } else {
            Resources.getPrimaryMarkerColor(context)
        }
        val features = mutableListOf<GeoJsonFeature>()

        if (drawAccuracy) {
            features.add(
                GeoJsonFeature.point(
                    Coordinate.zero,
                    color = color,
                    opacity = 25,
                    moveWithUserLocation = true,
                    scaleToLocationAccuracy = true
                )
            )
        }

        val isWidget = params.getBoolean(MapLayerParams.PARAM_IS_WIDGET, false)

        if (hasCompass && !isWidget) {
            features.add(
                GeoJsonFeature.point(
                    Coordinate.zero,
                    bitmap = getArrowBitmap(context, color, userLocationSizeDp, strokeWeight),
                    size = userLocationSizeDp,
                    moveWithUserLocation = true,
                    rotateWithUserAzimuth = true
                )
            )
        } else {
            features.add(
                GeoJsonFeature.point(
                    Coordinate.zero,
                    color = color,
                    strokeColor = Color.WHITE,
                    strokeWeight = strokeWeight,
                    size = userLocationSizeDp - 2 * strokeWeight,
                    moveWithUserLocation = true
                )
            )
        }
        return GeoJsonFeatureCollection(features)
    }

    private fun getArrowBitmap(context: Context, color: Int, sizeDp: Float, strokeWeight: Float): Bitmap {
        val key = ArrowBitmapKey(color, sizeDp, strokeWeight)
        val cached = arrowBitmap
        if (cached != null && arrowBitmapKey == key) {
            return cached
        }

        val size = Resources.dp(context, sizeDp).toInt()
        val bitmap = createBitmap(size, size)
        val canvas = Canvas(bitmap)
        val bitmapDrawer = CanvasDrawer(context, canvas)

        val outlineWidth = Resources.dp(context, strokeWeight)
        val inset = outlineWidth / 2f
        val bottom = size - inset

        val path = Path()
        path.moveTo(size * 0.1f + inset, bottom)
        path.lineTo(size / 2f, inset)
        path.lineTo(size * 0.9f - inset, bottom)
        path.lineTo(size / 2f, size * 0.8f)
        path.close()

        bitmapDrawer.strokeJoin(StrokeJoin.Round)
        bitmapDrawer.fill(color)
        bitmapDrawer.stroke(Color.WHITE)
        bitmapDrawer.strokeWeight(outlineWidth)
        bitmapDrawer.path(path)

        arrowBitmap = bitmap
        arrowBitmapKey = key
        return bitmap
    }

    override suspend fun cleanup() {
        arrowBitmap = null
    }

    private data class ArrowBitmapKey(val color: Int, val sizeDp: Float, val strokeWeight: Float)

    companion object {
        const val SOURCE_ID = "my_location"
        const val SHOW_ACCURACY = "show_accuracy"
        const val DEFAULT_SHOW_ACCURACY = true
        const val LARGE_INDICATOR = "large_indicator"
        const val DEFAULT_LARGE_INDICATOR = false
        private const val DEFAULT_SIZE_DP = 24f
        private const val LARGE_SIZE_DP = 34f
        val STALE_CHECK_INTERVAL: Duration = Duration.ofMinutes(1)
    }

}
