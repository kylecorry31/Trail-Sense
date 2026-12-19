package com.kylecorry.trail_sense.shared.dem

import android.graphics.Bitmap
import android.util.Size
import com.kylecorry.andromeda.bitmaps.FloatBitmap
import com.kylecorry.andromeda.bitmaps.operations.applyOperations
import com.kylecorry.andromeda.core.cache.DependencyRegistry
import com.kylecorry.andromeda.core.cache.GeospatialCache
import com.kylecorry.luna.concurrency.onDefault
import com.kylecorry.luna.concurrency.onIO
import com.kylecorry.andromeda.core.tryOrDefault
import com.kylecorry.luna.cache.MemoryLRUCache
import com.kylecorry.sol.math.interpolation.Interpolation
import com.kylecorry.sol.science.geology.CoordinateBounds
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.sol.units.Distance
import com.kylecorry.trail_sense.main.persistence.AppDatabase
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.shared.andromeda_temp.ByteRangeReader
import com.kylecorry.trail_sense.shared.andromeda_temp.ResampleTile
import com.kylecorry.trail_sense.shared.data.AssetByteRangeReader
import com.kylecorry.trail_sense.shared.data.AssetInputStreamable
import com.kylecorry.trail_sense.shared.data.BlockCachedDataImageReader
import com.kylecorry.trail_sense.shared.data.EncodedDataImageReader
import com.kylecorry.trail_sense.shared.data.GeographicImageSource
import com.kylecorry.trail_sense.shared.data.LocalInputStreamable
import com.kylecorry.trail_sense.shared.data.SingleImageReader
import com.kylecorry.trail_sense.shared.io.FileSubsystem
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException
import kotlin.math.max
import kotlin.math.min

fun interface ElevationColorizer {
    operator fun invoke(x: Int, y: Int, getElevation: ElevationSampler): Int
}

fun interface SlopeColorizer {
    operator fun invoke(dx: Float, dy: Float): Int
}

object DEM {

    private class ElevationBitmap(
        val data: FloatBitmap,
        val latitudes: DoubleArray,
        val longitudes: DoubleArray,
        val hasWaterMask: Boolean = false
    ) {
        private var gradients: TerrainGradients? = null

        @Synchronized
        fun gradients(cellSizeX: Double, cellSizeY: Double, distance: Int): TerrainGradients {
            val existing = gradients
            if (existing != null && existing.matches(cellSizeX, cellSizeY, distance)) return existing
            return TerrainGradients(data, cellSizeX, cellSizeY, distance).also { gradients = it }
        }
    }

    private const val PEAKS_PATH = "dem/peaks.tsgeo"
    private const val CACHE_DISTANCE = 10f
    private const val TILE_PADDING = 2
    private const val CACHE_SIZE = 500
    private const val BLOCK_CACHE_SIZE = 6
    private var cache =
        GeospatialCache<DEMElevation>(Distance.meters(CACHE_DISTANCE), size = CACHE_SIZE)
    private var pixelCache = MemoryLRUCache<String, ElevationBitmap>(1)
    private var tileCache = MemoryLRUCache<String, ElevationBitmap>(16)
    private var blockCache = createBlockCache()
    private var cachedSources: List<GeographicImageSource>? = null
    private var cachedHasWaterMask: Boolean = false
    private var cachedPeaks: PeakOverlay? = null
    private var hasLoadedPeaks = false
    private var cachedIsExternal: Boolean? = null
    private val sourcesLock = Mutex()

    suspend fun getElevation(location: Coordinate): DEMElevation = onDefault {
        cache.getOrPut(location) {
            val allSources = getSources()
            val source = allSources.firstOrNull { it.contains(location) }
                ?: return@getOrPut DEMElevation(0f, null, hasData = false)
            val hasWaterMask = cachedHasWaterMask
            val neighbors = getNeighborSources(source, allSources)
            onIO {
                tryOrDefault(DEMElevation(0f, null, hasData = false)) {
                    val data = source.read(location, neighbors)
                    val elevation = addPeaks(data[0], location)
                    if (hasWaterMask) {
                        val waterType = toElevationType(data.getOrElse(1) { 0f })
                        DEMElevation(elevation, waterType)
                    } else {
                        DEMElevation(elevation, null)
                    }
                }
            }
        }
    }

    private suspend fun getElevations(
        bounds: CoordinateBounds,
        resolution: Double,
        isTile: Boolean = false,
        expandBy: Int = 1
    ): ElevationBitmap = onDefault {
        val latitudes = Interpolation.getMultiplesBetween(
            bounds.south - resolution * expandBy,
            bounds.north + resolution * expandBy,
            resolution
        )

        val longitudes = Interpolation.getMultiplesBetween(
            bounds.west - resolution * expandBy,
            (if (bounds.west < bounds.east) bounds.east else bounds.east + 360) + resolution * expandBy,
            resolution
        )

        val cache = if (isTile) {
            tileCache
        } else {
            pixelCache
        }

        cache.getOrPut(getGridKey(latitudes, longitudes, resolution)) {
            val width = longitudes.size
            val height = latitudes.size

            val allSources = getSources()

            // WHY: Tile borders don't fully populate unless the bounds are expanded
            val expandedBounds = bounds.grow(0.1f)
            val sources = allSources.filter {
                it.bounds.intersects(expandedBounds)
            }

            val hasWaterMask = cachedHasWaterMask
            val channels = if (hasWaterMask) 2 else 1
            val output = FloatBitmap(width, height, channels)

            for (i in longitudes.indices) {
                longitudes[i] = Coordinate.toLongitude(longitudes[i])
            }

            for (source in sources) {
                source.read(latitudes, longitudes, output) { getNeighborSources(source, allSources) }
            }

            cachedPeaks?.addTo(latitudes, longitudes, output.data, channels)

            ElevationBitmap(output, latitudes, longitudes, hasWaterMask)
        }
    }


    suspend fun getContourLines(
        bounds: CoordinateBounds,
        interval: Float,
        resolution: Double,
    ): List<Contour> = onDefault {
        val elevations = getElevations(bounds, resolution)
        val data = elevations.data

        var minElevation = Float.POSITIVE_INFINITY
        var maxElevation = Float.NEGATIVE_INFINITY
        for (i in data.data.indices step data.channels) {
            minElevation = min(minElevation, data.data[i])
            maxElevation = max(maxElevation, data.data[i])
        }

        if (minElevation > maxElevation) {
            return@onDefault emptyList()
        }

        val tracer = ContourTracer(data)
        Interpolation.getMultiplesBetween(minElevation, maxElevation, interval).map { threshold ->
            Contour(threshold, tracer.trace(threshold).map { getCoordinates(it, elevations) })
        }
    }

    private fun getCoordinates(line: FloatArray, elevations: ElevationBitmap): List<Coordinate> {
        return List(line.size / 2) {
            val x = line[it * 2]
            val y = line[it * 2 + 1]
            val column = x.toInt()
            val row = y.toInt()
            val nextColumn = min(column + 1, elevations.longitudes.lastIndex)
            val nextRow = min(row + 1, elevations.latitudes.lastIndex)
            val longitude = elevations.longitudes[column]
            val longitudeDelta = Coordinate.toLongitude(elevations.longitudes[nextColumn] - longitude)
            Coordinate(
                Interpolation.lerp((y - row).toDouble(), elevations.latitudes[row], elevations.latitudes[nextRow]),
                Coordinate.toLongitude(longitude + longitudeDelta * (x - column))
            )
        }
    }

    suspend fun getSlopeImage(
        bounds: CoordinateBounds,
        grid: SlopeGrid,
        size: Size,
        waterColor: Int,
        adjuster: SlopeColorizer
    ): Bitmap = onDefault {
        val distance = grid.neighborDistance
        val elevations = getElevations(bounds, grid.resolution, true, distance + TILE_PADDING)
        val gradients = elevations.gradients(getCellSizeX(grid.resolution, bounds), getCellSizeY(grid.resolution), distance)
        render(elevations, bounds, grid.resolution, size, distance, waterColor, waterColor) { x, y, _ ->
            gradients.sample(x, y) { dx, dy -> adjuster(dx, dy) }
        }
    }

    suspend fun getElevationImage(
        bounds: CoordinateBounds,
        resolution: Double,
        size: Size,
        neighborDistance: Int = 1,
        oceanColor: Int? = null,
        inlandWaterColor: Int? = null,
        adjuster: ElevationColorizer
    ): Bitmap = onDefault {
        val expandBy = neighborDistance
        val elevations = getElevations(bounds, resolution, true, expandBy + TILE_PADDING)
        render(elevations, bounds, resolution, size, expandBy, oceanColor, inlandWaterColor, adjuster)
    }

    private fun render(
        elevations: ElevationBitmap,
        bounds: CoordinateBounds,
        resolution: Double,
        size: Size,
        expandBy: Int,
        oceanColor: Int?,
        inlandWaterColor: Int?,
        adjuster: ElevationColorizer
    ): Bitmap {
        val width = elevations.data.width - expandBy * 2
        val height = elevations.data.height - expandBy * 2
        val pixels = IntArray(width * height)

        val data = elevations.data.data
        val channels = elevations.data.channels
        val stride = elevations.data.width * channels
        val getElevation = ElevationSampler(elevations.data, expandBy)
        for (y in expandBy until elevations.data.height - expandBy) {
            var index = (height - 1 - (y - expandBy)) * width
            for (x in expandBy until elevations.data.width - expandBy) {
                val waterType = if (elevations.hasWaterMask) {
                    toElevationType(data[y * stride + x * channels + 1])
                } else null
                pixels[index++] = when (waterType) {
                    DEMElevationType.Ocean if oceanColor != null -> oceanColor
                    DEMElevationType.InlandWater if inlandWaterColor != null -> inlandWaterColor
                    else -> adjuster(x, y, getElevation)
                }
            }
        }

        val bitmap = Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)

        val south = elevations.latitudes[expandBy] - resolution / 2.0
        val north = elevations.latitudes[elevations.data.height - expandBy - 1] + resolution / 2.0
        val west = elevations.longitudes[expandBy] - resolution / 2.0
        val east = elevations.longitudes[elevations.data.width - expandBy - 1] + resolution / 2.0

        val imageBounds = CoordinateBounds(north, east, south, west)

        return bitmap.applyOperations(ResampleTile(imageBounds, bounds, size))
    }

    private fun toElevationType(maskValue: Float): DEMElevationType {
        return when {
            maskValue < 64f -> DEMElevationType.Land
            maskValue < 192f -> DEMElevationType.InlandWater
            else -> DEMElevationType.Ocean
        }
    }

    private fun getNeighborSources(
        source: GeographicImageSource,
        sources: List<GeographicImageSource>
    ): List<GeographicImageSource> {
        val expandedBounds = source.bounds.grow(0.1f)
        val neighbors = sources.filter { it != source && it.bounds.intersects(expandedBounds) }
        return neighbors
    }

    private suspend fun getSources(): List<GeographicImageSource> = onIO {
        sourcesLock.withLock {
            val previousSources = cachedSources
            if (previousSources != null && cachedIsExternal == isExternalModel()) {
                if (!hasLoadedPeaks) {
                    loadPeaks(isExternalModel())
                    // WHY: Elevations cached before the peaks could be read are missing them
                    if (cachedPeaks != null) {
                        clearElevationCaches()
                    }
                }
                return@onIO previousSources
            }

            DEMRepo.getInstance().clean()
            val isExternal = isExternalModel()
            val tiles = if (isExternal) {
                val database = DependencyRegistry.get<AppDatabase>().digitalElevationModelDao()
                database.getAll()
            } else {
                BuiltInDem.getTiles()
            }

            val hasWaterMask = tiles.any { it.hasWaterMask }
            val blocks = createBlockCache()
            val decodeLock = Mutex()
            val sources = tiles.map {
                val valuePixelOffset = 0.5f
                val decoder = when {
                    it.compressionMethod == "8-bit" && it.hasWaterMask ->
                        EncodedDataImageReader.scaledDecoderWithMask(it.a, it.b)

                    it.compressionMethod == "8-bit" ->
                        EncodedDataImageReader.scaledDecoder(it.a, it.b)

                    it.hasWaterMask ->
                        EncodedDataImageReader.split16BitDecoderWithMask(it.a, it.b)

                    else ->
                        EncodedDataImageReader.split16BitDecoder(it.a, it.b)
                }
                val maxChannels = if (it.hasWaterMask) 2 else 1
                GeographicImageSource(
                    BlockCachedDataImageReader(
                        EncodedDataImageReader(
                            SingleImageReader(
                                Size(it.width, it.height), if (!isExternal) {
                                    AssetInputStreamable(it.filename)
                                } else {
                                    LocalInputStreamable(it.filename)
                                }
                            ),
                            decoder = decoder,
                            maxChannels = maxChannels
                        ),
                        it.filename,
                        blocks,
                        decodeLock
                    ),
                    bounds = CoordinateBounds(
                        it.north,
                        it.east,
                        it.south,
                        it.west
                    ),
                    precision = 10,
                    valuePixelOffset = valuePixelOffset,
                    interpolationOrder = 2,
                )
            }
            blockCache = blocks
            cachedSources = sources
            loadPeaks(isExternal)
            cachedHasWaterMask = hasWaterMask
            cachedIsExternal = isExternal
            sources
        }
    }

    @Suppress("SwallowedException")
    private suspend fun loadPeaks(isExternal: Boolean) {
        cachedPeaks?.close()
        cachedPeaks = null
        hasLoadedPeaks = try {
            cachedPeaks = openPeaks(isExternal)
            true
        } catch (e: IOException) {
            false
        }
    }

    private suspend fun openPeaks(isExternal: Boolean): PeakOverlay? {
        if (!isExternal) {
            return PeakOverlay.open(AssetByteRangeReader(PEAKS_PATH))
        }
        val file = DependencyRegistry.get<FileSubsystem>().get(PEAKS_PATH)
        return if (file.exists()) PeakOverlay.open(ByteRangeReader.fromFile(file)) else null
    }

    private suspend fun addPeaks(elevation: Float, location: Coordinate): Float {
        return elevation + (cachedPeaks?.getOffset(location.latitude, location.longitude, elevation) ?: 0f)
    }

    fun invalidateCache() {
        clearElevationCaches()
        blockCache = createBlockCache()
        cachedSources = null
        cachedPeaks?.close()
        cachedPeaks = null
        hasLoadedPeaks = false
        cachedHasWaterMask = false
        cachedIsExternal = null
    }

    /**
     * Frees the elevations and summits read so far, which are read again when next needed.
     */
    suspend fun clearCaches() {
        clearElevationCaches()
        blockCache.clear()
        cachedPeaks?.clearCache()
    }

    private fun clearElevationCaches() {
        cache = GeospatialCache(Distance.meters(CACHE_DISTANCE), size = CACHE_SIZE)
        pixelCache = MemoryLRUCache(1)
        tileCache = MemoryLRUCache(16)
    }

    private fun createBlockCache(): MemoryLRUCache<BlockCachedDataImageReader.BlockKey, BlockCachedDataImageReader.Block> {
        return MemoryLRUCache(BLOCK_CACHE_SIZE)
    }

    fun isExternalModel(): Boolean {
        val prefs = DependencyRegistry.get<UserPreferences>()
        return prefs.altimeter.isDigitalElevationModelLoaded
    }

    private fun getGridKey(
        latitudes: DoubleArray,
        longitudes: DoubleArray,
        resolution: Double
    ): String {
        val minLatitude = latitudes.firstOrNull() ?: 0.0
        val maxLatitude = latitudes.lastOrNull() ?: 0.0
        val minLongitude = longitudes.firstOrNull() ?: 0.0
        val maxLongitude = longitudes.lastOrNull() ?: 0.0
        return "${minLatitude}_${maxLatitude}_${minLongitude}_${maxLongitude}_$resolution"
    }

    private const val BASE_RESOLUTION = 1 / 240.0
    const val IMAGE_MIN_ZOOM_LEVEL = 9
    const val IMAGE_MAX_ZOOM_LEVEL = 21
    private const val HIGH_RESOLUTION_MAX_ZOOM_LEVEL = 10
    private val ZOOM_TO_RESOLUTION = mapOf(
        9 to BASE_RESOLUTION * 4,
        10 to BASE_RESOLUTION * 2,
        11 to BASE_RESOLUTION,
        12 to BASE_RESOLUTION,
        13 to BASE_RESOLUTION,
        14 to BASE_RESOLUTION / 2,
        15 to BASE_RESOLUTION / 4,
        16 to BASE_RESOLUTION / 4,
        17 to BASE_RESOLUTION / 4,
        18 to BASE_RESOLUTION / 8,
        19 to BASE_RESOLUTION / 16,
        20 to BASE_RESOLUTION / 32,
        21 to BASE_RESOLUTION / 64
    )

    fun getImageResolution(zoomLevel: Int, highResolution: Boolean): Double? {
        val resolution = ZOOM_TO_RESOLUTION[zoomLevel] ?: return null
        return if (highResolution && zoomLevel <= HIGH_RESOLUTION_MAX_ZOOM_LEVEL) {
            resolution / 2
        } else {
            resolution
        }
    }

    const val SLOPE_RESOLUTION = BASE_RESOLUTION / 2
    val CONTOUR_ZOOM_TO_RESOLUTION = mapOf(
        11 to BASE_RESOLUTION,
        12 to BASE_RESOLUTION / 2,
        13 to BASE_RESOLUTION / 4,
        14 to BASE_RESOLUTION / 4,
        15 to BASE_RESOLUTION / 8,
        16 to BASE_RESOLUTION / 16,
        17 to BASE_RESOLUTION / 32,
        18 to BASE_RESOLUTION / 64,
        19 to BASE_RESOLUTION / 128
    )

}
