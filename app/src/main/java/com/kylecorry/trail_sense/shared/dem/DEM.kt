package com.kylecorry.trail_sense.shared.dem

import android.graphics.Bitmap
import android.util.Size
import com.kylecorry.andromeda.bitmaps.FloatBitmap
import com.kylecorry.andromeda.bitmaps.operations.Convert
import com.kylecorry.andromeda.bitmaps.operations.CropTile
import com.kylecorry.andromeda.bitmaps.operations.applyOperations
import com.kylecorry.andromeda.bitmaps.operations.set
import com.kylecorry.andromeda.core.cache.DependencyRegistry
import com.kylecorry.andromeda.core.cache.GeospatialCache
import com.kylecorry.luna.concurrency.onDefault
import com.kylecorry.luna.concurrency.onIO
import com.kylecorry.andromeda.core.tryOrDefault
import com.kylecorry.luna.cache.MemoryLRUCache
import com.kylecorry.luna.concurrency.Parallel
import com.kylecorry.sol.math.geometry.Geometry
import com.kylecorry.sol.math.interpolation.Interpolation
import com.kylecorry.sol.science.geology.CoordinateBounds
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.sol.units.Distance
import com.kylecorry.trail_sense.main.persistence.AppDatabase
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.shared.andromeda_temp.ByteRangeReader
import com.kylecorry.trail_sense.shared.data.AssetByteRangeReader
import com.kylecorry.trail_sense.shared.data.AssetInputStreamable
import com.kylecorry.trail_sense.shared.data.BlockCachedDataImageReader
import com.kylecorry.trail_sense.shared.data.EncodedDataImageReader
import com.kylecorry.trail_sense.shared.data.GeographicImageSource
import com.kylecorry.trail_sense.shared.data.LocalInputStreamable
import com.kylecorry.trail_sense.shared.data.SingleImageReader
import com.kylecorry.trail_sense.shared.extensions.ThreadParallelExecutor
import com.kylecorry.trail_sense.shared.io.FileSubsystem
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.IOException

object DEM {

    private class ElevationBitmap(
        val data: FloatBitmap,
        val latitudes: DoubleArray,
        val longitudes: DoubleArray,
        val hasWaterMask: Boolean = false
    )

    private const val PEAKS_PATH = "dem/peaks.tsgeo"
    private const val CACHE_DISTANCE = 10f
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

            for (i in sources.indices) {
                val neighbors = getNeighborSources(sources[i], allSources)
                sources[i].read(latitudes, longitudes, output, neighbors)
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

        var minElevation = Float.MAX_VALUE
        var maxElevation = Float.MIN_VALUE

        val grid = ArrayList<List<Pair<Coordinate, Float>>>(elevations.latitudes.size)
        for (y in elevations.latitudes.indices) {
            val row = ArrayList<Pair<Coordinate, Float>>(elevations.longitudes.size)
            val lat = elevations.latitudes[y]
            for (x in elevations.longitudes.indices) {
                val lon = Coordinate.toLongitude(elevations.longitudes[x])
                val value = elevations.data.get(x, y, 0)

                if (value < minElevation) {
                    minElevation = value
                }
                if (value > maxElevation) {
                    maxElevation = value
                }

                row.add(Coordinate(lat, lon) to value)
            }
            grid.add(row)
        }

        val thresholds = Interpolation.getMultiplesBetween(
            minElevation,
            maxElevation,
            interval
        ).toList()

        Parallel.map(thresholds) { threshold ->
            val segments = Interpolation.getIsoline(
                grid,
                threshold,
                executor = ThreadParallelExecutor(),
                interpolator = ::lerpCoordinate
            )

            Contour(
                threshold,
                Geometry.getConnectedLines(segments.map { it.start to it.end })
            )
        }
    }

    suspend fun getElevationImage(
        bounds: CoordinateBounds,
        resolution: Double,
        size: Size,
        config: Bitmap.Config = Bitmap.Config.RGB_565,
        padding: Int = 0,
        oceanColor: Int? = null,
        inlandWaterColor: Int? = null,
        adjuster: (x: Int, y: Int, getElevation: (x: Int, y: Int) -> Float) -> Int
    ): Bitmap = onDefault {
        val expandBy = 1
        val elevations = getElevations(bounds, resolution, true, expandBy + padding)
        val width = elevations.data.width - expandBy * 2
        val height = elevations.data.height - expandBy * 2
        val pixels = IntArray(width * height)

        val getElevation = { x: Int, y: Int ->
            elevations.data.get(x, y, 0)
        }

        val getElevationType = { x: Int, y: Int ->
            if (!elevations.hasWaterMask) {
                null
            } else {
                toElevationType(elevations.data.get(x, y, 1))
            }
        }

        for (y in expandBy until elevations.data.height - expandBy) {
            for (x in expandBy until elevations.data.width - expandBy) {
                val waterType = getElevationType(x, y)
                val color = when (waterType) {
                    DEMElevationType.Ocean if oceanColor != null -> oceanColor
                    DEMElevationType.InlandWater if inlandWaterColor != null -> inlandWaterColor
                    else -> adjuster(x, y, getElevation)
                }
                pixels.set(
                    x - expandBy,
                    height - 1 - (y - expandBy),
                    width,
                    color
                )
            }
        }

        val bitmap = Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)

        val south = elevations.latitudes[expandBy] - resolution / 2.0
        val north = elevations.latitudes[elevations.data.height - expandBy - 1] + resolution / 2.0
        val west = elevations.longitudes[expandBy] - resolution / 2.0
        val east = elevations.longitudes[elevations.data.width - expandBy - 1] + resolution / 2.0

        val imageBounds = CoordinateBounds(north, east, south, west)

        bitmap.applyOperations(
            CropTile(imageBounds, bounds, size),
            Convert(config)
        )
    }

    private fun toElevationType(maskValue: Float): DEMElevationType {
        return when {
            maskValue < 64f -> DEMElevationType.Land
            maskValue < 192f -> DEMElevationType.InlandWater
            else -> DEMElevationType.Ocean
        }
    }

    private fun lerpCoordinate(percent: Float, a: Coordinate, b: Coordinate): Coordinate {
        val longitudeDelta = Coordinate.toLongitude(b.longitude - a.longitude)
        return Coordinate(
            Interpolation.lerp(percent.toDouble(), a.latitude, b.latitude),
            Coordinate.toLongitude(a.longitude + longitudeDelta * percent)
        )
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
            DEMRepo.getInstance().clean()
            val isExternal = isExternalModel()
            val previousSources = cachedSources
            if (previousSources != null && cachedIsExternal == isExternal) {
                if (!hasLoadedPeaks) {
                    loadPeaks(isExternal)
                    // WHY: Elevations cached before the peaks could be read are missing them
                    if (cachedPeaks != null) {
                        clearElevationCaches()
                    }
                }
                return@onIO previousSources
            }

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
    const val IMAGE_MIN_ZOOM_LEVEL = 10
    const val IMAGE_MAX_ZOOM_LEVEL = 21
    val HIGH_RESOLUTION_ZOOM_TO_RESOLUTION = mapOf(
        10 to BASE_RESOLUTION * 2,
        11 to BASE_RESOLUTION,
        12 to BASE_RESOLUTION,
        13 to BASE_RESOLUTION / 2,
        14 to BASE_RESOLUTION / 2,
        15 to BASE_RESOLUTION / 4,
        16 to BASE_RESOLUTION / 4,
        17 to BASE_RESOLUTION / 4,
        18 to BASE_RESOLUTION / 8,
        19 to BASE_RESOLUTION / 16,
        20 to BASE_RESOLUTION / 32,
        21 to BASE_RESOLUTION / 64
    )
    val LOW_RESOLUTION_ZOOM_TO_RESOLUTION = mapOf(
        10 to BASE_RESOLUTION * 8,
        11 to BASE_RESOLUTION * 4,
        12 to BASE_RESOLUTION * 2,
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

}
