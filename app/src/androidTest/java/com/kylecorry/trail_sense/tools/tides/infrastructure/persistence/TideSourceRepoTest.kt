package com.kylecorry.trail_sense.tools.tides.infrastructure.persistence

import com.kylecorry.sol.science.geology.CoordinateBounds
import com.kylecorry.sol.science.oceanography.Tide
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.test_utils.TestUtils
import com.kylecorry.trail_sense.test_utils.TestUtils.context
import com.kylecorry.trail_sense.tools.tides.domain.TideEstimator
import com.kylecorry.trail_sense.tools.tides.domain.TideSource
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.time.ZonedDateTime

class TideSourceRepoTest {

    private val repo = TideSourceRepo.getInstance(context)

    @Before
    fun setUp() {
        TestUtils.setupApplication()
    }

    @Test
    fun getsOnlyVisibleTidesInTheBounds() = runBlocking {
        addTide("Inside", Coordinate(42.0, -72.0))
        addTide("Outside", Coordinate(50.0, -72.0))
        addTide("Hidden", Coordinate(42.0, -72.0), isVisible = false)
        addTide("No location", null)

        val saved = repo.getTideSources(CoordinateBounds(43.0, -71.0, 41.0, -73.0)).filter { it.id > 0 }

        assertEquals(listOf("Inside"), saved.map { it.name })
        assertEquals(1, saved.single().tides.size)
    }

    @Test
    fun getsAllTidesWithoutBounds() = runBlocking {
        addTide("Shown", Coordinate(42.0, -72.0))
        addTide("Hidden", null, isVisible = false)

        val saved = repo.getTideSources().filter { it.id > 0 }

        assertEquals(setOf("Shown", "Hidden"), saved.map { it.name }.toSet())
    }

    private suspend fun addTide(name: String, location: Coordinate?, isVisible: Boolean = true) {
        repo.addTideSource(
            TideSource(
                0,
                listOf(Tide.high(ZonedDateTime.now())),
                name,
                isVisible,
                estimator = TideEstimator.Clock(location, true)
            )
        )
    }
}
