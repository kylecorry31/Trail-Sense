package com.kylecorry.trail_sense.tools.offline_maps.infrastructure.trail_maps.mapsforge

import androidx.collection.LruCache
import com.kylecorry.trail_sense.shared.andromeda_temp.getOrPutUnlockedProducer
import com.kylecorry.trail_sense.shared.concurrency.StripedLock
import org.mapsforge.core.graphics.FontFamily
import org.mapsforge.core.graphics.FontStyle
import org.mapsforge.core.graphics.GraphicFactory
import org.mapsforge.core.graphics.Paint
import org.mapsforge.core.graphics.Style
import org.mapsforge.core.model.BoundingBox
import org.mapsforge.core.model.LatLong
import org.mapsforge.core.model.Tag
import org.mapsforge.core.model.Tile
import org.mapsforge.core.util.MercatorProjection
import org.mapsforge.map.datastore.MapDataStore
import org.mapsforge.map.datastore.MapReadResult
import org.mapsforge.map.datastore.Way
import org.mapsforge.map.model.DisplayModel
import org.mapsforge.map.rendertheme.RenderContext

class JoinedWayLabelMapReadResultModifier(
    private val graphicFactory: GraphicFactory,
    private val displayModel: DisplayModel,
    private val textScale: Float
) : MapReadResultModifier {

    private data class BlockKey(val blockX: Int, val blockY: Int, val zoomLevel: Byte)

    private class LabelLine(val way: Way, val bounds: BoundingBox)

    private val blocks = LruCache<BlockKey, List<LabelLine>>(MAX_BLOCKS)
    private val lock = StripedLock()

    override fun process(
        renderContext: RenderContext,
        mapReadResult: MapReadResult,
        mapDataStore: MapDataStore
    ) {
        val tile = renderContext.rendererJob.tile
        if (tile.zoomLevel < MIN_ZOOM) {
            return
        }

        val nearby = getNearbyTiles(tile)
        val nearbyBounds = Tile.getBoundingBox(nearby.first, nearby.second)
        val added = HashSet<Any>()

        for (key in getBlockKeys(nearby.first, nearby.second)) {
            for (line in getLines(key, tile, mapDataStore)) {
                if (line.bounds.intersects(nearbyBounds) && added.add(labelIdentityOf(line.way))) {
                    mapReadResult.ways.add(line.way)
                }
            }
        }
    }

    private fun identityOf(way: Way) =
        Triple(way.latLongs[0].first(), way.latLongs[0].last(), way.latLongs[0].size)

    private fun labelIdentityOf(way: Way) = identityOf(way) to way.tags

    private fun getNearbyTiles(tile: Tile): Pair<Tile, Tile> {
        val max = Tile.getMaxTileNumber(tile.zoomLevel)
        return Tile(
            (tile.tileX - 1).coerceAtLeast(0),
            (tile.tileY - 1).coerceAtLeast(0),
            tile.zoomLevel,
            tile.tileSize
        ) to Tile(
            (tile.tileX + 1).coerceAtMost(max),
            (tile.tileY + 1).coerceAtMost(max),
            tile.zoomLevel,
            tile.tileSize
        )
    }

    private fun getBlockKeys(upperLeft: Tile, lowerRight: Tile): List<BlockKey> {
        val keys = ArrayList<BlockKey>()
        for (x in upperLeft.tileX / BLOCK_SIZE..lowerRight.tileX / BLOCK_SIZE) {
            for (y in upperLeft.tileY / BLOCK_SIZE..lowerRight.tileY / BLOCK_SIZE) {
                keys.add(BlockKey(x, y, upperLeft.zoomLevel))
            }
        }
        return keys
    }

    private fun getLines(key: BlockKey, tile: Tile, mapDataStore: MapDataStore): List<LabelLine> {
        return blocks.getOrPutUnlockedProducer(key, lock) {
            val max = Tile.getMaxTileNumber(key.zoomLevel)
            val upperLeft = Tile(key.blockX * BLOCK_SIZE, key.blockY * BLOCK_SIZE, key.zoomLevel, tile.tileSize)
            val lowerRight = Tile(
                (key.blockX * BLOCK_SIZE + BLOCK_SIZE - 1).coerceAtMost(max),
                (key.blockY * BLOCK_SIZE + BLOCK_SIZE - 1).coerceAtMost(max),
                key.zoomLevel,
                tile.tileSize
            )
            val ways = mapDataStore.readNamedWays(upperLeft, lowerRight) { tag ->
                getLabelKind(tag)?.let { key.zoomLevel >= MIN_ZOOM_BY_KIND.getValue(it) } == true
            }?.ways ?: emptyList()
            val mapSize = MercatorProjection.getMapSize(key.zoomLevel, tile.tileSize)
            createLines(ways, key.zoomLevel, mapSize)
        }
    }

    private fun createLines(ways: List<Way>, zoomLevel: Byte, mapSize: Long): List<LabelLine> {
        val paints = HashMap<String, Paint>()
        return ways
            .mapNotNull { way -> getLabelKind(way)?.let { (kind, name) -> Triple(kind, name, way) } }
            .filter { (kind, _, _) -> zoomLevel >= MIN_ZOOM_BY_KIND.getValue(kind) }
            .filter { (_, _, way) -> way.latLongs.size == 1 && way.latLongs[0].size >= 2 && way.latLongs[0].first() != way.latLongs[0].last() }
            .distinctBy { (kind, name, way) -> Pair(kind to name, identityOf(way)) }
            .groupBy { (kind, name, _) -> kind to name }
            .flatMap { (group, members) ->
                val (kind, name) = group
                val textWidth = measure(paints, kind, name)
                val scale = displayModel.scaleFactor.toDouble()
                val lines = WayJoiner.join(members.map { it.third })
                    .filter { LabelPlacer.canFitLabel(it.points, textWidth, scale, mapSize) }
                lines.flatMap { line ->
                    val smoothed = WaySmoother.smooth(line.points.toTypedArray(), mapSize)
                    LabelPlacer.findLabelSegments(smoothed, textWidth, scale, mapSize).map { segment ->
                        val way = Way(
                            line.layer,
                            listOf(Tag("name", name), Tag(LABEL_PATH_KEY, kind)),
                            arrayOf(segment),
                            null
                        )
                        LabelLine(way, BoundingBox(segment.toList()))
                    }
                }
            }
    }

    private fun measure(paints: MutableMap<String, Paint>, kind: String, name: String): Double {
        val paint = paints.getOrPut(kind) {
            val font = LABEL_FONTS.getValue(kind)
            graphicFactory.createPaint().apply {
                setStyle(Style.FILL)
                setTypeface(FontFamily.DEFAULT, font.style)
                setTextSize(font.size * displayModel.scaleFactor * textScale)
            }
        }
        return paint.getTextWidth(name).toDouble()
    }

    private fun getLabelKind(way: Way): Pair<String, String>? {
        val name = way.tags.firstOrNull { it.key == "name" }?.value ?: return null
        val kind = way.tags.firstNotNullOfOrNull { getLabelKind(it) } ?: return null
        return kind to name
    }

    private fun getLabelKind(tag: Tag): String? {
        return when (tag.key) {
            "highway" -> HIGHWAY_KINDS[tag.value]
            "waterway" -> WATERWAY_KINDS[tag.value]
            else -> null
        }
    }

    companion object {
        const val LABEL_PATH_KEY = "trail_sense_path_label"
        private const val BLOCK_SIZE = 4
        private const val MAX_BLOCKS = 40
        private class LabelFont(val size: Float, val style: FontStyle)

        // WHY: Label sizes must match the font-size and font-style of the theme's path name rules or the labels will not fit their lines, and zoom levels must match too or labels are built that are never drawn
        private val MIN_ZOOM_BY_KIND = mapOf(
            "trail" to 14,
            "track" to 14,
            "stream" to 14,
            "river" to 12
        )
        private val MIN_ZOOM = MIN_ZOOM_BY_KIND.values.min()
        private val LABEL_FONTS = mapOf(
            "trail" to LabelFont(13f, FontStyle.BOLD),
            "track" to LabelFont(12f, FontStyle.BOLD),
            "stream" to LabelFont(13f, FontStyle.BOLD_ITALIC),
            "river" to LabelFont(15f, FontStyle.BOLD_ITALIC)
        )
        private val HIGHWAY_KINDS = mapOf(
            "path" to "trail",
            "footway" to "trail",
            "bridleway" to "trail",
            "steps" to "trail",
            "track" to "track",
            "byway" to "track"
        )
        private val WATERWAY_KINDS = mapOf(
            "river" to "river",
            "stream" to "stream",
            "canal" to "stream",
            "drain" to "stream"
        )
    }
}
