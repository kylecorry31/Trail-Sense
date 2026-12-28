package com.kylecorry.trail_sense.shared.camera

import android.annotation.SuppressLint
import android.content.DialogInterface
import android.os.Bundle
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.camera.view.PreviewView
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updateLayoutParams
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.LifecycleOwner
import com.kylecorry.andromeda.fragments.BoundFullscreenDialogFragment
import com.kylecorry.andromeda.fragments.inBackground
import com.kylecorry.andromeda.fragments.observe
import com.kylecorry.luna.concurrency.CoroutineQueueRunner
import com.kylecorry.trail_sense.databinding.FragmentSightingCompassSheetBinding
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.shared.sensors.SensorService
import kotlinx.coroutines.Dispatchers

class SightingCompassBottomSheetFragment :
    BoundFullscreenDialogFragment<FragmentSightingCompassSheetBinding>() {

    private val requestKey by lazy { requireArguments().getString(ARG_REQUEST_KEY, "") }
    private val isRestorable by lazy { requireArguments().getBoolean(ARG_IS_RESTORABLE) }
    private val formatter by lazy { FormatService.getInstance(requireContext()) }

    private var bearing: Float? = null
        set(value) {
            field = value
            if (isBound) {
                updateUI()
            }
        }

    private val fovRunner = CoroutineQueueRunner(1, dispatcher = Dispatchers.Default)

    @SuppressLint("UnsafeOptInUsageError")
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        // WHY: The view which opened a recreated sheet may be gone, so nothing would get the bearing
        if (savedInstanceState != null && !isRestorable) {
            dismiss()
            return
        }

        val compass = SensorService(requireContext()).getCompass()
        observe(compass) { bearing = compass.rawBearing }

        val volumeKeys = listOf(KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.KEYCODE_VOLUME_UP)
        dialog?.setOnKeyListener { _, keyCode, event ->
            if (!volumeKeys.contains(keyCode) || event.action != KeyEvent.ACTION_DOWN) {
                return@setOnKeyListener false
            }
            confirmBearing()
            true
        }

        dialog?.setOnCancelListener { onSelect(null) }

        binding.camera.setScaleType(PreviewView.ScaleType.FIT_CENTER)
        binding.camera.start(
            lifecycleOwner = this,
            readFrames = false,
            shouldStabilizePreview = false
        )

        binding.toolTitle.rightButton.setOnClickListener {
            onSelect(null)
            dismiss()
        }

        binding.captureButton.setOnClickListener {
            confirmBearing()
        }

        ViewCompat.setOnApplyWindowInsetsListener(binding.root) { v, windowInsets ->
            val insets = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.updateLayoutParams<ViewGroup.MarginLayoutParams> {
                topMargin = insets.top
                bottomMargin = insets.bottom
                leftMargin = insets.left
                rightMargin = insets.right
            }
            windowInsets
        }

        updateUI()
    }

    private fun onSelect(bearing: Float?) {
        parentFragmentManager.setFragmentResult(
            requestKey,
            Bundle().apply { bearing?.let { putFloat(RESULT_BEARING, it) } }
        )
    }

    private fun updateUI() {
        inBackground {
            fovRunner.enqueue {
                if (!isBound) {
                    return@enqueue
                }
                val minimumFOV = 5f
                binding.linearCompass.range = binding.camera.fov.first.coerceAtLeast(minimumFOV)
            }
        }

        binding.toolTitle.title.text = bearing?.let { formatter.formatDegrees(it) } ?: ""
        binding.linearCompass.azimuth = bearing ?: 0f
    }

    private fun confirmBearing() {
        onSelect(bearing)
        dismiss()
    }

    override fun onDestroyView() {
        if (isBound) {
            binding.camera.stop()
        }
        fovRunner.cancel()
        super.onDestroyView()
    }

    override fun onDismiss(dialog: DialogInterface) {
        super.onDismiss(dialog)
        binding.camera.stop()
    }

    override fun generateBinding(
        layoutInflater: LayoutInflater,
        container: ViewGroup?
    ): FragmentSightingCompassSheetBinding {
        return FragmentSightingCompassSheetBinding.inflate(layoutInflater, container, false)
    }

    companion object {
        private const val ARG_REQUEST_KEY = "request_key"
        private const val ARG_IS_RESTORABLE = "is_restorable"
        private const val RESULT_BEARING = "bearing"

        /**
         * @param isRestorable false to close the sheet when the activity is recreated
         */
        fun create(requestKey: String, isRestorable: Boolean): SightingCompassBottomSheetFragment {
            return SightingCompassBottomSheetFragment().apply {
                arguments = Bundle().apply {
                    putString(ARG_REQUEST_KEY, requestKey)
                    putBoolean(ARG_IS_RESTORABLE, isRestorable)
                }
            }
        }

        fun setOnSelectListener(
            activity: FragmentActivity,
            lifecycleOwner: LifecycleOwner,
            requestKey: String,
            onSelect: (bearing: Float?) -> Unit
        ) {
            activity.supportFragmentManager.setFragmentResultListener(
                requestKey,
                lifecycleOwner
            ) { _, result ->
                onSelect(
                    if (result.containsKey(RESULT_BEARING)) {
                        result.getFloat(RESULT_BEARING)
                    } else {
                        null
                    }
                )
            }
        }
    }
}
