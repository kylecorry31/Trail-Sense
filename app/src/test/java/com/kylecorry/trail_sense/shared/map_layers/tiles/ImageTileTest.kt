package com.kylecorry.trail_sense.shared.map_layers.tiles

import android.graphics.Bitmap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertSame
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test
import org.mockito.kotlin.mock
import org.mockito.kotlin.never
import org.mockito.kotlin.verify
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

internal class ImageTileTest {

    @Test
    fun `cancellation leaves tile retryable`() {
        val tile = ImageTile("cancelled", Tile(0, 0, 1)) {
            throw CancellationException()
        }

        assertThrows(CancellationException::class.java) { runBlocking { tile.load() } }
        assertEquals(TileState.Stale, tile.state)
        assertTrue(tile.isLoadable())
    }

    @Test
    fun `cancelled load does not override its replacement`() = runBlocking {
        val replacementImage = CompletableDeferred<Bitmap>()
        val tile = ImageTile("replaced", Tile(0, 0, 1)) { CompletableDeferred<Bitmap>().await() }
        val cancelled = launch(start = CoroutineStart.UNDISPATCHED) { tile.load() }
        tile.invalidate()
        tile.setLoader { replacementImage.await() }
        val replacement = launch(start = CoroutineStart.UNDISPATCHED) { tile.load() }

        cancelled.cancelAndJoin()
        assertEquals(TileState.Loading, tile.state)

        replacementImage.complete(mock<Bitmap>())
        replacement.join()
        assertEquals(TileState.Loaded, tile.state)
    }

    @Test
    fun `late load does not replace the newer image`() = runBlocking {
        val lateImage = CompletableDeferred<Bitmap>()
        val late = mock<Bitmap>()
        val latest = mock<Bitmap>()
        val tile = ImageTile("late", Tile(0, 0, 1)) { lateImage.await() }
        val superseded = launch(start = CoroutineStart.UNDISPATCHED) { tile.load() }
        tile.invalidate()
        tile.setLoader { latest }
        tile.load()

        lateImage.complete(late)
        superseded.join()

        tile.withImage { assertSame(latest, it) }
        assertEquals(TileState.Loaded, tile.state)
        verify(late).recycle()
        verify(latest, never()).recycle()
    }

    @Test
    fun `neighbor image reads do not deadlock while both tiles reload`() {
        val readersReady = CountDownLatch(2)
        val loadersReady = CountDownLatch(2)
        val readNeighbors = CountDownLatch(1)
        val first = imageTile("first", loadersReady)
        val second = imageTile("second", loadersReady)

        val firstReader = daemonThread("first-reader") {
            first.withImage {
                readersReady.countDown()
                readNeighbors.await()
                second.withImage {}
            }
        }
        val secondReader = daemonThread("second-reader") {
            second.withImage {
                readersReady.countDown()
                readNeighbors.await()
                first.withImage {}
            }
        }

        firstReader.start()
        secondReader.start()
        assertTrue(readersReady.await(1, TimeUnit.SECONDS))

        val firstWriter = daemonThread("first-writer") {
            runBlocking { first.load() }
        }
        val secondWriter = daemonThread("second-writer") {
            runBlocking { second.load() }
        }

        firstWriter.start()
        secondWriter.start()
        assertTrue(loadersReady.await(1, TimeUnit.SECONDS))
        assertTrue(waitUntilWaiting(firstWriter))
        assertTrue(waitUntilWaiting(secondWriter))

        readNeighbors.countDown()

        val threads = listOf(firstReader, secondReader, firstWriter, secondWriter)
        threads.forEach { it.join(250) }
        assertFalse(
            threads.any { it.isAlive },
            "Neighbor image reads and queued reloads formed a lock cycle: " +
                    threads.joinToString { "${it.name}=${it.state}" }
        )
    }

    private fun imageTile(key: String, loadersReady: CountDownLatch): ImageTile {
        return ImageTile(
            key = key,
            tile = Tile(0, 0, 1),
            image = mock<Bitmap>(),
            loadFunction = {
                loadersReady.countDown()
                mock<Bitmap>()
            }
        )
    }

    private fun daemonThread(name: String, block: () -> Unit): Thread {
        return Thread(block, name).apply {
            isDaemon = true
        }
    }

    private fun waitUntilWaiting(thread: Thread): Boolean {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(1)
        while (System.nanoTime() < deadline) {
            if (thread.state == Thread.State.WAITING) {
                return true
            }
            Thread.yield()
        }
        return false
    }
}
