package com.kylecorry.trail_sense.shared.camera

import android.annotation.SuppressLint
import android.content.DialogInterface
import android.net.Uri
import android.os.Bundle
import android.util.Size
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.camera.core.ImageCapture
import androidx.camera.view.PreviewView
import androidx.core.net.toUri
import androidx.core.os.BundleCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.core.view.updateLayoutParams
import androidx.exifinterface.media.ExifInterface
import androidx.fragment.app.Fragment
import com.kylecorry.andromeda.camera.ImageCaptureSettings
import com.kylecorry.andromeda.core.tryOrLog
import com.kylecorry.andromeda.fragments.BoundFullscreenDialogFragment
import com.kylecorry.andromeda.fragments.inBackground
import com.kylecorry.andromeda.fragments.observe
import com.kylecorry.andromeda.sense.orientation.DeviceOrientation
import com.kylecorry.luna.concurrency.onIO
import com.kylecorry.luna.concurrency.onMain
import com.kylecorry.trail_sense.databinding.FragmentPhotoImportSheetBinding
import com.kylecorry.trail_sense.shared.io.FileSubsystem
import com.kylecorry.trail_sense.shared.sensors.SensorService

class PhotoImportBottomSheetFragment :
    BoundFullscreenDialogFragment<FragmentPhotoImportSheetBinding>() {

    private val requestKey by lazy { requireArguments().getString(ARG_REQUEST_KEY, "") }
    private val resolution by lazy { requireArguments().getSize(ARG_RESOLUTION) }
    private val useZeroShutterLag by lazy {
        requireArguments().getBoolean(ARG_USE_ZERO_SHUTTER_LAG)
    }

    private var isCapturing = false

    private var orientation = DeviceOrientation.Orientation.Portrait

    @SuppressLint("UnsafeOptInUsageError")
    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)

        val orientationSensor = SensorService(requireContext()).getDeviceOrientationSensor()
        orientation = DeviceOrientation.Orientation.Portrait
        observe(orientationSensor) {
            val newOrientation = orientationSensor.orientation
            if (newOrientation == DeviceOrientation.Orientation.Landscape || newOrientation == DeviceOrientation.Orientation.LandscapeInverse) {
                orientation = newOrientation
            } else if (newOrientation == DeviceOrientation.Orientation.Portrait || newOrientation == DeviceOrientation.Orientation.PortraitInverse) {
                orientation = newOrientation
            }
        }

        val volumeKeys = listOf(KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.KEYCODE_VOLUME_UP)
        dialog?.setOnKeyListener { _, keyCode, event ->
            if (!volumeKeys.contains(keyCode) || event.action != KeyEvent.ACTION_DOWN) {
                return@setOnKeyListener false
            }
            takePhoto()
            true
        }

        dialog?.setOnCancelListener { onCapture(null) }

        binding.camera.setScaleType(PreviewView.ScaleType.FIT_CENTER)
        binding.camera.start(
            resolution,
            lifecycleOwner = this,
            readFrames = false,
            captureSettings = ImageCaptureSettings(
                captureMode = if (useZeroShutterLag) {
                    ImageCapture.CAPTURE_MODE_ZERO_SHUTTER_LAG
                } else if (resolution == null) {
                    ImageCapture.CAPTURE_MODE_MAXIMIZE_QUALITY
                } else {
                    ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY
                }
            )
        )

        binding.toolTitle.rightButton.setOnClickListener {
            onCapture(null)
            dismiss()
        }

        binding.captureButton.setOnClickListener {
            takePhoto()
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
    }

    private fun onCapture(uri: Uri?) {
        parentFragmentManager.setFragmentResult(
            requestKey,
            Bundle().apply { putParcelable(RESULT_URI, uri) }
        )
    }

    private fun takePhoto() {
        if (isCapturing) {
            return
        }
        isCapturing = true
        binding.captureButton.isInvisible = true
        binding.loadingIndicator.isVisible = true
        inBackground {
            val file = FileSubsystem.getInstance(requireContext()).createTemp("jpg")
            val success = onIO {
                val saved = binding.camera.capture(file)

                tryOrLog {
                    if (orientation != DeviceOrientation.Orientation.Portrait) {
                        val exif = ExifInterface(file)
                        exif.rotate(
                            when (orientation) {
                                DeviceOrientation.Orientation.PortraitInverse -> 180
                                DeviceOrientation.Orientation.Landscape -> 270
                                DeviceOrientation.Orientation.LandscapeInverse -> 90
                                else -> 0
                            }
                        )
                        exif.saveAttributes()
                    }
                }

                saved
            }
            onMain {
                if (!success) {
                    file.delete()
                    onCapture(null)
                } else {
                    onCapture(file.toUri())
                }
                dismiss()
            }
        }
    }

    override fun onDestroyView() {
        if (isBound) {
            binding.camera.stop()
        }
        super.onDestroyView()
    }

    override fun onDismiss(dialog: DialogInterface) {
        super.onDismiss(dialog)
        binding.camera.stop()
    }

    override fun generateBinding(
        layoutInflater: LayoutInflater,
        container: ViewGroup?
    ): FragmentPhotoImportSheetBinding {
        return FragmentPhotoImportSheetBinding.inflate(layoutInflater, container, false)
    }

    companion object {
        private const val ARG_REQUEST_KEY = "request_key"
        private const val ARG_RESOLUTION = "resolution"
        private const val ARG_USE_ZERO_SHUTTER_LAG = "use_zero_shutter_lag"
        private const val RESULT_URI = "uri"

        fun create(
            requestKey: String,
            resolution: Size? = null,
            useZeroShutterLag: Boolean = false
        ): PhotoImportBottomSheetFragment {
            return PhotoImportBottomSheetFragment().apply {
                arguments = Bundle().apply {
                    putString(ARG_REQUEST_KEY, requestKey)
                    putSize(ARG_RESOLUTION, resolution)
                    putBoolean(ARG_USE_ZERO_SHUTTER_LAG, useZeroShutterLag)
                }
            }
        }

        /**
         * Call this each time the fragment's view is created, so a photo which is taken after the
         * activity is recreated is still received
         */
        fun setOnCaptureListener(
            fragment: Fragment,
            requestKey: String,
            onCapture: (uri: Uri?) -> Unit
        ) {
            fragment.requireActivity().supportFragmentManager.setFragmentResultListener(
                requestKey,
                fragment.viewLifecycleOwner
            ) { _, result ->
                onCapture(BundleCompat.getParcelable(result, RESULT_URI, Uri::class.java))
            }
        }
    }
}
