package com.kylecorry.trail_sense.shared.map_layers.ui.layers.geojson.features

import android.content.Context
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Path
import androidx.core.graphics.withMatrix
import com.kylecorry.andromeda.canvas.ICanvasDrawer
import com.kylecorry.andromeda.canvas.StrokeCap
import com.kylecorry.andromeda.canvas.StrokeJoin
import com.kylecorry.andromeda.canvas.TextMode
import com.kylecorry.luna.cache.ObjectPool
import com.kylecorry.andromeda.core.system.Resources
import com.kylecorry.andromeda.core.units.PixelCoordinate
import com.kylecorry.andromeda.geojson.GeoJsonFeature
import com.kylecorry.andromeda.geojson.GeoJsonLineString
import com.kylecorry.andromeda.geojson.GeoJsonPosition
import com.kylecorry.luna.concurrency.onDefault
import com.kylecorry.sol.math.MathExtensions.toDegrees
import com.kylecorry.sol.math.trigonometry.Trigonometry.deltaAngle
import com.kylecorry.sol.math.filters.RDPFilter
import com.kylecorry.sol.math.geometry.Geometry
import com.kylecorry.sol.math.geometry.Line
import com.kylecorry.sol.math.geometry.Rectangle
import com.kylecorry.sol.math.interpolation.Interpolation
import com.kylecorry.sol.math.statistics.Statistics
import com.kylecorry.sol.science.geology.CoordinateBounds
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.shared.canvas.InteractionUtils
import com.kylecorry.trail_sense.shared.canvas.LineClipper
import com.kylecorry.trail_sense.shared.extensions.DEFAULT_LINE_STRING_STROKE_WEIGHT_DP
import com.kylecorry.trail_sense.shared.extensions.drawLines
import com.kylecorry.trail_sense.shared.extensions.getColor
import com.kylecorry.trail_sense.shared.extensions.getLineStyle
import com.kylecorry.trail_sense.shared.extensions.getName
import com.kylecorry.trail_sense.shared.extensions.getStrokeWeight
import com.kylecorry.trail_sense.shared.extensions.isClickable
import com.kylecorry.trail_sense.shared.map_layers.ui.layers.IMapView
import com.kylecorry.trail_sense.shared.map_layers.ui.layers.IMapViewProjection
import com.kylecorry.trail_sense.shared.toVector2
import com.kylecorry.trail_sense.tools.paths.domain.LineStyle
import com.kylecorry.trail_sense.tools.paths.ui.PathBackgroundColor
import com.kylecorry.trail_sense.tools.paths.ui.drawing.PathLineDrawerFactory
import java.util.IdentityHashMap
import kotlin.math.absoluteValue
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

class GeoJsonLineStringRenderer : FeatureRenderer() {
    private var shouldRenderWithDrawLines = false
    private var shouldRenderSmoothPaths = false
    private var shouldRenderLabels = false
    private val factory = PathLineDrawerFactory()
    private val clipper = LineClipper()
    private var pathPool = ObjectPool { Path() }
    private var backgroundColor: Int? = null
    private var backgroundMatchesLineStyle = false
    private var simplificationToleranceDp = 2f
    private var reducedPaths = emptyList<PrecomputedLineString>()
    private var simplifiedLines = IdentityHashMap<GeoJsonLineString, List<Coordinate>>()

    @Volatile
    private var simplifiedResolution = 0f
    private val lock = Any()
    private val transform = GeoJsonRenderTransform()
    private val labelPoint = FloatArray(2)
    private var onClickListener: (feature: GeoJsonFeature) -> Boolean = { false }
    private var selectedFeatureId: String? = null

    init {
        setRunInBackgroundWhenChanged(this::renderFeaturesInBackground)
    }

    private fun render(
        pixels: List<PixelCoordinate>,
        path: Path,
        bounds: Rectangle
    ): FloatArray {
        val segments = mutableListOf<Float>()

        clipper.clip(pixels, bounds, segments)

        val segmentArray = segments.toFloatArray()
        path.reset()
        if (segmentArray.isEmpty()) {
            return segmentArray
        }

        if (!shouldRenderWithDrawLines) {
            path.drawLines(segmentArray, shouldRenderSmoothPaths)
        }

        return segmentArray
    }

    fun setBackgroundColor(color: PathBackgroundColor) {
        backgroundColor = when (color) {
            PathBackgroundColor.None -> null
            PathBackgroundColor.Black -> Color.BLACK
            PathBackgroundColor.White -> Color.WHITE
        }
    }

    fun setBackgroundMatchesLineStyle(matchesLineStyle: Boolean) {
        backgroundMatchesLineStyle = matchesLineStyle
    }

    fun setShouldRenderWithDrawLines(shouldRenderWithDrawLines: Boolean) {
        this.shouldRenderWithDrawLines = shouldRenderWithDrawLines
        invalidate()
    }

    fun setShouldRenderSmoothPaths(shouldRenderSmoothPaths: Boolean) {
        this.shouldRenderSmoothPaths = shouldRenderSmoothPaths
        invalidate()
    }

    fun setSimplificationTolerance(toleranceDp: Float) {
        simplificationToleranceDp = toleranceDp
        simplifiedResolution = 0f
        invalidate()
    }

    fun setShouldRenderLabels(shouldRenderLabels: Boolean) {
        this.shouldRenderLabels = shouldRenderLabels
    }

    fun setOnClickListener(listener: (feature: GeoJsonFeature) -> Boolean) {
        onClickListener = listener
    }

    fun setSelectedFeature(featureId: String?) {
        if (selectedFeatureId == featureId) {
            return
        }
        selectedFeatureId = featureId
        notifyListeners()
    }

    override fun filterFeatures(features: List<GeoJsonFeature>): List<GeoJsonFeature> {
        return features.filter { it.geometry is GeoJsonLineString }
    }

    private fun simplify(
        line: List<GeoJsonPosition>,
        projection: IMapViewProjection,
        tolerance: Float
    ): List<Coordinate> {
        val pixels = line.map { projection.toPixels(it.coordinate).toVector2(0f) }
        val filter = RDPFilter<Int>(tolerance) { point, start, end ->
            Geometry.pointLineDistance(pixels[point], Line(pixels[start], pixels[end]))
        }
        return filter.filter(line.indices.toList()).map { line[it].coordinate }
    }

    private suspend fun renderFeaturesInBackground(
        context: Context,
        viewBounds: Rectangle,
        bounds: CoordinateBounds,
        projection: IMapViewProjection,
        features: List<GeoJsonFeature>
    ) = onDefault {
        // WHY: Canvas bounds are inverted
        val margin = 100f
        val actualViewBounds = Rectangle(
            viewBounds.left - margin,
            viewBounds.top + margin,
            viewBounds.right + margin,
            viewBounds.bottom - margin
        )

        val projectedNW = projection.toPixels(bounds.northWest)
        val projectedNE = projection.toPixels(bounds.northEast)
        val projectedSE = projection.toPixels(bounds.southEast)
        val projectedSW = projection.toPixels(bounds.southWest)

        val projectedCorners = floatArrayOf(
            projectedNW.x, projectedNW.y,
            projectedNE.x, projectedNE.y,
            projectedSE.x, projectedSE.y,
            projectedSW.x, projectedSW.y
        )

        val simplificationTolerance = Resources.dp(context, simplificationToleranceDp)
        if (hasScaleChanged(projection, simplifiedResolution)) {
            simplifiedLines.clear()
            simplifiedResolution = projection.resolutionPixels
        }
        val nextSimplifiedLines = IdentityHashMap<GeoJsonLineString, List<Coordinate>>()

        val precomputed = features.mapNotNull {
            val geometry = it.geometry as GeoJsonLineString
            val line = geometry.line ?: return@mapNotNull null
            if (line.isEmpty()) {
                return@mapNotNull null
            }

            val geometryBounds = it.boundingBox?.bounds
                ?: CoordinateBounds.from(line.map { position -> position.coordinate })
            if (!geometryBounds.intersects(bounds)) {
                return@mapNotNull null
            }

            val simplified = simplifiedLines[geometry] ?: simplify(line, projection, simplificationTolerance)
            nextSimplifiedLines[geometry] = simplified
            val pixelPoints = simplified.map { coordinate -> projection.toPixels(coordinate) }
            val path = pathPool.get()
            val lineSegments = render(pixelPoints, path, actualViewBounds)
            if (lineSegments.isEmpty()) {
                pathPool.release(path)
                return@mapNotNull null
            }

            val name = it.getName()
            val labelSegments = if (shouldRenderLabels && name != null) {
                pixelPoints.zipWithNext { p1, p2 ->
                    LabelSegment(p1.midpoint(p2), p1.angleTo(p2))
                }
            } else {
                emptyList()
            }

            PrecomputedLineString(
                it,
                if (it.isClickable()) lineSegments else null,
                lineSegments.takeIf { shouldRenderWithDrawLines },
                name,
                it.getColor() ?: Color.TRANSPARENT,
                it.getLineStyle() ?: LineStyle.Solid,
                (it.getStrokeWeight()
                    ?: DEFAULT_LINE_STRING_STROKE_WEIGHT_DP) / DEFAULT_LINE_STRING_STROKE_WEIGHT_DP,
                labelSegments,
                path,
                bounds,
                projectedCorners
            )
        }

        simplifiedLines = nextSimplifiedLines

        val zoomLevel = projection.zoom.roundToInt()

        val gridPoints = if (shouldRenderLabels && zoomLevel >= 11 && precomputed.any { it.name != null }) {
            val resolution = when (zoomLevel) {
                11 -> 0.192
                12 -> 0.096
                13 -> 0.048
                14 -> 0.024
                15 -> 0.016
                16 -> 0.008
                17 -> 0.004
                18 -> 0.002
                else -> 0.001
            }

            val latitudes = Interpolation.getMultiplesBetween(
                bounds.south,
                bounds.north,
                resolution
            )
            val longitudes = Interpolation.getMultiplesBetween(
                bounds.west,
                bounds.east,
                resolution
            )

            val points = mutableListOf<PixelCoordinate>()
            for (lat in latitudes) {
                for (lon in longitudes) {
                    points.add(projection.toPixels(Coordinate(lat, lon)))
                }
            }
            points
        } else {
            emptyList()
        }

        if (shouldRenderLabels && gridPoints.isNotEmpty()) {
            val canvasWidth = (viewBounds.right - viewBounds.left).absoluteValue
            val canvasHeight = (viewBounds.bottom - viewBounds.top).absoluteValue
            val minSeparationPx = max(canvasWidth, canvasHeight) / 4f
            val maxLabels = 5
            computeLabelPlacements(precomputed, gridPoints, minSeparationPx, maxLabels)
        }

        synchronized(lock) {
            reducedPaths.forEach { pathPool.release(it.path) }
            reducedPaths = precomputed
        }
    }

    override fun draw(
        context: Context,
        drawer: ICanvasDrawer,
        map: IMapView,
        features: List<GeoJsonFeature>
    ) {
        if (features.isEmpty()) return
        val scale = map.layerScale
        // WHY: Paths were originally 6px, so that is converted to the default dp size
        val dpScale = 6f / drawer.dp(DEFAULT_LINE_STRING_STROKE_WEIGHT_DP)
        synchronized(lock) {
            val projection = map.mapProjection
            for (path in reducedPaths) {
                transform.update(projection, path.referenceBounds, path.projectedCorners)
                val matrix = transform.matrix
                val relativeScale = transform.scale

                val pathDrawer = factory.create(path.lineStyle)

                drawer.canvas.withMatrix(matrix) {
                    drawer.strokeJoin(StrokeJoin.Round)
                    drawer.strokeCap(StrokeCap.Round)

                    if (selectedFeatureId != null && path.feature.id?.toString() == selectedFeatureId) {
                        drawHighlight(drawer, path, dpScale * relativeScale * scale / path.thicknessScale)
                    }

                    backgroundColor?.let { backgroundColor ->
                        val backgroundDrawer = if (backgroundMatchesLineStyle) {
                            pathDrawer
                        } else {
                            factory.create(LineStyle.Solid)
                        }
                        backgroundDrawer.draw(
                            drawer,
                            backgroundColor,
                            strokeScale = dpScale * relativeScale * scale / path.thicknessScale,
                            outline = BACKGROUND_OUTLINE
                        ) {
                            drawLine(path)
                        }
                    }

                    pathDrawer.draw(
                        drawer,
                        path.color,
                        strokeScale = dpScale * relativeScale * scale / path.thicknessScale
                    ) {
                        drawLine(path)
                    }
                }
                drawLabels(drawer, map, path, matrix)
            }
        }

        drawer.noStroke()
        drawer.fill(Color.WHITE)
        drawer.noPathEffect()
    }

    private fun drawHighlight(drawer: ICanvasDrawer, path: PrecomputedLineString, strokeScale: Float) {
        val solidDrawer = factory.create(LineStyle.Solid)
        solidDrawer.draw(drawer, Color.BLACK, strokeScale / HIGHLIGHT_OUTER_WIDTH_SCALE) { drawLine(path) }
        solidDrawer.draw(drawer, Color.WHITE, strokeScale / HIGHLIGHT_INNER_WIDTH_SCALE) { drawLine(path) }
    }

    private fun ICanvasDrawer.drawLine(path: PrecomputedLineString) {
        if (path.line != null) {
            lines(path.line)
        } else {
            path(path.path)
        }
    }

    override fun onClick(drawer: ICanvasDrawer, map: IMapView, pixel: PixelCoordinate): Boolean {
        val clickRadius = drawer.dp(InteractionUtils.CLICK_SIZE_DP)
        val clicked = synchronized(lock) {
            reducedPaths.reversed().mapNotNull { path ->
                val segments = path.clickableSegments ?: return@mapNotNull null
                transform.update(map.mapProjection, path.referenceBounds, path.projectedCorners)
                val distance = getDistanceToPath(pixel, segments, transform)
                if (distance <= clickRadius) path.feature to distance else null
            }
        }
        return clicked.sortedBy { it.second }.any { onClickListener(it.first) }
    }

    private fun getDistanceToPath(
        pixel: PixelCoordinate,
        segments: FloatArray,
        transform: GeoJsonRenderTransform
    ): Float {
        val inverse = Matrix()
        if (!transform.matrix.invert(inverse)) {
            return Float.POSITIVE_INFINITY
        }
        val point = floatArrayOf(pixel.x, pixel.y)
        inverse.mapPoints(point)
        val x = point[0]
        val y = point[1]

        var minDistance = Float.POSITIVE_INFINITY
        for (i in segments.indices step 4) {
            val nearest = Geometry.snapToLine(
                x, y, segments[i], segments[i + 1], segments[i + 2], segments[i + 3]
            )
            minDistance = min(minDistance, hypot(nearest.x - x, nearest.y - y))
        }
        return minDistance * transform.scale
    }

    private fun drawLabels(
        drawer: ICanvasDrawer,
        map: IMapView,
        path: PrecomputedLineString,
        matrix: Matrix
    ) {
        if (shouldRenderLabels && path.name != null) {
            val placements = path.labelPlacements
            if (placements.isEmpty()) return

            drawer.textSize(drawer.sp(10f * map.layerScale))
            val strokeWeight = drawer.dp(2.5f * map.layerScale)
            val maxLabels = 5

            drawer.strokeWeight(strokeWeight)
            drawer.textMode(TextMode.Center)
            drawer.stroke(Color.WHITE)
            drawer.fill(Color.BLACK)
            drawer.noPathEffect()

            labelPoint[0] = 0f
            labelPoint[1] = 0f
            matrix.mapPoints(labelPoint)
            val p0x = labelPoint[0]
            val p0y = labelPoint[1]

            labelPoint[0] = 1f
            labelPoint[1] = 0f
            matrix.mapPoints(labelPoint)
            val p1x = labelPoint[0]
            val p1y = labelPoint[1]

            val rotationDelta = atan2(p1y - p0y, p1x - p0x).toDegrees()
            val azimuth = map.mapAzimuth


            var labelsDrawn = 0
            for (placement in placements) {
                if (labelsDrawn >= maxLabels) break

                labelPoint[0] = placement.center.x
                labelPoint[1] = placement.center.y
                matrix.mapPoints(labelPoint)

                val center = PixelCoordinate(labelPoint[0], labelPoint[1])
                val drawAngle = toUprightAngle(placement.angle + rotationDelta - azimuth) + azimuth

                drawer.push()
                drawer.rotate(drawAngle, center.x, center.y)
                drawer.text(path.name, center.x, center.y)
                drawer.pop()
                labelsDrawn++
            }
        }
    }

    private fun toUprightAngle(angle: Float): Float {
        val wrapped = deltaAngle(0f, angle)
        return if (wrapped.absoluteValue > 90f) wrapped + 180f else wrapped
    }

    private fun PixelCoordinate.midpoint(other: PixelCoordinate): PixelCoordinate {
        return PixelCoordinate(
            (this.x + other.x) / 2,
            (this.y + other.y) / 2
        )
    }

    private fun PixelCoordinate.angleTo(other: PixelCoordinate): Float {
        return atan2(
            other.y - this.y,
            other.x - this.x
        ).toDegrees()
    }

    class PrecomputedLineString(
        val feature: GeoJsonFeature,
        val clickableSegments: FloatArray?,
        val line: FloatArray?,
        val name: String?,
        val color: Int,
        val lineStyle: LineStyle,
        val thicknessScale: Float,
        var labelSegments: List<LabelSegment>,
        val path: Path,
        val referenceBounds: CoordinateBounds,
        val projectedCorners: FloatArray,
        var labelPlacements: List<LabelPlacement> = emptyList()
    )

    class LabelSegment(
        val center: PixelCoordinate,
        val angle: Float
    )

    class LabelPlacement(
        val center: PixelCoordinate,
        val angle: Float
    )

    private fun getClosestSegment(segments: List<LabelSegment>, pixel: PixelCoordinate): Int {
        var closestIndex = -1
        var closestDistance = Float.POSITIVE_INFINITY
        for (i in segments.indices) {
            val distance = segments[i].center.squaredDistanceTo(pixel)
            if (distance < closestDistance) {
                closestDistance = distance
                closestIndex = i
            }
        }
        return closestIndex
    }

    private fun computeLabelPlacements(
        paths: List<PrecomputedLineString>,
        gridPoints: List<PixelCoordinate>,
        minSeparationPx: Float,
        maxLabels: Int
    ) {
        for (path in paths) {
            val segments = path.labelSegments
            if (segments.isEmpty()) {
                path.labelPlacements = emptyList()
                continue
            }

            val placements = mutableListOf<LabelPlacement>()
            val chosenSegments = HashSet<Int>()
            val placedCenters = mutableListOf<PixelCoordinate>()

            for (gridPixel in gridPoints) {
                if (placements.size >= maxLabels) break

                val closestIndex = getClosestSegment(segments, gridPixel)

                if (closestIndex >= 0) {
                    val center = segments[closestIndex].center
                    if (chosenSegments.contains(closestIndex)) continue
                    if (placedCenters.any { it.distanceTo(center) < minSeparationPx }) continue

                    chosenSegments.add(closestIndex)
                    placedCenters.add(center)

                    val angle = segments[closestIndex].angle
                    val drawAngle = if (angle.absoluteValue > 90) angle + 180 else angle

                    placements.add(LabelPlacement(center, drawAngle))
                }
            }

            path.labelPlacements = placements
            path.labelSegments = emptyList()
        }
    }

    companion object {
        private const val BACKGROUND_OUTLINE = 1.6f
        private const val HIGHLIGHT_OUTER_WIDTH_SCALE = 3f
        private const val HIGHLIGHT_INNER_WIDTH_SCALE = 2.25f
    }

}
