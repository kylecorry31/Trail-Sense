package com.kylecorry.trail_sense.tools.paths.domain

import com.kylecorry.sol.units.Coordinate
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

internal class PathEditorTest {

    private val a = Coordinate(1.0, 1.0)
    private val b = Coordinate(2.0, 2.0)
    private val c = Coordinate(3.0, 3.0)
    private val d = Coordinate(4.0, 4.0)

    private fun editorWith(points: List<Coordinate>): PathEditor {
        return PathEditor().apply { points.forEach { add(it) } }
    }

    @Test
    fun `adding a point selects it`() {
        val editor = editorWith(listOf(a, b))

        assertEquals(listOf(a, b), editor.points)
        assertEquals(1, editor.selectedIndex)
    }

    @Test
    fun `adding the last point again does nothing`() {
        val editor = editorWith(listOf(a, b))

        editor.add(b)

        assertEquals(listOf(a, b), editor.points)
    }

    @Test
    fun `adding the selected middle point again does nothing`() {
        val editor = editorWith(listOf(a, b, c))
        editor.select(1)

        editor.add(b)

        assertEquals(listOf(a, b, c), editor.points)
        assertFalse(editor.state.canRedo)
    }

    @Test
    fun `adding the selected first point again does nothing`() {
        val editor = editorWith(listOf(a, b, c))
        editor.select(0)

        editor.add(a)

        assertEquals(listOf(a, b, c), editor.points)
    }

    @Test
    fun `adding the next point again does nothing`() {
        val editor = editorWith(listOf(a, b, c))
        editor.select(1)

        editor.add(c)

        assertEquals(listOf(a, b, c), editor.points)
    }

    @Test
    fun `a path can return to an earlier point`() {
        val editor = editorWith(listOf(a, b, a))

        assertEquals(listOf(a, b, a), editor.points)
    }

    @Test
    fun `without a selection the new point goes at the end`() {
        val editor = editorWith(listOf(a, b, c))
        editor.select(null)

        editor.add(d)

        assertEquals(listOf(a, b, c, d), editor.points)
    }

    @Test
    fun `selecting the first point extends the start of the path`() {
        val editor = editorWith(listOf(a, b, c))
        editor.select(0)

        editor.add(d)

        assertEquals(listOf(d, a, b, c), editor.points)
        assertEquals(0, editor.selectedIndex)
    }

    @Test
    fun `selecting a middle point inserts after it`() {
        val editor = editorWith(listOf(a, b, c))
        editor.select(1)

        editor.add(d)

        assertEquals(listOf(a, b, d, c), editor.points)
        assertEquals(2, editor.selectedIndex)
    }

    @Test
    fun `a second point always goes after the first`() {
        val editor = editorWith(listOf(a))
        editor.select(0)

        editor.add(b)

        assertEquals(listOf(a, b), editor.points)
    }

    @Test
    fun `inserting a route selects its last point`() {
        val editor = editorWith(listOf(a, b, c))
        editor.select(1)
        val bend = Coordinate(3.0, 4.0)

        editor.addRoute(listOf(bend, d))

        assertEquals(listOf(a, b, bend, d, c), editor.points)
        assertEquals(3, editor.selectedIndex)
    }

    @Test
    fun `extending the start reverses the inserted route`() {
        val editor = editorWith(listOf(a, b))
        editor.select(0)

        editor.addRoute(listOf(c, d))

        assertEquals(listOf(d, c, a, b), editor.points)
        assertEquals(0, editor.selectedIndex)
    }

    @Test
    fun `a one-point route cannot duplicate the selected point`() {
        val editor = editorWith(listOf(a, b))

        editor.addRoute(listOf(b))

        assertEquals(listOf(a, b), editor.points)
    }

    @Test
    fun `an empty route preserves redo`() {
        val editor = editorWith(listOf(a, b))
        editor.undo()

        editor.addRoute(emptyList())

        assertEquals(listOf(a), editor.points)
        assertEquals(0, editor.selectedIndex)
        assertTrue(editor.state.canRedo)
    }

    @Test
    fun `moving a point selects its new location`() {
        val editor = editorWith(listOf(a, b, c))

        editor.startMove()
        editor.move(0, d)

        assertEquals(listOf(d, b, c), editor.points)
        assertEquals(0, editor.selectedIndex)
    }

    @Test
    fun `editing after undo clears redo`() {
        val editor = editorWith(listOf(a, b))
        editor.undo()

        editor.add(c)

        assertFalse(editor.state.canRedo)
    }

    @Test
    fun `undo and redo leave an empty editor unchanged`() {
        val editor = PathEditor()

        editor.undo()
        editor.redo()

        assertTrue(editor.points.isEmpty())
        assertFalse(editor.state.canUndo)
        assertFalse(editor.state.canRedo)
    }

    @Test
    fun `selecting a point preserves redo`() {
        val editor = editorWith(listOf(a, b))
        editor.undo()

        editor.select(0)

        assertTrue(editor.state.canRedo)
    }

    @Test
    fun `clearing removes the path, selection and edit history`() {
        val editor = editorWith(listOf(a, b))
        editor.undo()

        editor.clear()

        assertTrue(editor.points.isEmpty())
        assertNull(editor.selectedIndex)
        assertEquals(PathEditState(canUndo = false, canRedo = false, hasSelection = false), editor.state)
    }
}
