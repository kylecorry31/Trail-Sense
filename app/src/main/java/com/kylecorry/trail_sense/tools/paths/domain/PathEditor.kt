package com.kylecorry.trail_sense.tools.paths.domain

import com.kylecorry.sol.units.Coordinate

data class PathEditState(
    val canUndo: Boolean,
    val canRedo: Boolean,
    val hasSelection: Boolean
)

class PathEditor {

    private val _points = mutableListOf<PathPoint>()
    private val undoStack = ArrayDeque<Snapshot>()
    private val redoStack = ArrayDeque<Snapshot>()

    val points: List<PathPoint>
        get() = _points

    val coordinates: List<Coordinate>
        get() = _points.map { it.coordinate }

    var selectedIndex: Int? = null
        private set

    val state: PathEditState
        get() = PathEditState(
            undoStack.isNotEmpty(),
            redoStack.isNotEmpty(),
            selectedIndex != null
        )

    fun load(points: List<PathPoint>) {
        clear()
        _points.addAll(points)
    }

    fun add(location: Coordinate) {
        addRoute(listOf(location))
    }

    fun addRoute(route: List<Coordinate>) {
        val isPrepending = _points.size > 1 && selectedIndex == 0
        val index = if (isPrepending) 0 else (selectedIndex ?: _points.lastIndex) + 1
        val neighbors = listOfNotNull(_points.getOrNull(index - 1), _points.getOrNull(index))
        if (route.isEmpty() || route.singleOrNull() in neighbors.map { it.coordinate }) {
            return
        }

        recordUndo()
        val newPoints = route.map { PathPoint(0, 0, it) }
        _points.addAll(index, if (isPrepending) newPoints.asReversed() else newPoints)
        selectedIndex = if (isPrepending) 0 else index + route.lastIndex
    }

    fun startMove() {
        recordUndo()
    }

    fun move(index: Int, location: Coordinate) {
        _points[index] = _points[index].copy(coordinate = location, elevation = null)
        selectedIndex = index
    }

    fun select(index: Int?) {
        selectedIndex = index
    }

    fun undo() {
        val previous = undoStack.removeLastOrNull() ?: return
        redoStack.addLast(snapshot())
        restore(previous)
    }

    fun redo() {
        val next = redoStack.removeLastOrNull() ?: return
        undoStack.addLast(snapshot())
        restore(next)
    }

    fun clear() {
        _points.clear()
        undoStack.clear()
        redoStack.clear()
        selectedIndex = null
    }

    private fun recordUndo() {
        undoStack.addLast(snapshot())
        redoStack.clear()
    }

    private fun snapshot(): Snapshot {
        return Snapshot(_points.toList(), selectedIndex)
    }

    private fun restore(snapshot: Snapshot) {
        _points.clear()
        _points.addAll(snapshot.points)
        selectedIndex = snapshot.selectedIndex
    }

    private class Snapshot(val points: List<PathPoint>, val selectedIndex: Int?)
}
