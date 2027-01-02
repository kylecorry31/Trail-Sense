package com.kylecorry.trail_sense.shared.map_layers.tiles

import android.graphics.Bitmap
import android.util.Size
import com.kylecorry.sol.math.Vector2
import com.kylecorry.sol.science.geology.CoordinateBounds
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.shared.map_layers.ui.layers.IMapViewProjection
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertNull
import org.mockito.kotlin.any
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.times
import org.mockito.kotlin.verify

internal class TileQueueTest {

    private lateinit var tileQueue: TileQueue
    private lateinit var mockProjection: IMapViewProjection
    private lateinit var mockBounds: CoordinateBounds

    @BeforeEach
    fun setUp() {
        tileQueue = TileQueue()
        mockProjection = mock {
            on { resolutionPixels } doReturn 10f
            on { center } doReturn Coordinate(0.0, 0.0)
            on { toPixels(any<Coordinate>()) } doReturn Vector2(0f, 0f)
        }
        mockBounds = mock {
            on { north } doReturn 1.0
            on { south } doReturn -1.0
            on { east } doReturn 1.0
            on { west } doReturn -1.0
        }
    }

    @Test
    fun `enqueue adds tile to queue`() {
        val tile = Tile(0, 0, 1)
        val imageTile1 = ImageTile("test-key-1", tile) { null }
        val imageTile2 = ImageTile("test-key-2", tile) { null }

        tileQueue.enqueue(imageTile1)
        tileQueue.enqueue(imageTile2)

        assertEquals(2, tileQueue.count())
        assertFalse(tileQueue.isEmpty())
    }

    @Test
    fun `enqueue does not add duplicate keys`() {
        val tile = Tile(0, 0, 1)
        val imageTile1 = ImageTile("test-key", tile) { null }
        val imageTile2 = ImageTile("test-key", tile) { null }

        tileQueue.enqueue(imageTile1)
        tileQueue.enqueue(imageTile2)

        assertEquals(1, tileQueue.count())
    }

    @Test
    fun `clear removes all tiles`() {
        val tile = Tile(0, 0, 1)
        val imageTile = ImageTile("test-key", tile) { null }
        tileQueue.enqueue(imageTile)

        tileQueue.clear()

        assertEquals(0, tileQueue.count())
        assertTrue(tileQueue.isEmpty())
    }

    @Test
    fun `reports how many tiles are loading`() {
        assertEquals(0, tileQueue.getLoadingCount())
    }

    @Test
    fun `load does nothing without projection`() = runBlocking {
        val tile = Tile(0, 0, 1)
        var called = false
        val imageTile = ImageTile("test-key", tile) {
            called = true
            null
        }
        tileQueue.enqueue(imageTile)

        tileQueue.load(10)

        assertEquals(1, tileQueue.count())
        assertFalse(tileQueue.isEmpty())
        assertEquals(false, called)
    }

    @Test
    fun `projects each queued tile only once`() = runBlocking {
        val tiles = createTiles(8)
        tileQueue.setMapProjection(mockProjection)
        tileQueue.setDesiredTiles(tiles)
        tiles.forEach { tileQueue.enqueue(ImageTile(it.x.toString(), it) { null }) }
        tileQueue.requestLoad()
        withTimeout(1000) { tileQueue.awaitWork() }
        tileQueue.load(1)

        verify(mockProjection, times(tiles.size + 1)).toPixels(any<Coordinate>())
        assertTrue(tileQueue.isEmpty())
    }

    @Test
    fun `retries without another frame`() = runBlocking {
        val tile = Tile(0, 0, 1)
        var attempts = 0
        val image = ImageTile("retry", tile, errorRetryDelayMillis = 20) {
            if (++attempts == 1) error("Transient failure")
            null
        }
        tileQueue.setDesiredTiles(listOf(tile))
        tileQueue.enqueue(image)
        tileQueue.requestLoad()
        withTimeout(1000) {
            repeat(2) {
                tileQueue.awaitWork()
                tileQueue.load(1)
            }
        }
        assertEquals(2, attempts)
        assertEquals(TileState.Empty, image.state)
    }

    @Test
    fun `loads queued tiles when a projection is available`() = runBlocking {
        val newProjection = mock<IMapViewProjection> {
            on { resolutionPixels } doReturn 20f
            on { center } doReturn Coordinate(1.0, 1.0)
            on { toPixels(any<Coordinate>()) } doReturn Vector2(10f, 10f)
        }

        val mockSize = mock<Size> {
            on { width } doReturn 256
            on { height } doReturn 256
        }
        val mockBitmap = mock<Bitmap>()
        val tile = Tile(0, 0, 1, mockSize)
        val desiredTiles = listOf(tile)

        tileQueue.setMapProjection(newProjection)
        tileQueue.setDesiredTiles(desiredTiles)

        var called = false
        var expectedResponse: ImageTile? = null
        val imageTile = ImageTile("test-key", tile) {
            called = true
            mockBitmap
        }

        tileQueue.setChangeListener {
            expectedResponse = it
        }

        tileQueue.enqueue(imageTile)
        assertNull(expectedResponse)
        assertEquals(TileState.Idle, imageTile.state)

        tileQueue.load(10)

        var image: Bitmap? = null
        imageTile.withImage { image = it }

        assertEquals(0, tileQueue.count())
        assertTrue(tileQueue.isEmpty())
        assertEquals(true, called)
        assertEquals(imageTile, expectedResponse)
        assertEquals(mockBitmap, image)
        assertEquals(TileState.Loaded, imageTile.state)
    }

    @Test
    fun `loads all tiles with limited concurrency`() = runBlocking {
        val tiles = createTiles(6)
        var loading = 0
        var maxLoading = 0
        val imageTiles = tiles.map { tile ->
            ImageTile("tile-${tile.x}", tile) {
                loading++
                maxLoading = maxOf(maxLoading, loading)
                yield()
                loading--
                mock<Bitmap>()
            }
        }
        tileQueue.setDesiredTiles(tiles)
        imageTiles.forEach { tileQueue.enqueue(it) }

        tileQueue.load(2)

        assertTrue(imageTiles.all { it.state == TileState.Loaded })
        assertEquals(2, maxLoading)
        assertTrue(tileQueue.isEmpty())
    }

    @Test
    fun `starts next tile while another is still loading`() = runBlocking {
        val tiles = createTiles(3)
        val othersLoaded = CompletableDeferred<Unit>()
        var loadedCount = 0
        val slow = ImageTile("slow", tiles[0]) {
            othersLoaded.await()
            mock<Bitmap>()
        }
        val others = tiles.drop(1).map { tile ->
            ImageTile("fast-${tile.x}", tile) {
                loadedCount++
                if (loadedCount == 2) {
                    othersLoaded.complete(Unit)
                }
                mock<Bitmap>()
            }
        }
        tileQueue.setDesiredTiles(tiles)
        (listOf(slow) + others).forEach { tileQueue.enqueue(it) }

        withTimeout(5000) { tileQueue.load(2) }

        assertEquals(TileState.Loaded, slow.state)
    }

    @Test
    fun `skips tiles that are no longer desired`() = runBlocking {
        val tiles = createTiles(2)
        val second = ImageTile("second", tiles[1]) { mock<Bitmap>() }
        val first = ImageTile("first", tiles[0]) {
            tileQueue.setDesiredTiles(listOf(tiles[0]))
            mock<Bitmap>()
        }
        tileQueue.setDesiredTiles(tiles)
        tileQueue.enqueue(first)
        tileQueue.enqueue(second)

        tileQueue.load(1)

        assertEquals(TileState.Loaded, first.state)
        assertEquals(TileState.Idle, second.state)
    }

    @Test
    fun `retries failed tile`() = runBlocking {
        val tile = Tile(0, 0, 1)
        val image = mock<Bitmap>()
        var attempts = 0
        val imageTile = ImageTile(
            key = "retry-tile",
            tile = tile,
            loadFunction = {
                attempts++
                if (attempts == 1) throw IllegalStateException("Temporary load failure")
                image
            },
            errorRetryDelayMillis = 0
        )
        tileQueue.setMapProjection(mockProjection)
        tileQueue.setDesiredTiles(listOf(tile))

        tileQueue.enqueue(imageTile)
        tileQueue.load(1)
        assertEquals(TileState.Error, imageTile.state)

        tileQueue.load(1)
        assertEquals(2, attempts)
        assertEquals(TileState.Loaded, imageTile.state)
    }

    @Test
    fun `waits before retrying failed tile`() = runBlocking {
        val tile = Tile(0, 0, 1)
        var attempts = 0
        val imageTile = ImageTile(
            key = "delayed-retry-tile",
            tile = tile,
            errorRetryDelayMillis = 10_000,
            loadFunction = {
                attempts++
                throw IllegalStateException("Temporary load failure")
            }
        )
        tileQueue.setMapProjection(mockProjection)
        tileQueue.setDesiredTiles(listOf(tile))

        tileQueue.enqueue(imageTile)
        tileQueue.load(1)
        tileQueue.load(1)

        assertEquals(1, attempts)
        assertEquals(1, tileQueue.count())
    }

    private fun createTiles(count: Int): List<Tile> {
        val size = mock<Size>()
        return (0 until count).map { Tile(it, 0, 3, size) }
    }
}
