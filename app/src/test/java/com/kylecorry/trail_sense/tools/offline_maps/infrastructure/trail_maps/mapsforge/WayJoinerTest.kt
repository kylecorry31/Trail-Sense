package com.kylecorry.trail_sense.tools.offline_maps.infrastructure.trail_maps.mapsforge

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.mapsforge.core.model.LatLong
import org.mapsforge.core.model.Tag
import org.mapsforge.map.datastore.Way

internal class WayJoinerTest {

    private val a = LatLong(0.0, 0.0)
    private val b = LatLong(0.0, 0.001)
    private val c = LatLong(0.0, 0.002)

    @Test
    fun `joins ways that share an endpoint`() {
        val lines = WayJoiner.join(listOf(wayOf(a, b), wayOf(b, c)))

        assertEquals(1, lines.size)
        assertEquals(listOf(a, b, c), lines[0].points)
    }

    @Test
    fun `joins ways drawn in opposite directions`() {
        val lines = WayJoiner.join(listOf(wayOf(a, b), wayOf(c, b)))

        assertEquals(1, lines.size)
        assertEquals(listOf(a, b, c), lines[0].points)
    }

    @Test
    fun `extends the start of the line`() {
        val lines = WayJoiner.join(listOf(wayOf(b, c), wayOf(a, b)))

        assertEquals(1, lines.size)
        assertEquals(listOf(a, b, c), lines[0].points)
    }

    @Test
    fun `joins across a gentle bend`() {
        val bent = LatLong(0.0005, 0.002)

        val lines = WayJoiner.join(listOf(wayOf(a, b), wayOf(b, bent)))

        assertEquals(1, lines.size)
    }

    @Test
    fun `does not join across a sharp turn`() {
        val backwards = LatLong(0.0001, 0.0)

        val lines = WayJoiner.join(listOf(wayOf(a, b), wayOf(b, backwards)))

        assertEquals(2, lines.size)
    }

    @Test
    fun `continues straightest at a fork`() {
        val branch = LatLong(0.001, 0.0015)

        val lines = WayJoiner.join(listOf(wayOf(a, b), wayOf(b, branch), wayOf(b, c)))

        assertEquals(2, lines.size)
        assertEquals(listOf(a, b, c), lines[0].points)
        assertEquals(listOf(b, branch), lines[1].points)
    }

    @Test
    fun `keeps unconnected ways separate`() {
        val far = LatLong(1.0, 1.0)
        val farther = LatLong(1.0, 1.001)

        val lines = WayJoiner.join(listOf(wayOf(a, b), wayOf(far, farther)))

        assertEquals(2, lines.size)
    }

    @Test
    fun `uses the layer of the first way`() {
        val lines = WayJoiner.join(listOf(wayOf(a, b, layer = 3), wayOf(b, c, layer = 1)))

        assertEquals(3.toByte(), lines[0].layer)
    }

    private fun wayOf(vararg points: LatLong, layer: Byte = 0): Way {
        return Way(layer, listOf(Tag("name", "Trail")), arrayOf(arrayOf(*points)), null)
    }
}
