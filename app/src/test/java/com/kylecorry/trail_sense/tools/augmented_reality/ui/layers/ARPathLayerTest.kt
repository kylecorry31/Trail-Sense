package com.kylecorry.trail_sense.tools.augmented_reality.ui.layers

import com.kylecorry.andromeda.core.units.PixelCoordinate
import com.kylecorry.sol.math.Vector3
import com.kylecorry.sol.units.Bearing
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.tools.augmented_reality.domain.position.AugmentedRealityCoordinate
import com.kylecorry.trail_sense.tools.augmented_reality.ui.AugmentedRealityView
import com.kylecorry.trail_sense.tools.navigation.domain.Destination
import com.kylecorry.trail_sense.shared.map_layers.IMappablePath
import com.kylecorry.trail_sense.shared.map_layers.MappableLocation
import com.kylecorry.trail_sense.shared.map_layers.MappablePath
import com.kylecorry.trail_sense.tools.paths.domain.LineStyle
import com.kylecorry.trail_sense.tools.paths.domain.Path
import com.kylecorry.trail_sense.tools.paths.domain.PathPoint
import com.kylecorry.trail_sense.tools.paths.domain.PathStyle
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.argumentCaptor
import org.mockito.kotlin.atLeastOnce
import org.mockito.kotlin.doReturn
import org.mockito.kotlin.mock
import org.mockito.kotlin.verify

class ARPathLayerTest {
    private val layer = ARPathLayer(100f, false)
    private val start = Coordinate(42.0, -72.0)
    private val middle = Coordinate(42.001, -72.0)
    private val end = Coordinate(42.002, -72.0)
    private val path = Path(1, "Route", PathStyle.default().copy(visible = false), mock())
    private val destination = Destination.Path(path, listOf(start, middle, end).mapIndexed { index, point ->
        PathPoint(index.toLong(), path.id, point)
    })

    private fun ARPathLayer.getPaths(location: Coordinate): List<IMappablePath> {
        destination?.route?.navigate(location, null)
        return getPaths()
    }

    @Test
    fun `navigation preserves elevation profile as route advances`() {
        layer.destination = Destination.Path(path, listOf(
            PathPoint(1, path.id, start, 100f),
            PathPoint(2, path.id, middle, 200f),
            PathPoint(3, path.id, end, 150f)
        ))

        assertEquals(listOf(100f, 200f, 150f), layer.getPaths(start).single().points.map { it.elevation })
        val pastMiddle = Coordinate(42.0011, -72.0)
        assertEquals(listOf(150f), layer.getPaths(pastMiddle).single().points.map { it.elevation }.drop(1))
    }

    @Test
    fun `hidden destination is shown and route advances`() {
        layer.destination = destination
        val initial = layer.getPaths(start).single()
        assertEquals(path.name, initial.name)
        assertEquals(path.style.color, initial.color)
        assertEquals(listOf(start, middle, end), initial.points.map { it.coordinate }.distinct())

        val advanced = layer.getPaths(middle).single()
        assertEquals(listOf(middle, end), advanced.points.map { it.coordinate }.distinct())
    }

    @Test
    fun `destination replaces saved path and clearing restores it`() {
        val saved = MappablePath(path.id, emptyList(), path.style.color, LineStyle.Solid)
        val other = saved.copy(id = 2)
        layer.setPaths(listOf(saved, other))
        layer.destination = destination
        val displayed = layer.getPaths(start)
        assertEquals(listOf(other.id, path.id), displayed.map { it.id })
        assertEquals(other, displayed.first())

        layer.destination = null
        assertEquals(listOf(saved, other), layer.getPaths(start))
    }

    @Test
    fun `clearing hidden destination removes route`() {
        layer.destination = destination
        layer.getPaths(start)
        layer.destination = null
        assertEquals(emptyList<MappablePath>(), layer.getPaths(start))
    }

    @Test
    fun `snaps nearest path to user`() {
        val positions = getDisplayedPositions(snapToPath = true)

        positions.forEach { assertEquals(0f, it.x, 0.1f) }
    }

    @Test
    fun `shows path at recorded location when snap to path is off`() {
        val positions = getDisplayedPositions(snapToPath = false)

        positions.forEach { assertEquals(5f, it.x, 0.1f) }
    }

    @Test
    fun `snaps path elevation to user`() {
        val positions = getDisplayedPositions(snapToPath = true, adjustForPathElevation = true)

        positions.forEach { assertEquals(-2f, it.z, 0.1f) }
    }

    @Test
    fun `shows path at recorded elevation when snap to path is off`() {
        val positions = getDisplayedPositions(snapToPath = false, adjustForPathElevation = true)

        positions.forEach { assertEquals(8f, it.z, 0.1f) }
    }

    /**
     * @return the east, north, up positions in meters of a path that is 5 meters east of and 10 meters above the user
     */
    private fun getDisplayedPositions(
        snapToPath: Boolean,
        adjustForPathElevation: Boolean = false
    ): List<Vector3> {
        val view = mock<AugmentedRealityView> {
            on { location } doReturn start
            on { altitude } doReturn 100f
            on { toPixel(any<AugmentedRealityCoordinate>(), any()) } doReturn PixelCoordinate(0f, 0f)
        }
        val east = start.plus(5.0, Bearing.from(90f))
        val points = listOf(
            east.plus(20.0, Bearing.from(180f)),
            east.plus(20.0, Bearing.from(0f))
        ).mapIndexed { index, point -> MappableLocation(index.toLong(), point, 0, null, elevation = 110f) }

        val layer = ARPathLayer(100f, adjustForPathElevation, snapToPath)
        layer.appearance = ARPathAppearance.Line
        layer.setPaths(listOf(MappablePath(1, points, 0, LineStyle.Solid)))
        runBlocking { layer.update(mock(), view) }

        val coordinates = argumentCaptor<AugmentedRealityCoordinate>()
        verify(view, atLeastOnce()).toPixel(coordinates.capture(), any())
        return coordinates.allValues.map { it.position }
    }
}
