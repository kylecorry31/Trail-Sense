package com.kylecorry.trail_sense.tools.offline_maps.ui.photo_maps

import android.content.Context
import android.graphics.Color
import android.os.Bundle
import androidx.core.graphics.toRectF
import com.kylecorry.andromeda.canvas.ICanvasDrawer
import com.kylecorry.andromeda.core.units.PixelCoordinate
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.shared.map_layers.ui.layers.IAsyncLayer
import com.kylecorry.trail_sense.shared.map_layers.ui.layers.IDraggableLayer
import com.kylecorry.trail_sense.shared.map_layers.ui.layers.IMapView
import com.kylecorry.trail_sense.shared.map_layers.ui.layers.toCoordinate
import com.kylecorry.trail_sense.shared.map_layers.ui.layers.toPixel
import com.kylecorry.trail_sense.tools.beacons.domain.BeaconIcon
import com.kylecorry.trail_sense.shared.bitmap.DrawerBitmapLoader
import com.kylecorry.trail_sense.shared.map_layers.ui.layers.geojson.markers.BitmapMapMarker
import com.kylecorry.trail_sense.shared.map_layers.ui.layers.geojson.markers.CircleMapMarker
import com.kylecorry.trail_sense.shared.map_layers.ui.layers.geojson.markers.MapMarker
import com.kylecorry.trail_sense.tools.paths.domain.PathEditState
import com.kylecorry.trail_sense.tools.paths.domain.PathEditor
import com.kylecorry.trail_sense.tools.paths.domain.PathPoint
import kotlin.math.hypot

class MapDistanceLayer : IAsyncLayer, IDraggableLayer {

    var onPathChanged: (points: List<Coordinate>) -> Unit = {}

    var onPathDragged: (points: List<Coordinate>) -> Unit = {}

    var onEditStateChanged: (state: PathEditState) -> Unit = {}

    var onRouteRequested: ((start: Coordinate?, destination: Coordinate) -> Unit)? = null

    private val editor = PathEditor()
    private var updateListener: (() -> Unit)? = null
    private var drag: Drag? = null
    private var bitmapLoader: DrawerBitmapLoader? = null

    val editState: PathEditState
        get() = editor.state

    override val isMagnifierVisible: Boolean
        get() = drag?.hasMoved == true

    var isEnabled = true
        set(value) {
            field = value
            clear()
        }

    fun add(location: Coordinate) {
        editor.add(location)
        commit()
    }

    fun addRoute(start: Coordinate?, route: List<Coordinate>) {
        val isOutdated = onRouteRequested == null || drag != null || start != getRouteStart()
        if (!isOutdated) {
            editor.addRoute(route)
            commit()
        }
    }

    private fun getRouteStart(): Coordinate? {
        return editor.points.getOrNull(editor.selectedIndex ?: editor.points.lastIndex)?.coordinate
    }

    fun undo() {
        if (editor.state.canUndo) {
            drag = null
            editor.undo()
            commit()
        }
    }

    fun redo() {
        if (editor.state.canRedo) {
            drag = null
            editor.redo()
            commit()
        }
    }

    fun clear() {
        editor.clear()
        drag = null
        commit()
    }

    fun load(points: List<PathPoint>) {
        drag = null
        editor.load(points)
        commit()
    }

    fun getPoints(): List<Coordinate> {
        return editor.coordinates
    }

    fun getPathPoints(): List<PathPoint> {
        return editor.points.toList()
    }

    private fun commit() {
        onPathChanged(editor.coordinates)
        onEditStateChanged(editor.state)
        updateListener?.invoke()
    }

    override val layerId: String = LAYER_ID

    override fun setPreferences(preferences: Bundle) {
    }

    override fun setHasUpdateListener(listener: (() -> Unit)?) {
        updateListener = listener
    }

    override fun draw(context: Context, drawer: ICanvasDrawer, map: IMapView) {
        val points = editor.coordinates
        if (!isEnabled || points.isEmpty()) {
            return
        }

        val pixels = points.map { map.toPixel(it) }

        drawLine(drawer, pixels)
        drawPoints(drawer, map, pixels)
    }

    private fun drawLine(drawer: ICanvasDrawer, pixels: List<PixelCoordinate>) {
        val segments = getSegments(pixels)
        drawer.noFill()
        drawer.strokeWeight(drawer.dp(LINE_WIDTH_DP + LINE_OUTLINE_DP))
        drawer.stroke(Color.WHITE)
        drawer.lines(segments)
        drawer.strokeWeight(drawer.dp(LINE_WIDTH_DP))
        drawer.stroke(PATH_COLOR)
        drawer.lines(segments)
    }

    private fun getSegments(pixels: List<PixelCoordinate>): FloatArray {
        val segments = FloatArray((pixels.size - 1) * 4)
        for (i in 0 until pixels.lastIndex) {
            segments[i * 4] = pixels[i].x
            segments[i * 4 + 1] = pixels[i].y
            segments[i * 4 + 2] = pixels[i + 1].x
            segments[i * 4 + 3] = pixels[i + 1].y
        }
        return segments
    }

    private fun drawPoints(drawer: ICanvasDrawer, map: IMapView, pixels: List<PixelCoordinate>) {
        val loader = bitmapLoader ?: DrawerBitmapLoader(drawer).also { bitmapLoader = it }
        val selected = editor.selectedIndex
        val last = pixels.lastIndex
        val rotation = map.mapAzimuth + map.mapRotation

        fun draw(marker: MapMarker, index: Int) {
            marker.draw(drawer, pixels[index], map.layerScale, rotation, map.resolutionPixels)
        }

        getVisibleMarkers(drawer, pixels).forEach { index ->
            val sizeScale = if (index == selected) SELECTED_SCALE else 1f
            if (index == selected) {
                draw(circle(PATH_COLOR, null, HALO_SIZE_DP, 0f, HALO_OPACITY), index)
            }

            if (index == last && last > 0) {
                draw(circle(Color.WHITE, PATH_COLOR, END_SIZE_DP * sizeScale, OUTLINE_DP), index)
                val iconSize = END_ICON_SIZE_DP * sizeScale
                val flag = loader.load(BeaconIcon.Flag.icon, (drawer.dp(iconSize) * 2).toInt())
                draw(BitmapMapMarker(null, flag, iconSize, tint = PATH_COLOR), index)
            } else {
                draw(circle(PATH_COLOR, Color.WHITE, POINT_SIZE_DP * sizeScale, OUTLINE_DP), index)
            }
        }
    }

    private fun getVisibleMarkers(
        drawer: ICanvasDrawer,
        pixels: List<PixelCoordinate>
    ): List<Int> {
        val size = drawer.dp(POINT_SIZE_DP)
        val visible = drawer.canvas.clipBounds.toRectF().apply { inset(-size, -size) }
        val last = pixels.lastIndex
        var previous: PixelCoordinate? = null

        val markers = (0 until last).filter { index ->
            val pixel = pixels[index]
            val isOverlapping = previous?.let { distance(it, pixel) < size } == true
            val isShown = index == editor.selectedIndex ||
                    (visible.contains(pixel.x, pixel.y) && !isOverlapping)
            if (isShown) {
                previous = pixel
            }
            isShown
        }
        return markers + last
    }

    private fun circle(
        color: Int,
        strokeColor: Int?,
        size: Float,
        strokeWeight: Float,
        opacity: Int = 255
    ): MapMarker {
        return CircleMapMarker(null, color, strokeColor, opacity, size, strokeWeight)
    }

    override fun drawOverlay(
        context: Context,
        drawer: ICanvasDrawer,
        map: IMapView
    ) {
    }

    override fun invalidate() {
    }

    override fun onClick(drawer: ICanvasDrawer, map: IMapView, pixel: PixelCoordinate): Boolean {
        if (!isEnabled) {
            return false
        }

        val pixels = editor.coordinates.map { map.toPixel(it) }

        val point = findPoint(drawer, pixels, pixel)
        val location = point?.let { editor.points[it].coordinate } ?: map.toCoordinate(pixel)
        val requestRoute = onRouteRequested
        if (requestRoute == null) {
            add(location)
        } else {
            requestRoute(getRouteStart(), location)
        }
        return true
    }

    override fun onLongPress(
        drawer: ICanvasDrawer,
        map: IMapView,
        pixel: PixelCoordinate
    ): Boolean {
        if (!isEnabled) {
            return false
        }

        val point = findPoint(drawer, editor.coordinates.map { map.toPixel(it) }, pixel) ?: return false
        editor.select(if (editor.selectedIndex == point) null else point)
        onEditStateChanged(editor.state)
        updateListener?.invoke()
        return true
    }

    override fun onDragStart(
        drawer: ICanvasDrawer,
        map: IMapView,
        pixel: PixelCoordinate
    ): Boolean {
        if (!isEnabled) {
            return false
        }

        val point = findPoint(drawer, editor.coordinates.map { map.toPixel(it) }, pixel) ?: return false
        drag = Drag(pixel, point)
        return true
    }

    override fun onDrag(drawer: ICanvasDrawer, map: IMapView, pixel: PixelCoordinate) {
        val drag = drag ?: return
        if (!drag.hasMoved) {
            if (distance(drag.startPixel, pixel) < drawer.dp(DRAG_SLOP_DP)) {
                return
            }
            drag.hasMoved = true
            editor.startMove()
        }

        editor.move(drag.pointIndex, map.toCoordinate(pixel))
        onPathDragged(editor.coordinates)
        updateListener?.invoke()
    }

    override fun onDragEnd(drawer: ICanvasDrawer, map: IMapView, pixel: PixelCoordinate) {
        val drag = drag ?: return
        this.drag = null

        if (drag.hasMoved) {
            commit()
        }
    }

    private fun findPoint(
        drawer: ICanvasDrawer,
        pixels: List<PixelCoordinate>,
        pixel: PixelCoordinate
    ): Int? {
        val touchRadius = drawer.dp(TOUCH_RADIUS_DP)
        val selected = editor.selectedIndex
        return pixels.indices
            .filter { distance(pixels[it], pixel) <= touchRadius }
            .minWithOrNull(
                compareBy<Int>(
                    { distance(pixels[it], pixel) },
                    { it != selected },
                    { -it }
                )
            )
    }

    private fun distance(a: PixelCoordinate, b: PixelCoordinate): Float {
        return hypot(a.x - b.x, a.y - b.y)
    }

    override var percentOpacity: Float = 1f

    private class Drag(val startPixel: PixelCoordinate, val pointIndex: Int) {
        var hasMoved = false
    }

    companion object {
        const val LAYER_ID = "map_distance"

        private const val PATH_COLOR = Color.BLACK

        private const val LINE_WIDTH_DP = 2.25f
        private const val LINE_OUTLINE_DP = 2f
        private const val OUTLINE_DP = 1.5f
        private const val POINT_SIZE_DP = 12f
        private const val END_SIZE_DP = 16f
        private const val END_ICON_SIZE_DP = 10f
        private const val SELECTED_SCALE = 1.3f
        private const val HALO_SIZE_DP = 32f
        private const val HALO_OPACITY = 70
        private const val TOUCH_RADIUS_DP = 24f
        private const val DRAG_SLOP_DP = 8f
    }
}
