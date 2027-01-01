package com.kylecorry.trail_sense.tools.astronomy

import android.graphics.Bitmap
import android.graphics.Color
import android.os.Bundle
import androidx.test.platform.app.InstrumentationRegistry
import com.kylecorry.trail_sense.shared.map_layers.tiles.TileMath
import com.kylecorry.trail_sense.shared.map_layers.ui.layers.MapLayerParams
import com.kylecorry.trail_sense.shared.map_layers.ui.layers.tiles.TileSource
import com.kylecorry.trail_sense.tools.astronomy.map_layers.LunarEclipseTileSource
import com.kylecorry.trail_sense.tools.astronomy.map_layers.SolarEclipseTileSource
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

class EclipseTileSourceTest {

    @Test
    fun rendersSolarEclipse() {
        val source = SolarEclipseTileSource()
        val total = "2024-04-08T18:18:00Z"
        for (showPath in listOf(false, true)) {
            val dark = checkNotNull(source.load(25.3, -104.1, 10, total, showPath))
            assertEquals(200, Color.alpha(dark.getPixel(128, 128)))
            assertNotNull(source.load(0.0, 0.0, 0, total, showPath))
            assertNull(source.load(-30.0, 100.0, 10, total, showPath))
            assertNull(source.load(25.3, -104.1, 10, "2024-04-20T18:18:00Z", showPath))
        }
    }

    @Test
    fun rendersLunarEclipse() {
        val source = LunarEclipseTileSource()
        val total = "2025-03-14T06:58:00Z"
        for (showPath in listOf(false, true)) {
            assertNotNull(source.load(20.0, -100.0, 10, total, showPath))
            assertNotNull(source.load(0.0, 0.0, 0, total, showPath))
            assertNull(source.load(20.0, 80.0, 10, total, showPath))
            assertNull(source.load(20.0, -100.0, 10, "2025-03-20T06:58:00Z", showPath))
        }
    }

    private fun TileSource.load(
        latitude: Double,
        longitude: Double,
        zoom: Int,
        time: String,
        showPath: Boolean
    ): Bitmap? = runBlocking {
        val params = Bundle().apply {
            putLong(MapLayerParams.PARAM_TIME, Instant.parse(time).toEpochMilli())
            putBundle(MapLayerParams.PARAM_PREFERENCES, Bundle().apply {
                putBoolean(SolarEclipseTileSource.SHOW_PATH, showPath)
            })
        }
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        loadTile(context, TileMath.getTile(latitude, longitude, zoom), params)
    }
}
