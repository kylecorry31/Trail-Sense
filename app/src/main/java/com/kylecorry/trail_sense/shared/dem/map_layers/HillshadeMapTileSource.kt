package com.kylecorry.trail_sense.shared.dem.map_layers

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Bundle
import com.kylecorry.sol.math.MathExtensions.toRadians
import com.kylecorry.sol.math.trigonometry.Trigonometry
import com.kylecorry.sol.science.astronomy.Astronomy
import com.kylecorry.sol.time.Time.toZonedDateTime
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.shared.dem.DEM
import com.kylecorry.trail_sense.shared.dem.SlopeGrid
import com.kylecorry.trail_sense.shared.dem.getCellSizeX
import com.kylecorry.trail_sense.shared.dem.getCellSizeY
import com.kylecorry.trail_sense.shared.dem.getElevationTileSize
import com.kylecorry.trail_sense.shared.dem.getSlopeAngle
import com.kylecorry.trail_sense.shared.dem.getSlopeAspect
import com.kylecorry.trail_sense.shared.dem.getSlopeVector
import com.kylecorry.trail_sense.shared.map_layers.tiles.Tile
import com.kylecorry.trail_sense.shared.map_layers.ui.layers.MapLayerParams
import com.kylecorry.trail_sense.shared.map_layers.ui.layers.getPreferences
import com.kylecorry.trail_sense.shared.map_layers.ui.layers.tiles.TileSource
import com.kylecorry.trail_sense.tools.astronomy.domain.AstronomyService
import java.time.Instant
import java.time.ZonedDateTime
import kotlin.math.cos
import kotlin.math.sin

class HillshadeMapTileSource : TileSource {
    private val astronomy = AstronomyService()

    override suspend fun loadTile(context: Context, tile: Tile, params: Bundle): Bitmap? {
        val preferences = params.getPreferences()
        val drawAccurateShadows =
            preferences.getBoolean(
                DRAW_ACCURATE_SHADOWS,
                DEFAULT_DRAW_ACCURATE_SHADOWS
            )
        val highResolution =
            preferences.getBoolean(
                HIGH_RESOLUTION,
                DEFAULT_HIGH_RESOLUTION
            )
        val multiDirectionShading =
            preferences.getBoolean(
                MULTI_DIRECTION_SHADING,
                DEFAULT_MULTI_DIRECTION_SHADING
            )

        val time = Instant.ofEpochMilli(params.getLong(MapLayerParams.PARAM_TIME))
        val zonedDateTime = time.toZonedDateTime()
        val zoomLevel = tile.z.coerceIn(DEM.IMAGE_MIN_ZOOM_LEVEL, DEM.IMAGE_MAX_ZOOM_LEVEL)
        val bounds = tile.getBounds()
        val zFactor = 3f
        val samples = if (multiDirectionShading) 5 else 1
        val sampleSpacing = 45f
        val (azimuth, altitude) =
            getShadowConfig(bounds.center, zonedDateTime, drawAccurateShadows)
        val grid = SlopeGrid.fromZoomLevel(zoomLevel, highResolution) ?: return null
        val resolution = grid.resolution

        val cellSizeX = getCellSizeX(resolution, bounds)
        val cellSizeY = getCellSizeY(resolution)
        // WHY: Hillshade algorithm from https://pro.arcgis.com/en/pro-app/latest/tool-reference/3d-analyst/how-hillshade-works.htm
        val zenithRad = (90 - altitude).toRadians()
        val azimuths = getLightAzimuths(azimuth, samples, sampleSpacing)
            .map { Trigonometry.remapUnitAngle(it, 90f, true).toRadians() }
        val cosZenith = cos(zenithRad)
        val sinZenith = sin(zenithRad)

        val padding = 2
        return DEM.getElevationImage(
            bounds,
            resolution,
            getElevationTileSize(resolution, bounds),
            config = Bitmap.Config.ARGB_8888,
            padding = padding,
            neighborDistance = grid.neighborDistance,
            oceanColor = Color.WHITE,
            inlandWaterColor = Color.WHITE
        ) { x, y, getElevation ->
            val vector = getSlopeVector(cellSizeX, cellSizeY, x, y, getElevation, grid.neighborDistance)
            val slopeRad = getSlopeAngle(vector, zFactor)
            val aspectRad = getSlopeAspect(vector)

            var hillshade = 0.0
            for (azimuthRad in azimuths) {
                hillshade += 255 * (cosZenith * cos(slopeRad) +
                        sinZenith * sin(slopeRad) * cos(azimuthRad - aspectRad)) / samples
            }

            val gray = hillshade.toInt().coerceIn(0, 255)
            Color.rgb(gray, gray, gray)
        }.apply {
            setHasAlpha(false)
        }
    }

    companion object {
        const val SOURCE_ID = "hillshade"
        const val DRAW_ACCURATE_SHADOWS = "draw_accurate_shadows"
        const val HIGH_RESOLUTION = "high_resolution"
        const val MULTI_DIRECTION_SHADING = "multi_direction_shading"
        const val DEFAULT_DRAW_ACCURATE_SHADOWS = false
        const val DEFAULT_HIGH_RESOLUTION = false
        const val DEFAULT_MULTI_DIRECTION_SHADING = false
    }

    private fun getShadowConfig(
        location: Coordinate,
        time: ZonedDateTime,
        drawAccurateShadows: Boolean
    ): Pair<Float, Float> {
        if (!drawAccurateShadows) {
            return 315f to 45f
        }

        val sunPosition = astronomy.getSunPosition(location, time)
        if (sunPosition.altitude > AstronomyService.SUN_MIN_ALTITUDE_CIVIL) {
            return sunPosition.azimuth.value to sunPosition.altitude
        }

        if (astronomy.isMoonUp(
                location,
                time
            ) && Astronomy.getMoonPhase(time).illumination > 0.25f
        ) {
            val position = astronomy.getMoonPosition(location, time)

            return position.azimuth.value to position.altitude
        }

        return 315f to 45f
    }
}

internal fun getLightAzimuths(azimuth: Float, samples: Int, spacing: Float): List<Float> {
    val start = azimuth - (samples - 1) / 2f * spacing
    return List(samples) { start + it * spacing }
}
