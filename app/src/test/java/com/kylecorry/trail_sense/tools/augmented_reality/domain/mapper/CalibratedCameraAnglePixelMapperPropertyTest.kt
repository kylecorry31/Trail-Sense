package com.kylecorry.trail_sense.tools.augmented_reality.domain.mapper

import android.graphics.Rect
import android.graphics.RectF
import com.kylecorry.andromeda.camera.ICamera
import com.kylecorry.andromeda.camera.ZoomInfo
import com.kylecorry.lynx.anyFloat
import com.kylecorry.lynx.anyInt
import com.kylecorry.lynx.anyOf
import com.kylecorry.lynx.anyValue
import com.kylecorry.lynx.checkThat
import com.kylecorry.lynx.value
import com.kylecorry.sol.math.Range
import com.kylecorry.sol.math.arithmetic.Arithmetic
import com.kylecorry.sol.math.geometry.Size
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.mock

/**
 * Converting between real world angles and screen pixels using the camera's calibration.
 * Generated: calibrations, sensor sizes and rotations, preview positions on the screen, zoom
 * levels, and angles in front of the camera. Distortion correction is off, since it has no inverse.
 */
class CalibratedCameraAnglePixelMapperPropertyTest {

    private data class CameraSetup(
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

    private fun anyCameraSetup() = anyValue {
        val sensorWidth = anyInt(500, 8000).value
        val sensorHeight = anyInt(500, 8000).value
        CameraSetup(
            rotation = anyOf(0, 90, 180, 270).value,
            calibration = listOf(
                anyFloat(500f, 8000f).value,
                anyFloat(500f, 8000f).value,
                anyFloat(0f, sensorWidth.toFloat()).value,
                anyFloat(0f, sensorHeight.toFloat()).value
            ),
            sensorLeft = anyInt(0, 100).value,
            sensorTop = anyInt(0, 100).value,
            sensorWidth = sensorWidth,
            sensorHeight = sensorHeight,
            previewCenterX = anyFloat(-2000f, 2000f).value,
            previewCenterY = anyFloat(-2000f, 2000f).value,
            previewWidth = anyFloat(100f, 4000f).value,
            previewHeight = anyFloat(100f, 4000f).value,
            zoom = anyFloat(1f, 10f).value,
            // Stops short of 90 degrees, where the pixel goes to infinity
            bearing = anyFloat(-80f, 80f).value,
            altitude = anyFloat(-80f, 80f).value
        )
    }

    // The mocks read from the current case, so that they are only created once
    private lateinit var current: CameraSetup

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
        checkThat(anyCameraSetup()).satisfies { case ->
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
