package com.kylecorry.trail_sense.tools.map

import androidx.test.platform.app.InstrumentationRegistry
import com.kylecorry.andromeda.core.cache.DependencyRegistry
import com.kylecorry.sol.science.geology.CoordinateBounds
import com.kylecorry.trail_sense.shared.io.FileSubsystem
import com.kylecorry.trail_sense.tools.map.infrastructure.LandModel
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
