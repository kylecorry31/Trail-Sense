package com.kylecorry.trail_sense.tools.paths.domain

import com.kylecorry.lynx.anyBoolean
import com.kylecorry.lynx.anyInt
import com.kylecorry.lynx.anyValue
import com.kylecorry.lynx.checkThat
import com.kylecorry.lynx.value
import com.kylecorry.sol.units.Coordinate
import org.junit.jupiter.api.Test

/**
 * Editing a planned hike. Generates sessions mixing single points, routed sections and drags.
 */
class PathEditorPropertyTest {

    private data class Snapshot(val points: List<Coordinate>, val selection: Int?)

    private fun PathEditor.snapshot() = Snapshot(points.toList(), selectedIndex)

    private sealed interface Edit {
        val selection: Int?

        data class Insert(override val selection: Int?, val route: List<Coordinate>) : Edit
        data class Drag(override val selection: Int, val positions: List<Coordinate>) : Edit
    }

    // A unique latitude per edit prevents accidental duplicates. A drag updates one point three times.
    private fun anyEditSession() = anyValue {
        var pointCount = 0
        List(anyInt(5, 24).value) { step ->
            fun positions(count: Int) = List(count) { Coordinate(step.toDouble(), it.toDouble()) }

            val selection = if (pointCount == 0) null else anyInt(0, pointCount - 1).value
            if (selection != null && anyBoolean().value) {
                Edit.Drag(selection, positions(3))
            } else {
                val route = positions(anyInt(1, 4).value)
                pointCount += route.size
                Edit.Insert(selection, route)
            }
        }
    }

    private fun PathEditor.applyEdit(edit: Edit) {
        when (edit) {
            is Edit.Insert -> {
                if (edit.route.size == 1) add(edit.route.single()) else addRoute(edit.route)
            }
            is Edit.Drag -> {
                startMove()
                edit.positions.forEach { move(edit.selection, it) }
            }
        }
    }

    // Selection changes belong to the next edit and do not create their own undo step.
    private fun PathEditor.playSession(edits: List<Edit>): List<Snapshot> {
        return edits.map { edit ->
            select(edit.selection)
            val before = snapshot()
            applyEdit(edit)
            before
        }
    }

    @Test
    fun `one undo per edit restores each previous path and selection`() {
        checkThat(anyEditSession()).satisfies { edits ->
            val editor = PathEditor()
            val beforeEdits = editor.playSession(edits)

            val afterUndo = List(edits.size) {
                editor.undo()
                editor.snapshot()
            }

            afterUndo == beforeEdits.reversed() && !editor.state.canUndo
        }
    }

    @Test
    fun `redo retraces the paths and selections seen during undo`() {
        checkThat(anyEditSession()).satisfies { edits ->
            val editor = PathEditor()
            editor.playSession(edits)

            val beforeUndo = List(edits.size) {
                val before = editor.snapshot()
                editor.undo()
                before
            }
            val afterRedo = List(edits.size) {
                editor.redo()
                editor.snapshot()
            }

            afterRedo == beforeUndo.reversed() && !editor.state.canRedo
        }
    }
}
