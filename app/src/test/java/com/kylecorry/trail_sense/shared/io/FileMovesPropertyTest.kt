package com.kylecorry.trail_sense.shared.io

import com.kylecorry.lynx.checkThat
import com.kylecorry.lynx.edgeCaseInt
import com.kylecorry.lynx.everySample
import org.junit.jupiter.api.Test
import java.io.File
import java.nio.file.Files
import kotlin.random.Random

/**
 * Moving the files of a backup into the app's folder while restoring, and putting the old files back
 * if that fails.
 * Generated: folder trees for the app and the backup, which share names so that files and folders
 * collide, and which moves fail.
 */
class FileMovesPropertyTest {

    private sealed interface Node
    private data class TextFile(val contents: String) : Node
    private data class Folder(val children: Map<String, Node>) : Node

    /**
     * @param merge false replaces a top level folder instead of merging into it, as is done for settings
     * @param failingMoves which moves fail, counted from 0 and including the moves which undo others
     */
    private data class Case(val app: Folder, val backup: Folder, val merge: Boolean, val failingMoves: Set<Int>)

    // Only three names, so the app and backup often have the same ones
    private fun Random.folder(owner: String, depth: Int): Folder {
        val names = listOf("a", "b", "c").filter { nextBoolean() }
        return Folder(names.associateWith { node("$owner/$it", depth) })
    }

    // The contents are the original location, so every file is different
    private fun Random.node(path: String, depth: Int): Node {
        return if (depth < 3 && nextBoolean()) folder(path, depth + 1) else TextFile(path)
    }

    private fun Random.case(failures: Int) = Case(
        folder("app", depth = 1),
        folder("backup", depth = 1),
        merge = nextBoolean(),
        // Few moves are needed, so low numbers are the ones which happen
        failingMoves = List(failures) { edgeCaseInt(0..8) }.toSet()
    )

    private fun write(node: Node, file: File) {
        when (node) {
            is TextFile -> file.writeText(node.contents)
            is Folder -> {
                file.mkdirs()
                node.children.forEach { (name, child) -> write(child, File(file, name)) }
            }
        }
    }

    private fun read(file: File): Node {
        return if (file.isDirectory) {
            Folder(file.listFiles().orEmpty().associate { it.name to read(it) })
        } else {
            TextFile(file.readText())
        }
    }

    private fun contentsOfFiles(node: Node): List<String> {
        return when (node) {
            is TextFile -> listOf(node.contents)
            is Folder -> node.children.values.flatMap { contentsOfFiles(it) }
        }
    }

    /** What a restore should produce: the backup laid over the app's files */
    private fun overlay(app: Folder, backup: Folder, merge: Boolean): Folder {
        val restored = backup.children.mapValues { (name, new) ->
            val old = app.children[name]
            if (merge && old is Folder && new is Folder) overlay(old, new, merge = true) else new
        }
        return Folder(app.children + restored)
    }

    private class Restore(val isSuccessful: Boolean, val app: Folder, val everythingLeft: Node)

    /** Restores the backup on disk the same way the backup service does */
    private fun restore(case: Case): Restore {
        val directory = Files.createTempDirectory("file-moves").toFile()
        try {
            val app = File(directory, "app")
            val workspace = File(directory, "workspace")
            val staged = File(workspace, "staged")
            val previous = File(workspace, "previous")
            write(case.app, app)
            write(case.backup, staged)
            previous.mkdirs()

            var move = 0
            val result = runCatching {
                FileMoves(workspace) { from, to ->
                    move++ !in case.failingMoves && from.renameTo(to)
                }.use { moves ->
                    moves.commit {
                        staged.listFiles().orEmpty().forEach {
                            moves.install(it, File(app, it.name), previous, case.merge)
                        }
                    }
                }
            }
            return Restore(result.isSuccess, read(app) as Folder, read(directory))
        } finally {
            directory.deleteRecursively()
        }
    }

    @Test
    fun `a successful restore adds the backup and keeps the files it does not replace`() {
        checkThat(everySample { case(failures = 0) }).satisfies { case ->
            val restore = restore(case)
            restore.isSuccessful && restore.app == overlay(case.app, case.backup, case.merge)
        }
    }

    // Only one move fails here, so everything can be put back
    @Test
    fun `a failed restore leaves every file as it was`() {
        checkThat(everySample { case(failures = 1) }).satisfies { case ->
            val restore = restore(case)
            restore.isSuccessful || restore.app == case.app
        }
    }

    // With several failures the old files may not all be back in place, but they must be kept somewhere
    @Test
    fun `a failed restore never deletes a file, even if putting files back also fails`() {
        checkThat(everySample { case(failures = 4) }).satisfies { case ->
            val restore = restore(case)
            restore.isSuccessful || contentsOfFiles(restore.everythingLeft).containsAll(contentsOfFiles(case.app))
        }
    }
}
