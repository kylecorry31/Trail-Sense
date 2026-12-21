package com.kylecorry.trail_sense.tools.beacons.ui

import android.content.res.ColorStateList
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.activity.OnBackPressedCallback
import androidx.core.os.BundleCompat
import androidx.core.view.isVisible
import androidx.core.widget.TextViewCompat
import androidx.navigation.fragment.findNavController
import com.kylecorry.luna.concurrency.onIO
import com.kylecorry.luna.concurrency.onMain
import com.kylecorry.andromeda.core.system.GeoUri
import com.kylecorry.andromeda.core.system.Resources
import com.kylecorry.andromeda.core.ui.setCompoundDrawables
import com.kylecorry.andromeda.fragments.BoundFragment
import com.kylecorry.andromeda.fragments.inBackground
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.databinding.FragmentCreateBeaconBinding
import com.kylecorry.trail_sense.main.getAppService
import com.kylecorry.trail_sense.shared.CustomUiUtils
import com.kylecorry.trail_sense.shared.DistanceUtils
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.shared.extensions.promptIfUnsavedChanges
import com.kylecorry.trail_sense.shared.io.FileSubsystem
import com.kylecorry.trail_sense.tools.beacons.domain.Beacon
import com.kylecorry.trail_sense.tools.beacons.infrastructure.BeaconPickers
import com.kylecorry.trail_sense.tools.beacons.infrastructure.persistence.BeaconService
import com.kylecorry.trail_sense.tools.beacons.ui.form.CreateBeaconData
import com.kylecorry.trail_sense.tools.beacons.ui.form.CreateBeaconForm
import com.kylecorry.trail_sense.tools.beacons.ui.form.DoesBeaconFormDataHaveChanges
import com.kylecorry.trail_sense.tools.beacons.ui.form.IsBeaconFormDataComplete

class PlaceBeaconFragment : BoundFragment<FragmentCreateBeaconBinding>() {

    private val beaconService by lazy { BeaconService(requireContext()) }

    private val formatter by lazy { FormatService.getInstance(requireContext()) }
    private val prefs by lazy { UserPreferences(requireContext()) }
    private val units by lazy { prefs.baseDistanceUnits }

    private lateinit var backCallback: OnBackPressedCallback

    private var editingBeaconId: Long? = null
    private var initialLocation: GeoUri? = null

    private val isComplete = IsBeaconFormDataComplete()
    private var hasChanges = DoesBeaconFormDataHaveChanges(CreateBeaconData.empty)

    private val form = CreateBeaconForm()
    private val files = getAppService<FileSubsystem>()
    private var originalImages = emptyList<String>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val beaconId = arguments?.getLong("edit_beacon") ?: 0L
        val groupId = arguments?.getLong("initial_group") ?: 0L
        initialLocation = BundleCompat.getParcelable(
            arguments ?: Bundle(), "initial_location",
            GeoUri::class.java
        )

        editingBeaconId = beaconId.takeIf { it != 0L }

        form.updateData(form.data.copy(groupId = groupId.takeIf { it != 0L }))
    }

    private fun setEditingBeaconValues(beacon: Beacon) {
        val data = CreateBeaconData.from(beacon)
        hasChanges = DoesBeaconFormDataHaveChanges(data)
        originalImages = data.images
        fill(data)
    }

    private fun loadExistingBeacon() {
        editingBeaconId?.let {
            inBackground {
                val beacon = onIO {
                    beaconService.getBeacon(it)
                }

                onMain {
                    beacon?.let(::setEditingBeaconValues)
                }
            }
        }
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        form.bind(binding)
        binding.beaconPhotos.setOnPhotosChangedListener(this::onPhotosChanged)
        binding.beaconPhotos.setPhotos(form.data.images)
        updateIcon()
        updateColor()
        updateBeaconGroupName()
        loadExistingBeacon()

        initialLocation?.let {
            val data = CreateBeaconData.from(it).copy(groupId = form.data.groupId)
            fill(data)
            updateSubmitButton()
        }

        if (editingBeaconId == null) {
            val defaultColor = prefs.beacons.defaultBeaconColor
            form.onColorChanged(defaultColor)
            updateColor()
            hasChanges =
                DoesBeaconFormDataHaveChanges(CreateBeaconData.empty.copy(color = defaultColor))
        }

        binding.beaconName.setOnTextFocusChangeListener { hasFocus ->
            if (!hasFocus) {
                binding.beaconName.setError(
                    if (hasValidName()) null else getString(R.string.beacon_invalid_name)
                )
            }
        }

        binding.beaconLocation.setOnAutoLocationClickListener { autofillElevationIfEmpty() }
        binding.beaconLocation.setOnBeaconSelectedListener { autofillElevationIfEmpty() }

        form.setOnDataChangeListener {
            updateSubmitButton()
        }

        binding.beaconColorPicker.setOnClickListener {
            CustomUiUtils.pickColor(
                requireContext(),
                form.data.color,
                getString(R.string.color)
            ) {
                if (it != null) {
                    form.onColorChanged(it)
                    updateColor()
                }
            }
        }

        binding.beaconIconPicker.setOnClickListener {
            CustomUiUtils.pickBeaconIcon(
                requireContext(),
                form.data.icon,
                getString(R.string.icon)
            ) {
                if (it != null) {
                    form.onIconChanged(it)
                    updateIcon()
                }
            }
        }

        binding.beaconGroupPicker.setOnClickListener {
            inBackground {
                val result = BeaconPickers.pickGroup(
                    requireContext(),
                    initialGroup = form.data.groupId
                )
                if (result.first) {
                    return@inBackground
                }
                form.onGroupChanged(result.second?.id)
                updateBeaconGroupName()
            }
        }

        backCallback = promptIfUnsavedChanges { hasChanges.isSatisfiedBy(form.data) }

        binding.createBeaconTitle.rightButton.setOnClickListener { onSubmit() }

        binding.distanceAway.units = formatter.sortDistanceUnits(DistanceUtils.hikingDistanceUnits)
    }

    override fun onResume() {
        super.onResume()
        binding.bearingTo.start()
    }

    override fun onPause() {
        binding.beaconElevation.pause()
        binding.beaconLocation.pause()
        binding.bearingTo.stop()
        super.onPause()
    }

    private fun onPhotosChanged(images: List<String>) {
        val discarded = form.data.images - images.toSet() - originalImages.toSet()
        inBackground {
            onIO { discarded.forEach { files.delete(it) } }
        }
        form.onImagesChanged(images)
        binding.beaconPhotos.setPhotos(images)
    }

    private fun autofillElevationIfEmpty() {
        if (binding.beaconElevation.elevation == null) {
            binding.beaconElevation.autofill()
        }
    }

    private fun updateSubmitButton() {
        binding.createBeaconTitle.rightButton.isVisible =
            isComplete.isSatisfiedBy(form.data)
    }

    private fun hasValidName(): Boolean {
        return form.data.name.isNotBlank()
    }

    private fun updateColor() {
        TextViewCompat.setCompoundDrawableTintList(
            binding.beaconColorPicker,
            ColorStateList.valueOf(form.data.color.color)
        )
    }

    private fun updateIcon() {
        binding.beaconIconPicker.setCompoundDrawables(
            Resources.dp(requireContext(), 24f).toInt(),
            left = form.data.icon?.icon ?: R.drawable.bubble
        )
    }

    private fun updateBeaconGroupName() {
        val parent = form.data.groupId
        inBackground {
            val name = onIO {
                if (parent == null) {
                    getString(R.string.no_group)
                } else {
                    beaconService.getGroup(parent)?.name ?: ""
                }
            }

            onMain {
                binding.beaconGroupPicker.text = name
            }
        }
    }

    override fun generateBinding(
        layoutInflater: LayoutInflater,
        container: ViewGroup?
    ): FragmentCreateBeaconBinding {
        return FragmentCreateBeaconBinding.inflate(layoutInflater, container, false)
    }

    private fun fill(data: CreateBeaconData) {
        form.updateData(data)
        binding.beaconName.text = data.name
        binding.beaconLocation.coordinate = data.coordinate
        binding.beaconElevation.elevation = data.elevation?.convertTo(units)
        binding.comment.setText(data.notes)
        binding.beaconPhotos.setPhotos(data.images)
        updateBeaconGroupName()
        updateColor()
        updateIcon()
    }

    private fun onSubmit() {
        val beacon = form.data.toBeacon() ?: return
        inBackground {
            onIO {
                beaconService.add(beacon)
            }

            onMain {
                backCallback.remove()
                findNavController().navigateUp()
            }
        }
    }
}
