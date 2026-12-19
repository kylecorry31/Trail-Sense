package com.kylecorry.trail_sense.tools.astronomy

import android.graphics.Color
import android.os.Bundle
import androidx.test.platform.app.InstrumentationRegistry
import com.kylecorry.trail_sense.shared.map_layers.tiles.TileMath
import com.kylecorry.trail_sense.shared.map_layers.ui.layers.MapLayerParams
import com.kylecorry.trail_sense.tools.astronomy.map_layers.NightTileSource
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class NightTileSourceTest {

    @Test
    fun rendersDayNightAndTwilight() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val source = NightTileSource()
        val params = Bundle().apply {
            putLong(MapLayerParams.PARAM_TIME, Instant.parse("2026-03-20T12:00:00Z").toEpochMilli())
        }
        for (smooth in listOf(false, true)) {
            params.putBundle(MapLayerParams.PARAM_PREFERENCES, Bundle().apply {
                putBoolean(NightTileSource.SMOOTH, smooth)
            })
            assertNull(source.loadTile(context, TileMath.getTile(0.0, 0.0, 10), params))
            val dark = checkNotNull(source.loadTile(context, TileMath.getTile(0.0, 170.0, 10), params))
            assertEquals(200, Color.alpha(dark.getPixel(128, 128)))
            dark.recycle()
            val twilight = checkNotNull(source.loadTile(context, TileMath.getTile(0.0, 100.0, 10), params))
            assertTrue(Color.alpha(twilight.getPixel(128, 128)) in 1..199)
            twilight.recycle()
        }
    }
}
