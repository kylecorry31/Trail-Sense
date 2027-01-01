package com.kylecorry.trail_sense.shared.map_layers

import android.content.Context
import com.kylecorry.sol.math.geometry.Rectangle
import com.kylecorry.sol.science.geology.CoordinateBounds
import com.kylecorry.trail_sense.shared.map_layers.ui.layers.IMapViewProjection
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock

class MapLayerBackgroundTaskTest {

    private val task = MapLayerBackgroundTask()
    private val updates = Channel<String>(Channel.UNLIMITED)

    @ParameterizedTest
    @CsvSource(
        "44.123456789, -71.012345678, 43.987654321, -71.987654321, same bounds",
        "44.1, -71.1, 44.0, -71.9, inside",
    )
    fun `skips updates covered by the last run`(north: Double, east: Double, south: Double, west: Double, name: String) =
        runBlocking {
            schedule("first", bounds)
            assertNextUpdate("first")

            schedule(name, CoordinateBounds(north, east, south, west))
            schedule("moved", movedBounds)

            assertNextUpdate("moved")
        }

    @Test
    fun `updates when zoom changes`() = runBlocking {
        schedule("first", bounds)
        assertNextUpdate("first")

        schedule("zoomed", bounds, zoom = 11f)

        assertNextUpdate("zoomed")
    }

    @Test
    fun `updates when invalid`() = runBlocking {
        schedule("first", bounds)
        assertNextUpdate("first")

        schedule("invalid", bounds, isInvalid = true)

        assertNextUpdate("invalid")
    }

    @Test
    fun `ends with the newest view during rapid changes`() = runBlocking {
        repeat(200) { round ->
            repeat(10) { schedule("$round-$it", bounds, isInvalid = true) }
            withTimeout(5000) {
                do {
                    val update = updates.receive()
                } while (update != "$round-9")
            }
            assertNull(withTimeoutOrNull(5) { updates.receive() })
        }
    }

    private fun schedule(name: String, bounds: CoordinateBounds, zoom: Float = 10f, isInvalid: Boolean = false) {
        val projection = mock<IMapViewProjection> { on { this.zoom } doReturn zoom }
        task.scheduleUpdate(
            mock<Context>(),
            Rectangle(0f, 100f, 100f, 0f),
            bounds,
            projection,
            isInvalid,
            snapToTiles = false
        ) { _, _, _, _ -> updates.send(name) }
    }

    private suspend fun assertNextUpdate(name: String) {
        assertEquals(name, withTimeout(5000) { updates.receive() })
    }

    companion object {
        private val bounds = CoordinateBounds(44.123456789, -71.012345678, 43.987654321, -71.987654321)
        private val movedBounds = CoordinateBounds(45.0, -71.012345678, 44.5, -71.987654321)
    }
}
