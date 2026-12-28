package com.kylecorry.trail_sense.tools.field_guide.infrastructure

import com.kylecorry.sol.science.geology.CoordinateBounds
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.test_utils.TestData
import com.kylecorry.trail_sense.test_utils.TestUtils
import com.kylecorry.trail_sense.test_utils.TestUtils.context
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class FieldGuideRepoTest {

    private val repo = FieldGuideRepo.getInstance(context)

    @Before
    fun setUp() {
        TestUtils.setupApplication()
    }

    @Test
    fun getsOnlyPagesWithShownSightingsInTheBounds() = runBlocking {
        addPage("Inside", Coordinate(42.0, -72.0))
        addPage("Outside", Coordinate(50.0, -72.0))
        addPage("Hidden", Coordinate(42.0, -72.0), showOnMap = false)
        addPage("No location", null)

        val pages = repo.getMapPages(CoordinateBounds(43.0, -71.0, 41.0, -73.0))

        assertEquals(listOf("Inside"), pages.map { it.name })
        assertEquals(listOf(Coordinate(42.0, -72.0)), pages.single().sightings.map { it.location })
    }

    @Test
    fun getsSightingsOnBothSidesOfTheDateLine() = runBlocking {
        addPage("West", Coordinate(0.0, 179.0))
        addPage("East", Coordinate(0.0, -179.0))
        addPage("Outside", Coordinate(0.0, 0.0))

        val pages = repo.getMapPages(CoordinateBounds(10.0, -170.0, -10.0, 170.0))

        assertEquals(setOf("West", "East"), pages.map { it.name }.toSet())
    }

    private fun addPage(name: String, location: Coordinate?, showOnMap: Boolean = true) {
        val id = TestData.addFieldGuidePage(name)
        TestData.addFieldGuideSighting(id, location = location, showOnMap = showOnMap)
    }
}
