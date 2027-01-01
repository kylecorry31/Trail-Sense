package com.kylecorry.trail_sense.shared.dem

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.room.withTransaction
import com.kylecorry.andromeda.core.cache.DependencyRegistry
import com.kylecorry.andromeda.files.ZipUtils
import com.kylecorry.andromeda.json.JsonConvert
import com.kylecorry.luna.concurrency.onIO
import com.kylecorry.trail_sense.main.persistence.AppDatabase
import com.kylecorry.trail_sense.shared.ProguardIgnore
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.shared.io.FileMoves
import com.kylecorry.trail_sense.shared.io.FileSubsystem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException


class DigitalElevationModelFile(
    val filename: String,
    val width: Int,
    val height: Int,
    val a: Double,
    val b: Double,
    val longitude_start: Double,
    val longitude_end: Double,
    val latitude_start: Double,
    val latitude_end: Double,
) : ProguardIgnore

class DigitalElevationModelIndex(
    val resolution_arc_seconds: Int,
    val compression_method: String,
    val version: String?,
    val files: List<DigitalElevationModelFile>,
    val has_water_mask: Boolean? = null
) : ProguardIgnore

class CompressedDigitalElevationModelIndex(
    val r: Int,
    val c: String,
    val v: String?,
    val w: Int,
    val h: Int,
    val f: List<List<Number>>,
    val wm: Boolean? = null
) : ProguardIgnore {
    fun toDigitalElevationModelIndex(): DigitalElevationModelIndex {
        return DigitalElevationModelIndex(
            r,
            c,
            v,
            f.map {
                DigitalElevationModelFile(
                    "${it[0].toInt()}.webp",
                    if (it.size > 7) it[7].toInt() else w,
                    if (it.size > 7) it[8].toInt() else h,
                    it[1].toDouble(),
                    it[2].toDouble(),
                    it[4].toDouble(),
                    it[6].toDouble(),
                    it[3].toDouble(),
                    it[5].toDouble()
                )
            },
            wm
        )
    }
}

class DigitalElevationModelLoader {

    fun load(source: Uri): Flow<Float> = flow {
        val files = DependencyRegistry.get<FileSubsystem>()
        val database = DependencyRegistry.get<AppDatabase>()
        val dao = database.digitalElevationModelDao()
        val prefs = DependencyRegistry.get<UserPreferences>()
        val fileCount = files.stream(source)?.use {
            ZipUtils.list(it, MAX_ZIP_FILE_COUNT).size
        } ?: throw IOException("Could not open elevation model")

        val installed = files.getDirectory("dem")
        val workspace = getImportWorkspace().apply { deleteRecursively() }
        val staged = File(workspace, "staged")
        if (!staged.mkdirs()) throw IOException("Cannot stage elevation model")
        val previous = File(workspace, "previous")
        FileMoves(workspace).use { moves ->
            var count = 0
            val stream = files.stream(source) ?: throw IOException("Could not open elevation model")
            stream.use {
                ZipUtils.unzip(it, staged, MAX_ZIP_FILE_COUNT) {
                    count++
                    emit(0.9f * (count / fileCount.coerceAtLeast(1).toFloat()).coerceAtMost(1f))
                }
            }

            val indexFile = File(staged, "index.json")
            require(indexFile.isFile) { "The elevation model must contain a root index.json." }
            val tiles = getTilesFromIndex(indexFile.readText())
            require(tiles.isNotEmpty()) { "The elevation model contains no tiles." }
            tiles.forEach { validateTile(staged, it) }

            File(staged, "version.txt").writeText(tiles.first().version)
            if (!indexFile.delete()) throw IOException("Could not remove the staged DEM index")

            DEMRepo.lock.withLock {
                withContext(NonCancellable) {
                    moves.commit {
                        if (installed.exists()) moves.move(installed, previous)
                        moves.move(staged, installed)
                        database.withTransaction {
                            dao.deleteAll()
                            dao.upsert(tiles)
                        }
                    }

                    prefs.altimeter.isDigitalElevationModelLoaded = true
                    DEM.invalidateCache()
                }
            }

        }

        emit(1f)
    }.flowOn(Dispatchers.IO)

    private fun getImportWorkspace(): File {
        return File(DependencyRegistry.get<Context>().cacheDir, "dem-import")
    }

    private fun validateTile(staged: File, tile: DigitalElevationModelEntity) {
        val file = File(staged, tile.filename.removePrefix("dem/")).canonicalFile
        require(file.path.startsWith(staged.canonicalPath + File.separator) && file.isFile) {
            "Missing elevation tile ${tile.filename}"
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        require(tile.width > 0 && tile.height > 0 &&
                tile.width == bounds.outWidth && tile.height == bounds.outHeight &&
                tile.resolution > 0 && tile.a.isFinite() && tile.b.isFinite() &&
                tile.north in -90.0..90.0 && tile.south in -90.0..90.0 &&
                tile.east in -180.0..180.0 && tile.west in -180.0..180.0
        ) {
            "Invalid elevation tile ${tile.filename}"
        }
    }

    suspend fun clear() = onIO {
        val prefs = DependencyRegistry.get<UserPreferences>()
        val files = DependencyRegistry.get<FileSubsystem>()
        val database = DependencyRegistry.get<AppDatabase>().digitalElevationModelDao()

        DEMRepo.lock.withLock {
            files.getDirectory("dem", create = true).deleteRecursively()
            getImportWorkspace().deleteRecursively()
            database.deleteAll()
            prefs.altimeter.isDigitalElevationModelLoaded = false
            DEM.invalidateCache()
        }
    }

    companion object {
        private const val MAX_ZIP_FILE_COUNT = 1000


        fun getTilesFromIndex(
            indexText: String,
            isCompressed: Boolean = false
        ): List<DigitalElevationModelEntity> {
            val parsed = if (isCompressed) {
                JsonConvert.fromJson<CompressedDigitalElevationModelIndex>(indexText)
                    ?.toDigitalElevationModelIndex()
                    ?: throw IllegalArgumentException("The provided zip file does not contain a valid compressed DEM index.json file.")
            } else {
                JsonConvert.fromJson<DigitalElevationModelIndex>(indexText)
                    ?: throw IllegalArgumentException("The provided zip file does not contain a valid DEM index.json file.")
            }
            return parsed.files.map {
                DigitalElevationModelEntity(
                    parsed.resolution_arc_seconds,
                    parsed.compression_method,
                    parsed.version ?: "",
                    "dem/${it.filename}",
                    it.width,
                    it.height,
                    it.a,
                    it.b,
                    it.latitude_start,
                    it.latitude_end,
                    it.longitude_end,
                    it.longitude_start,
                    parsed.has_water_mask ?: false
                )
            }
        }

    }

}
