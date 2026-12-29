package com.kylecorry.trail_sense.tools.map

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import androidx.test.platform.app.InstrumentationRegistry
import com.kylecorry.andromeda.core.cache.DependencyRegistry
import com.kylecorry.sol.science.geology.CoordinateBounds
import com.kylecorry.trail_sense.shared.io.FileSubsystem
import com.kylecorry.trail_sense.tools.map.infrastructure.LandModel
import com.kylecorry.trail_sense.tools.map.infrastructure.LandPolygon
import com.kylecorry.trail_sense.tools.map.infrastructure.LandPolygonRenderer
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class LandModelTest {

    @Before
    fun setup() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        DependencyRegistry.addSingleton(FileSubsystem.getInstance(context))
    }

    @Test
    fun keepsFillAndHolesWhenCoastSectionsAreOffscreen() {
        val ring = FloatArray(256) { i ->
            if (i % 2 == 0) {
                if (i < 128) -10f else 110f
            } else {
                val y = (i / 2 % 64) * 2f
                if (i < 128) y else 126f - y
            }
        }
        val hole = floatArrayOf(40f, 40f, 60f, 40f, 60f, 60f, 40f, 60f)
        val polygon = LandPolygon(listOf(ring, hole), RectF(-10f, 0f, 110f, 126f))
        val bitmap = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)
        val area = RectF(0f, 0f, 100f, 80f)
        LandPolygonRenderer.draw(Canvas(bitmap), listOf(polygon), area, Paint())
        assertEquals(Color.BLACK, bitmap.getPixel(5, 5))
        assertEquals(Color.TRANSPARENT, bitmap.getPixel(50, 50))
        assertEquals(Color.BLACK, bitmap.getPixel(95, 95))
        bitmap.recycle()
    }

    @Test
    fun drawsPolygonsInWebMercator() {
        val middleOfTile = 40.9799f
        val area = RectF(0f, 0f, 90f, 66.51326f)
        val ring = floatArrayOf(0f, 0f, 90f, 0f, 90f, middleOfTile, 0f, middleOfTile)
        val polygon = LandPolygon(listOf(ring), RectF(0f, 0f, 90f, middleOfTile))
        val bitmap = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888)
        LandPolygonRenderer.draw(Canvas(bitmap), listOf(polygon), area, Paint())
        assertEquals(Color.TRANSPARENT, bitmap.getPixel(128, 126))
        assertEquals(Color.BLACK, bitmap.getPixel(128, 129))
        bitmap.recycle()
    }

    @Test
    fun getShapes() = runBlocking {
        val shapes = LandModel.getShapes()

        assertTrue(shapes.land.size > 1000)
        assertTrue(shapes.lakes.size > 1000)
        assertEquals(3, shapes.coloredAreas.size)

        val polygons = shapes.land + shapes.lakes + shapes.coloredAreas.flatMap { it.second }
        for (polygon in polygons) {
            val exterior = polygon.rings[0]
            for (i in exterior.indices step 2) {
                assertTrue(exterior[i] in polygon.bounds.left..polygon.bounds.right)
                assertTrue(exterior[i + 1] in polygon.bounds.top..polygon.bounds.bottom)
            }
        }
    }

    @Test
    fun getCoastalLocations() = runBlocking {
        val sanFrancisco = CoordinateBounds(38.0, -122.2, 37.5, -123.0)
        val coast = LandModel.getCoastalLocations(sanFrancisco)
        assertTrue(coast.size >= 10)
        assertTrue(coast.all { sanFrancisco.contains(it) })

        val openOcean = CoordinateBounds(31.0, -44.0, 30.0, -45.0)
        assertTrue(LandModel.getCoastalLocations(openOcean).isEmpty())

        val inland = CoordinateBounds(38.5, -98.5, 38.0, -99.0)
        assertTrue(LandModel.getCoastalLocations(inland).isEmpty())

        val fijiAcrossAntimeridian = CoordinateBounds(-16.0, -179.0, -17.5, 179.0)
        val fiji = LandModel.getCoastalLocations(fijiAcrossAntimeridian)
        assertTrue(fiji.any { it.longitude > 179 })
        assertTrue(fiji.any { it.longitude < -179 })
    }
}
