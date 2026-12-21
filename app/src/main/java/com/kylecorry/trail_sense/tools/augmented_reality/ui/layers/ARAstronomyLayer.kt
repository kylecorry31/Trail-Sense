package com.kylecorry.trail_sense.tools.augmented_reality.ui.layers

import android.content.Context
import android.graphics.Color
import com.kylecorry.andromeda.canvas.ICanvasDrawer
import com.kylecorry.andromeda.core.ui.Colors
import com.kylecorry.andromeda.core.ui.Colors.withAlpha
import com.kylecorry.andromeda.core.units.PixelCoordinate
import com.kylecorry.luna.concurrency.CoroutineQueueRunner
import com.kylecorry.luna.concurrency.onDefault
import com.kylecorry.luna.hooks.Hooks
import com.kylecorry.sol.math.interpolation.Interpolation.map
import com.kylecorry.sol.science.astronomy.Astronomy
import com.kylecorry.sol.science.astronomy.locators.Planet
import com.kylecorry.sol.science.astronomy.meteors.MeteorShower
import com.kylecorry.sol.science.astronomy.moon.MoonPhase
import com.kylecorry.sol.science.astronomy.stars.CONSTELLATIONS
import com.kylecorry.sol.science.astronomy.stars.Star
import com.kylecorry.sol.time.Time
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.sol.units.Distance
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.colors.AppColor
import com.kylecorry.trail_sense.shared.hooks.HookTriggers
import com.kylecorry.trail_sense.tools.astronomy.domain.AstronomyService
import com.kylecorry.trail_sense.tools.astronomy.ui.MoonPhaseImageMapper
import com.kylecorry.trail_sense.tools.astronomy.ui.format.PlanetMapper
import com.kylecorry.trail_sense.tools.augmented_reality.domain.position.SphericalARPoint
import com.kylecorry.trail_sense.tools.augmented_reality.ui.ARLine
import com.kylecorry.trail_sense.tools.augmented_reality.ui.ARMarker
import com.kylecorry.trail_sense.tools.augmented_reality.ui.AugmentedRealityView
import com.kylecorry.trail_sense.tools.augmented_reality.ui.CanvasBitmap
import com.kylecorry.trail_sense.tools.augmented_reality.ui.CanvasCircle
import com.kylecorry.trail_sense.tools.augmented_reality.ui.guidance.ARGuidanceLayer
import com.kylecorry.trail_sense.tools.augmented_reality.ui.guidance.ARGuidanceTarget
import com.kylecorry.trail_sense.tools.augmented_reality.ui.guidance.AstronomyGuidanceTargetPicker
import com.kylecorry.trail_sense.shared.bitmap.DrawerBitmapLoader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.ZonedDateTime

class ARAstronomyLayer(
    override val guidanceName: String,
    private val drawBelowHorizon: Boolean,
    private val drawStars: Boolean,
    private val drawConstellations: Boolean,
    private val drawLowBrightnessObjects: Boolean,
    private val onSunFocus: (time: ZonedDateTime) -> Boolean,
    private val onMoonFocus: (time: ZonedDateTime, phase: MoonPhase) -> Boolean,
    private val onStarFocus: (star: Star) -> Boolean,
    private val onPlanetFocus: (planet: Planet) -> Boolean,
    private val onMeteorShowerFocus: (shower: MeteorShower) -> Boolean
) : ARLayer, ARGuidanceLayer {

    private val belowHorizonAlphaDivisor = 4

    private val scope = CoroutineScope(Dispatchers.Default)
    private val runner = CoroutineQueueRunner()

    private val lineAlpha = 30
    private val lineThickness = 1f

    private val lineLayer = ARLineLayer()
    private val sunLayer = ARMarkerLayer()
    private val currentSunLayer = ARMarkerLayer()

    private val moonLayer = ARMarkerLayer()
    private val currentMoonLayer = ARMarkerLayer()

    private val starLayer = ARMarkerLayer()
    private val constellationLayer = ARLineLayer()
    private val planetLayer = ARMarkerLayer()
    private val meteorShowerLayer = ARMarkerLayer()
    private var planetMapper: PlanetMapper? = null

    private val astro = AstronomyService()

    private var bitmapLoader: DrawerBitmapLoader? = null

    private val hooks = Hooks()
    private val triggers = HookTriggers()
    @Volatile private var generation = 0

    private val updateFrequency = Duration.ofMinutes(1)
    private val updateDistance = Distance.meters(1000f)

    var timeOverride: ZonedDateTime? = null

    override suspend fun update(drawer: ICanvasDrawer, view: AugmentedRealityView) {
        val location = view.location
        if (planetMapper == null) {
            planetMapper = PlanetMapper(view.context)
        }

        hooks.effect(
            "positions",
            generation,
            timeOverride,
            triggers.frequency("positions", updateFrequency),
            triggers.distance("positions", location, updateDistance, highAccuracy = false)
        ) {
            updatePositions(
                view.context,
                drawer,
                location,
                timeOverride ?: ZonedDateTime.now()
            )
        }

        lineLayer.update(drawer, view)
        sunLayer.update(
            drawer,
            view
        )
        moonLayer.update(drawer, view)
        currentSunLayer.update(drawer, view)
        currentMoonLayer.update(drawer, view)
        starLayer.update(drawer, view)
        constellationLayer.update(drawer, view)
        planetLayer.update(drawer, view)
        meteorShowerLayer.update(drawer, view)
    }

    override fun draw(drawer: ICanvasDrawer, view: AugmentedRealityView) {
        lineLayer.draw(drawer, view)
        // WHY: The moon renders in front of the sun, but the focus/click order prioritizes the sun
        sunLayer.draw(drawer, view)
        moonLayer.draw(drawer, view)
        constellationLayer.draw(drawer, view)
        starLayer.draw(drawer, view)
        planetLayer.draw(drawer, view)
        meteorShowerLayer.draw(drawer, view)
        currentSunLayer.draw(drawer, view)
        currentMoonLayer.draw(drawer, view)
    }

    override fun invalidate() {
        lineLayer.invalidate()
        moonLayer.invalidate()
        sunLayer.invalidate()
        currentMoonLayer.invalidate()
        currentSunLayer.invalidate()
        constellationLayer.invalidate()
        starLayer.invalidate()
        planetLayer.invalidate()
        meteorShowerLayer.invalidate()
    }

    override fun onClick(
        drawer: ICanvasDrawer,
        view: AugmentedRealityView,
        pixel: PixelCoordinate
    ): Boolean {
        return currentSunLayer.onClick(drawer, view, pixel) ||
                currentMoonLayer.onClick(drawer, view, pixel) ||
                sunLayer.onClick(drawer, view, pixel) ||
                moonLayer.onClick(drawer, view, pixel) ||
                planetLayer.onClick(drawer, view, pixel) ||
                starLayer.onClick(drawer, view, pixel) ||
                meteorShowerLayer.onClick(drawer, view, pixel)
    }

    override fun onFocus(drawer: ICanvasDrawer, view: AugmentedRealityView): Boolean {
        return currentSunLayer.onFocus(drawer, view) ||
                currentMoonLayer.onFocus(drawer, view) ||
                sunLayer.onFocus(drawer, view) ||
                moonLayer.onFocus(drawer, view) ||
                planetLayer.onFocus(drawer, view) ||
                starLayer.onFocus(drawer, view) ||
                meteorShowerLayer.onFocus(drawer, view)
    }

    private fun updatePositions(
        context: Context,
        drawer: ICanvasDrawer,
        location: Coordinate,
        time: ZonedDateTime
    ) {
        val updateGeneration = generation
        scope.launch {
            runner.enqueue {
                if (updateGeneration != generation) return@enqueue
                if (bitmapLoader == null) {
                    bitmapLoader = DrawerBitmapLoader(drawer)
                }

                val granularity = Duration.ofMinutes(10)

                val moonBeforePathObject = CanvasCircle(
                    Color.WHITE.withAlpha(60)
                )

                val moonAfterPathObject = CanvasCircle(
                    Color.WHITE.withAlpha(200)
                )

                val sunBeforePathObject = CanvasCircle(
                    AppColor.Yellow.color.withAlpha(60)
                )

                val sunAfterPathObject = CanvasCircle(
                    AppColor.Yellow.color.withAlpha(200)
                )

                val moonPathTimes = astro.getMoonAboveHorizonTimes(location, time)
                val sunPathTimes = astro.getSunAboveHorizonTimes(location, time)

                val moonPositions = if (moonPathTimes != null) {
                    Time.getReadings(
                        moonPathTimes.start.minus(granularity),
                        moonPathTimes.end.plus(granularity),
                        granularity
                    ) {
                        val obj = if (it.isBefore(time)) {
                            moonBeforePathObject
                        } else {
                            moonAfterPathObject
                        }

                        val phase = astro.getMoonPhase(it)
                        val position = astro.getMoonPosition(location, it)

                        ARMarker(
                            SphericalARPoint(
                                position.azimuth.value,
                                position.altitude,
                                isTrueNorth = true,
                                angularDiameter = 0.5f
                            ),
                            canvasObject = obj,
                            onFocusedFn = {
                                onMoonFocus(it, phase)
                            }
                        )
                    }.map { it.value }
                } else {
                    emptyList()
                }

                val sunPositions = if (sunPathTimes != null) {
                    Time.getReadings(
                        sunPathTimes.start.minus(granularity),
                        sunPathTimes.end.plus(granularity),
                        granularity
                    ) {

                        val obj = if (it.isBefore(time)) {
                            sunBeforePathObject
                        } else {
                            sunAfterPathObject
                        }
                        val position = astro.getSunPosition(location, it)
                        ARMarker(
                            SphericalARPoint(
                                position.azimuth.value,
                                position.altitude,
                                isTrueNorth = true,
                                angularDiameter = 0.5f
                            ),
                            canvasObject = obj,
                            onFocusedFn = {
                                onSunFocus(it)
                            }
                        )
                    }.map { it.value }
                } else {
                    emptyList()
                }
                val moonPosition = astro.getMoonPosition(location, time)
                val sunPosition = astro.getSunPosition(location, time)

                val moonAltitude = moonPosition.altitude
                val moonAzimuth = moonPosition.azimuth.value

                val sunAltitude = sunPosition.altitude
                val sunAzimuth = sunPosition.azimuth.value

                updateStarLayer(location, time)
                updatePlanetLayer(location, time, drawer)
                updateMeteorShowerLayer(location, time, drawer)

                val phase = astro.getMoonPhase(time)
                val moonImageSize = drawer.dp(24f).toInt()
                val moonTilt = astro.getMoonTilt(location, time)
                val moonBitmap = MoonPhaseImageMapper(context).getPhaseImage(
                    phase.phaseAngle,
                    moonImageSize,
                    moonImageSize,
                    moonTilt
                )

                val moonOpacity = if (moonAltitude < 0) 255 / belowHorizonAlphaDivisor else 255
                val moon = ARMarker(
                    SphericalARPoint(
                        moonAzimuth,
                        moonAltitude,
                        isTrueNorth = true,
                        angularDiameter = 2f
                    ),
                    canvasObject = CanvasBitmap(
                        moonBitmap,
                        opacity = moonOpacity
                    ),
                    keepFacingUp = true,
                    onFocusedFn = {
                        onMoonFocus(time, phase)
                    }
                )

                val sunOpacity = if (sunAltitude < 0) 255 / belowHorizonAlphaDivisor else 255
                val sun = ARMarker(
                    SphericalARPoint(
                        sunAzimuth,
                        sunAltitude,
                        isTrueNorth = true,
                        angularDiameter = 2f
                    ),
                    canvasObject = CanvasCircle(AppColor.Yellow.color.withAlpha(sunOpacity)),
                    onFocusedFn = {
                        onSunFocus(time)
                    }
                )

                val sunPointsToDraw = getMarkersAboveHorizon(sunPositions)
                val moonPointsToDraw = getMarkersAboveHorizon(moonPositions)

                val sunLines = sunPointsToDraw.map { markers ->
                    ARLine(
                        markers.map { it.point },
                        AppColor.Yellow.color.withAlpha(lineAlpha),
                        lineThickness,
                        ARLine.ThicknessUnits.Angle,
                    )
                }

                val moonLines = moonPointsToDraw.map { markers ->
                    ARLine(
                        markers.map { it.point },
                        Color.WHITE.withAlpha(lineAlpha),
                        lineThickness,
                        ARLine.ThicknessUnits.Angle,
                    )
                }

                if (updateGeneration != generation) return@enqueue

                lineLayer.setLines(sunLines + moonLines)
                sunLayer.setMarkers(sunPointsToDraw.flatten())
                moonLayer.setMarkers(moonPointsToDraw.flatten())

                currentSunLayer.setMarkers(listOfNotNull(sun.takeIf { shouldDraw(sunAltitude) }))
                currentMoonLayer.setMarkers(listOfNotNull(moon.takeIf { shouldDraw(moonAltitude) }))
            }
        }
    }

    fun pause() {
        generation++
        runner.cancel()
        currentMoonLayer.clearMarkers()
        planetLayer.clearMarkers()
        meteorShowerLayer.clearMarkers()
        bitmapLoader = null
    }

    private suspend fun updateStarLayer(location: Coordinate, time: ZonedDateTime) = onDefault {
        val stars = astro.getVisibleStars(
            location,
            time,
            if (drawBelowHorizon) null else 0f,
            maxMagnitude = if (drawLowBrightnessObjects) null else 4.0f
        )
        val starMarkers = if (drawStars) {
            stars.map {
                val alpha = if (it.second.second < 0) 255 / belowHorizonAlphaDivisor else 255
                ARMarker(
                    SphericalARPoint(
                        it.second.first.value,
                        it.second.second,
                        isTrueNorth = true,
                        angularDiameter = map(
                            -it.first.magnitude,
                            -2f,
                            1.5f,
                            0.4f,
                            0.8f,
                            true
                        )
                    ),
                    canvasObject = CanvasCircle(
                        Colors.fromColorTemperature(
                            Astronomy.getColorTemperature(
                                it.first
                            )
                        ).withAlpha(alpha)
                    ),
                    onFocusedFn = {
                        onStarFocus(it.first)
                    }
                )
            }
        } else {
            emptyList()
        }

        val constellationLines = if (drawConstellations) {
            val constellations = CONSTELLATIONS.filter {
                val constellationStars = it.allStarIds
                stars.any { constellationStars.contains(it.first.hipDesignation) }
            }

            constellations.flatMap {
                it.starEdges.map {
                    val start = astro.getStarPosition(it.first, location, time)
                    val end = astro.getStarPosition(it.second, location, time)
                    ARLine(
                        listOf(
                            SphericalARPoint(
                                start.azimuth.value,
                                start.altitude,
                                isTrueNorth = true
                            ),
                            SphericalARPoint(
                                end.azimuth.value,
                                end.altitude,
                                isTrueNorth = true
                            )
                        ),
                        Color.WHITE.withAlpha(30),
                        1f
                    )
                }
            }
        } else {
            emptyList()
        }

        constellationLayer.setLines(constellationLines)
        starLayer.setMarkers(starMarkers)
    }

    private suspend fun updatePlanetLayer(
        location: Coordinate,
        time: ZonedDateTime,
        drawer: ICanvasDrawer
    ) = onDefault {
        val markers = if (drawStars) {
            val planets =
                astro.getVisiblePlanets(
                    location,
                    time,
                    if (drawBelowHorizon) null else 0f,
                    includeDimPlanets = drawLowBrightnessObjects
                )
            planets.mapNotNull {
                val resId = planetMapper?.getImage(it.first) ?: return@mapNotNull null
                val bitmap = bitmapLoader?.load(
                    resId,
                    drawer.dp(24f).toInt()
                ) ?: return@mapNotNull null
                val alpha = if (it.second.altitude < 0) 255 / belowHorizonAlphaDivisor else 255
                ARMarker(
                    SphericalARPoint(
                        it.second.azimuth.value,
                        it.second.altitude,
                        isTrueNorth = true,
                        angularDiameter = map(
                            -(it.second.visualMagnitude ?: 0f),
                            -2f,
                            1.5f,
                            0.4f,
                            0.8f,
                            true
                        )
                    ),
                    canvasObject = CanvasBitmap(bitmap, opacity = alpha),
                    onFocusedFn = {
                        onPlanetFocus(it.first)
                    }
                )
            }
        } else {
            emptyList()
        }

        planetLayer.setMarkers(markers)
    }

    private suspend fun updateMeteorShowerLayer(
        location: Coordinate,
        time: ZonedDateTime,
        drawer: ICanvasDrawer
    ) = onDefault {
        val horizon = -10f
        val showers =
            astro.getVisibleMeteorShowers(location, time, if (drawBelowHorizon) null else horizon)
        val markers = showers.mapNotNull {
            val bitmap =
                bitmapLoader?.load(R.drawable.meteor_shower_radiant, drawer.dp(100f).toInt())
                    ?: return@mapNotNull null
            val alpha = if (it.second.altitude < horizon) 30 / belowHorizonAlphaDivisor else 30
            ARMarker(
                SphericalARPoint(
                    it.second.azimuth.value,
                    it.second.altitude,
                    isTrueNorth = true,
                    angularDiameter = 20f
                ),
                canvasObject = CanvasBitmap(bitmap, opacity = alpha),
                onFocusedFn = {
                    onMeteorShowerFocus(it.first)
                }
            )
        }
        meteorShowerLayer.setMarkers(markers)
    }

    private fun shouldDraw(altitude: Float): Boolean {
        return drawBelowHorizon || altitude >= 0
    }

    private fun getMarkersAboveHorizon(points: List<ARMarker>): List<List<ARMarker>> {
        val lines = mutableListOf<List<ARMarker>>()
        var currentLine = mutableListOf<ARMarker>()
        points.forEach {
            val point = it.point as SphericalARPoint
            if (point.coordinate.elevation > 0) {
                currentLine.add(it)
            } else {
                if (currentLine.isNotEmpty()) {
                    lines.add(currentLine)
                    currentLine = mutableListOf()
                }
            }
        }
        if (currentLine.isNotEmpty()) {
            lines.add(currentLine)
        }
        return lines
    }

    override suspend fun pickGuidanceTarget(view: AugmentedRealityView): ARGuidanceTarget? {
        val guidancePicker = AstronomyGuidanceTargetPicker(
            astro,
            drawBelowHorizon,
            drawStars,
            drawLowBrightnessObjects
        ) {
            timeOverride ?: ZonedDateTime.now()
        }
        return guidancePicker.pick(view)
    }
}
