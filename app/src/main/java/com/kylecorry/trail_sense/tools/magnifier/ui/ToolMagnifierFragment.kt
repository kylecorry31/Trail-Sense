package com.kylecorry.trail_sense.tools.magnifier.ui

import android.widget.ImageButton
import android.widget.ImageView
import androidx.core.view.isVisible
import com.kylecorry.andromeda.permissions.Permissions
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.extensions.TrailSenseReactiveFragment
import com.kylecorry.trail_sense.shared.extensions.onTopInset
import com.kylecorry.trail_sense.shared.extensions.usePauseEffect
import com.kylecorry.trail_sense.shared.extensions.useResumeEffect
import com.kylecorry.trail_sense.shared.permissions.alertNoCameraPermission
import com.kylecorry.trail_sense.shared.permissions.requestCamera
import com.kylecorry.trail_sense.shared.views.CameraView

class ToolMagnifierFragment : TrailSenseReactiveFragment(R.layout.fragment_tool_magnifier) {

    override fun update() {
        val context = useAndroidContext()
        val cameraView = useView<CameraView>(R.id.camera)
        val frozenFrameView = useView<ImageView>(R.id.frozen_frame)
        val freezeBtn = useView<ImageButton>(R.id.freeze_btn)
        val focusToggleBtn = useView<ImageButton>(R.id.focus_toggle_btn)

        val (isCameraEnabled, setIsCameraEnabled) = useState(false)
        val wasPermissionRequested = useRef(false)
        val (isFrozen, setIsFrozen) = useState(false)
        val (isCloseUpFocus, setIsCloseUpFocus) = useState(false)
        val (hasFrozenBitmap, setHasFrozenBitmap) = useState(false)

        useResumeEffect(context) {
            setIsCameraEnabled(Permissions.isCameraEnabled(context))

            if (!wasPermissionRequested.current) {
                wasPermissionRequested.current = true
                requestCamera {
                    setIsCameraEnabled(it)
                    if (!it) {
                        alertNoCameraPermission()
                    }
                }
            }
        }

        useEffect(cameraView) {
            cameraView.onTopInset { top -> cameraView.setControlsTopInset(top) }
        }

        useEffect(isCameraEnabled, resetOnResume, hasFrozenBitmap) {
            if (isCameraEnabled && !hasFrozenBitmap) {
                cameraView.defaultZoomRatio = 2f
                cameraView.minZoomRatio = 1f
                cameraView.setShowTorch(true)
                cameraView.start(
                    readFrames = false,
                    preferBackCamera = true,
                    shouldStabilizePreview = false
                )
            } else {
                cameraView.stop()
            }
        }

        usePauseEffect(cameraView) {
            cameraView.stop()
        }

        useEffect(isCloseUpFocus, isCameraEnabled) {
            if (isCloseUpFocus) {
                cameraView.setFocus(0f)
            } else {
                cameraView.setFocus(null)
            }
            focusToggleBtn.setImageResource(
                if (isCloseUpFocus) R.drawable.ic_magnifier else R.drawable.ic_focus_auto
            )
        }

        useEffect(frozenFrameView, cameraView, focusToggleBtn, isFrozen) {
            if (isFrozen) {
                focusToggleBtn.isVisible = false
                val bitmap = cameraView.previewImage
                if (bitmap != null) {
                    frozenFrameView.setImageBitmap(bitmap)
                    frozenFrameView.isVisible = true
                    setHasFrozenBitmap(true)
                } else {
                    setIsFrozen(false)
                }
            } else {
                focusToggleBtn.isVisible = true
                frozenFrameView.isVisible = false
                frozenFrameView.setImageBitmap(null)
                setHasFrozenBitmap(false)
            }
            freezeBtn.setImageResource(
                if (isFrozen) R.drawable.ic_baseline_play_arrow_24 else R.drawable.ic_pause
            )
        }

        useEffect(frozenFrameView){
            frozenFrameView.setOnTouchListener { _, _ -> true }
        }

        useEffect(freezeBtn, isFrozen) {
            freezeBtn.setOnClickListener {
                setIsFrozen(!isFrozen)
            }
        }

        useEffect(focusToggleBtn, isCloseUpFocus) {
            focusToggleBtn.setOnClickListener {
                setIsCloseUpFocus(!isCloseUpFocus)
            }
        }
    }
}
