package com.kylecorry.trail_sense.tools.offline_maps.infrastructure.persistence

import com.kylecorry.andromeda.core.units.PercentBounds
import com.kylecorry.andromeda.core.units.PercentCoordinate
import com.kylecorry.sol.math.geometry.Size
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.main.getAppService
import com.kylecorry.trail_sense.main.persistence.AppDatabase
import com.kylecorry.trail_sense.test_utils.TestData
import com.kylecorry.trail_sense.test_utils.TestUtils
import com.kylecorry.trail_sense.test_utils.TestUtils.context
import com.kylecorry.trail_sense.tools.offline_maps.domain.OfflineMapService
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class MapRepoTest {

    private val dao = AppDatabase.getInstance(context).photoMapDao()
    private val repo = MapRepo.getInstance(context)

    @Before
    fun setUp() {
        TestUtils.setupApplication()
    }

    @Test
    fun savesTheImageSizeWhenAMapIsFirstLoaded() = runBlocking {
        val id = TestData.addPhotoMap("Test", Coordinate.zero)
        val map = repo.getPhotoMap(id)!!
        repo.add(map)
        assertNull(dao.get(id)?.imageWidth)

        assertEquals(Size(100f, 100f), repo.getPhotoMap(id)?.georeference?.imageSize)

        assertEquals(100, dao.get(id)?.imageWidth)
        assertEquals(100, dao.get(id)?.imageHeight)
    }

    @Test
    fun usesTheSavedImageSize() = runBlocking {
        val id = TestData.addPhotoMap("Test", Coordinate.zero)
        dao.updateImageSize(id, 30, 40)

        assertEquals(Size(30f, 40f), repo.getPhotoMap(id)?.georeference?.imageSize)
    }

    @Test
    fun readsTheImageSizeAgainAfterTheImageIsCropped() = runBlocking {
        val id = TestData.addPhotoMap("Test", Coordinate.zero)
        val map = repo.getPhotoMap(id)!!
        val leftHalf = PercentBounds(
            PercentCoordinate(0f, 0f),
            PercentCoordinate(0.5f, 0f),
            PercentCoordinate(0f, 1f),
            PercentCoordinate(0.5f, 1f)
        )

        getAppService<OfflineMapService>().warp(map, leftHalf)

        assertEquals(Size(50f, 100f), repo.getPhotoMap(id)?.georeference?.imageSize)
    }
}
