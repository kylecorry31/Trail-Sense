package com.kylecorry.trail_sense.shared.io

import java.io.File
import java.io.IOException

internal class FileMoves(
    private val workspace: File,
    private val rename: (from: File, to: File) -> Boolean = { from, to -> from.renameTo(to) }
) : AutoCloseable {

    private var keepWorkspace = false

    inline fun commit(action: () -> Unit) {
        runCatching(action).onFailure { keepWorkspace = !rollback(it) }.getOrThrow()
    }

    override fun close() {
        if (!keepWorkspace) workspace.deleteRecursively()
    }

    private val moves = mutableListOf<Pair<File, File>>()

    fun install(source: File, target: File, previous: File, merge: Boolean = true) {
        if (merge && source.isDirectory && target.isDirectory) {
            val children = source.listFiles() ?: throw IOException("Cannot read $source")
            for (child in children) {
                install(child, File(target, child.name), previous)
            }
            return
        }
        if (target.exists()) move(target, File(previous, moves.size.toString()))
        move(source, target)
    }

    fun move(from: File, to: File) {
        if (!rename(from, to)) {
            throw IOException("Could not move ${from.path} to ${to.path}")
        }
        moves.add(from to to)
    }

    private fun rollback(failure: Throwable): Boolean {
        var restored = true
        for ((from, to) in moves.asReversed()) {
            if (!rename(to, from)) {
                failure.addSuppressed(IOException("Could not restore ${from.path} from ${to.path}"))
                restored = false
            }
        }
        return restored
    }
}
