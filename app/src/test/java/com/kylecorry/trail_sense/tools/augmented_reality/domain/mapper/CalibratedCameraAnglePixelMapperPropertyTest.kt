package com.kylecorry.trail_sense.tools.augmented_reality.domain.mapper

import android.graphics.Rect
import android.graphics.RectF
import com.kylecorry.andromeda.camera.ICamera
import com.kylecorry.andromeda.camera.ZoomInfo
import com.kylecorry.lynx.checkThat
import com.kylecorry.lynx.edgeCaseFloat
import com.kylecorry.lynx.edgeCaseInt
import com.kylecorry.lynx.everySample
import com.kylecorry.sol.math.Range
import com.kylecorry.sol.math.arithmetic.Arithmetic
import com.kylecorry.sol.math.geometry.Size
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.mock
import kotlin.random.Random

/**
 * Converting between real world angles and screen pixels using the camera's calibration.
 * Generated: calibrations, sensor sizes and rotations, preview positions on the screen, zoom
 * levels, and angles in front of the camera. Distortion correction is off, since it has no inverse.
 */
class CalibratedCameraAnglePixelMapperPropertyTest {

    private data class Case(
        val rotation: Int,
        // fx, fy, cx, cy
        val calibration: List<Float>,
        val sensorLeft: Int,
        val sensorTop: Int,
        val sensorWidth: Int,
        val sensorHeight: Int,
        val previewCenterX: Float,
        val previewCenterY: Float,
        val previewWidth: Float,
        val previewHeight: Float,
        val zoom: Float,
        val bearing: Float,
        val altitude: Float
    )

    private fun Random.case(): Case {
        val sensorWidth = edgeCaseInt(500..8000)
        val sensorHeight = edgeCaseInt(500..8000)
        return Case(
            rotation = listOf(0, 90, 180, 270).random(this),
            calibration = listOf(
                edgeCaseFloat(500f, 8000f),
                edgeCaseFloat(500f, 8000f),
                edgeCaseFloat(0f, sensorWidth.toFloat()),
                edgeCaseFloat(0f, sensorHeight.toFloat())
            ),
            sensorLeft = edgeCaseInt(0..100),
            sensorTop = edgeCaseInt(0..100),
            sensorWidth = sensorWidth,
            sensorHeight = sensorHeight,
            previewCenterX = edgeCaseFloat(-2000f, 2000f),
            previewCenterY = edgeCaseFloat(-2000f, 2000f),
            previewWidth = edgeCaseFloat(100f, 4000f),
            previewHeight = edgeCaseFloat(100f, 4000f),
            zoom = edgeCaseFloat(1f, 10f),
            // Stops short of 90 degrees, where the pixel goes to infinity
            bearing = edgeCaseFloat(-80f, 80f),
            altitude = edgeCaseFloat(-80f, 80f)
        )
    }

    // The mocks read from the current case, so that they are only created once
    private lateinit var current: Case

    private val sensor = mock<Rect>(stubOnly = true) {
        on { width() } doAnswer { current.sensorWidth }
        on { height() } doAnswer { current.sensorHeight }
    }

    private val preview = mock<RectF>(stubOnly = true) {
        on { centerX() } doAnswer { current.previewCenterX }
        on { centerY() } doAnswer { current.previewCenterY }
        on { width() } doAnswer { current.previewWidth }
        on { height() } doAnswer { current.previewHeight }
    }

    private val camera = mock<ICamera>(stubOnly = true) {
        on { zoom } doAnswer { ZoomInfo(current.zoom, 0f, Range(1f, 10f)) }
        on { sensorRotation } doAnswer { current.rotation.toFloat() }
        on { getIntrinsicCalibration(any(), any()) } doAnswer { current.calibration.toFloatArray() }
        on { getActiveArraySize(any()) } doAnswer { sensor }
    }

    @Test
    fun `an angle converted to a pixel converts back to the same angle`() {
        checkThat(everySample { case() }).satisfies { case ->
            current = case
            sensor.left = case.sensorLeft
            sensor.top = case.sensorTop
            sensor.right = case.sensorLeft + case.sensorWidth
            sensor.bottom = case.sensorTop + case.sensorHeight
            val mapper = CalibratedCameraAnglePixelMapper(camera)
            val fieldOfView = Size(60f, 45f)

            val pixel = mapper.getPixel(case.bearing, case.altitude, preview, fieldOfView)
            val angle = mapper.getAngle(pixel.x, pixel.y, preview, fieldOfView)

            // Degrees, allowing for the loss of precision in Float pixel coordinates
            Arithmetic.isCloseTo(angle.x, case.bearing, 0.1f) &&
                    Arithmetic.isCloseTo(angle.y, case.altitude, 0.1f)
        }
    }
}
