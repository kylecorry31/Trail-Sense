package com.kylecorry.trail_sense.shared.dem

import androidx.collection.MutableFloatList
import androidx.collection.MutableIntList
import com.kylecorry.andromeda.bitmaps.FloatBitmap

class ContourTracer(private val elevations: FloatBitmap) {

    private val width = elevations.width
    private val height = elevations.height
    private val links = IntArray(width * height * EDGES_PER_POINT * LINKS_PER_EDGE) { NO_LINK }

    /**
     * @return the lines, each as alternating x and y grid positions. The first and last positions of a closed line are the same.
     */
    fun trace(threshold: Float): List<FloatArray> {
        val edges = MutableIntList()
        for (y in 0 until height - 1) {
            for (x in 0 until width - 1) {
                linkCellEdges(x, y, threshold, edges)
            }
        }

        val lines = mutableListOf<FloatArray>()
        edges.forEach { if (hasOneLink(it)) lines.add(followLine(it, threshold)) }
        edges.forEach { if (hasLink(it)) lines.add(followLine(it, threshold)) }
        return lines
    }

    private fun linkCellEdges(x: Int, y: Int, threshold: Float, edges: MutableIntList) {
        val topLeft = elevations.get(x, y, 0) >= threshold
        val topRight = elevations.get(x + 1, y, 0) >= threshold
        val bottomLeft = elevations.get(x, y + 1, 0) >= threshold
        val bottomRight = elevations.get(x + 1, y + 1, 0) >= threshold
        if (topLeft == topRight && topLeft == bottomLeft && topLeft == bottomRight) {
            return
        }

        val top = horizontalEdge(x, y)
        val bottom = horizontalEdge(x, y + 1)
        val left = verticalEdge(x, y)
        val right = verticalEdge(x + 1, y)

        val isSaddle = topLeft == bottomRight && topRight == bottomLeft
        when {
            isSaddle && topLeft -> {
                link(top, right, edges)
                link(left, bottom, edges)
            }

            isSaddle -> {
                link(top, left, edges)
                link(right, bottom, edges)
            }

            topLeft != topRight && bottomLeft != bottomRight -> link(top, bottom, edges)
            topLeft != bottomLeft && topRight != bottomRight -> link(left, right, edges)
            topLeft != topRight -> link(top, if (topLeft != bottomLeft) left else right, edges)
            else -> link(bottom, if (topLeft != bottomLeft) left else right, edges)
        }
    }

    private fun followLine(start: Int, threshold: Float): FloatArray {
        val line = MutableFloatList()
        var edge = start
        while (edge != NO_LINK) {
            addPosition(edge, threshold, line)
            edge = takeNext(edge)
        }
        return FloatArray(line.size) { line[it] }
    }

    private fun addPosition(edge: Int, threshold: Float, line: MutableFloatList) {
        val point = edge / EDGES_PER_POINT
        val isHorizontal = edge % EDGES_PER_POINT == 0
        val x = point % width
        val y = point / width
        val start = elevations.get(x, y, 0)
        val end = if (isHorizontal) elevations.get(x + 1, y, 0) else elevations.get(x, y + 1, 0)
        val percent = (threshold - start) / (end - start)
        line.add(if (isHorizontal) x + percent else x.toFloat())
        line.add(if (isHorizontal) y.toFloat() else y + percent)
    }

    private fun horizontalEdge(x: Int, y: Int) = (y * width + x) * EDGES_PER_POINT

    private fun verticalEdge(x: Int, y: Int) = (y * width + x) * EDGES_PER_POINT + 1

    private fun link(first: Int, second: Int, edges: MutableIntList) {
        addLink(first, second)
        addLink(second, first)
        edges.add(first)
        edges.add(second)
    }

    private fun addLink(from: Int, to: Int) {
        val index = from * LINKS_PER_EDGE
        links[if (links[index] == NO_LINK) index else index + 1] = to
    }

    private fun takeNext(edge: Int): Int {
        val index = edge * LINKS_PER_EDGE
        val taken = if (links[index] != NO_LINK) index else index + 1
        val next = links[taken]
        links[taken] = NO_LINK
        if (next != NO_LINK) {
            removeLink(next, edge)
        }
        return next
    }

    private fun removeLink(from: Int, to: Int) {
        val index = from * LINKS_PER_EDGE
        links[if (links[index] == to) index else index + 1] = NO_LINK
    }

    private fun hasLink(edge: Int): Boolean {
        val index = edge * LINKS_PER_EDGE
        return links[index] != NO_LINK || links[index + 1] != NO_LINK
    }

    private fun hasOneLink(edge: Int): Boolean {
        val index = edge * LINKS_PER_EDGE
        return (links[index] != NO_LINK) != (links[index + 1] != NO_LINK)
    }

    companion object {
        private const val NO_LINK = -1
        private const val EDGES_PER_POINT = 2
        private const val LINKS_PER_EDGE = 2
    }
}
