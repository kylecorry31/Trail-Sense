package com.kylecorry.trail_sense.tools.packs.ui

import androidx.lifecycle.withResumed
import androidx.navigation.fragment.findNavController
import com.kylecorry.andromeda.core.math.DecimalFormatter
import com.kylecorry.andromeda.core.ui.useService
import com.kylecorry.andromeda.fragments.useArgument
import com.kylecorry.sol.units.WeightUnits
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.databinding.FragmentCreateItemBinding
import com.kylecorry.trail_sense.main.getAppService
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.shared.extensions.Loaded
import com.kylecorry.trail_sense.shared.extensions.TrailSenseReactiveFragment
import com.kylecorry.trail_sense.shared.extensions.launchAction
import com.kylecorry.trail_sense.shared.extensions.useBinding
import com.kylecorry.trail_sense.shared.extensions.useClick
import com.kylecorry.trail_sense.shared.extensions.useLoaded
import com.kylecorry.trail_sense.shared.extensions.useRender
import com.kylecorry.trail_sense.shared.extensions.useUnsavedChangesPrompt
import com.kylecorry.trail_sense.tools.packs.domain.ItemCategory
import com.kylecorry.trail_sense.tools.packs.domain.PackItem
import com.kylecorry.trail_sense.tools.packs.infrastructure.PackRepo
import com.kylecorry.trail_sense.tools.packs.ui.mappers.ItemCategoryStringMapper

class CreateItemFragment : TrailSenseReactiveFragment(R.layout.fragment_create_item) {

    private val packRepo by lazy { PackRepo.getInstance(requireContext()) }

    override fun update() {
        val binding = useBinding(FragmentCreateItemBinding::bind)

        val context = useAndroidContext()
        val formatter = useService<FormatService>()
        val prefs = useService<UserPreferences>()
        val packId = useArgument<Long>("pack_id") ?: 0L
        val itemId = useArgument<Long>("edit_item_id") ?: 0L

        val defaultCategory = useMemo(prefs) { prefs.packs.lastItemCategory }
        val defaultWeightUnit = useMemo(prefs) { prefs.packs.lastItemWeightUnit }
        val categoryNames = useMemo(context) {
            val names = ItemCategoryStringMapper(context)
            ItemCategory.entries.map { it to names.getString(it) }.sortedBy { it.second }
        }
        val categories = categoryNames.map { it.first }

        val loadedItem = useLoaded(itemId) { if (itemId != 0L) packRepo.getItem(itemId) else null }
        val editingItem = (loadedItem as? Loaded.Ready)?.value
        val isSaving = useRef(false)

        useRender(categoryNames) {
            binding.itemWeightInput.units = formatter.sortWeightUnits(WeightUnits.entries)
            binding.itemWeightInput.showPoundsAndOunces = true
            binding.categorySpinner.setItems(categoryNames.map { it.second })
            binding.categorySpinner.setHint(getString(R.string.category))
            if (itemId == 0L) {
                binding.categorySpinner.setSelection(categories.indexOf(defaultCategory))
                defaultWeightUnit?.let { binding.itemWeightInput.unit = it }
            }
        }

        useRender(editingItem) {
            it?.let { renderItem(binding, it, categories, defaultWeightUnit) }
        }

        useClick(binding.createBtn, loadedItem as? Loaded.Ready) {
            if (!isSaving.current) {
                isSaving.current = true
                val form = readForm(binding, categories)
                saveItem(form.toItem(packId, it.value), binding.itemWeightInput.unit)
            }
        }

        useUnsavedChangesPrompt(editingItem) {
            readForm(binding, categories).hasChanges(editingItem, defaultCategory)
        }
    }

    private fun renderItem(
        binding: FragmentCreateItemBinding,
        item: PackItem,
        categories: List<ItemCategory>,
        defaultWeightUnit: WeightUnits?
    ) {
        binding.createItemTitle.title.text = getString(R.string.edit_item_title)
        binding.nameEdit.text = item.name
        binding.countEdit.setText(DecimalFormatter.format(item.amount, 4, false))
        binding.desiredAmountEdit.setText(DecimalFormatter.format(item.desiredAmount, 4, false))
        binding.categorySpinner.setSelection(categories.indexOf(item.category))
        binding.itemWeightInput.value = item.weight
        binding.optionalSwitch.isChecked = item.isOptional
        if (item.weight == null) {
            binding.itemWeightInput.unit = defaultWeightUnit ?: binding.itemWeightInput.units.firstOrNull()
        }
    }

    private fun readForm(binding: FragmentCreateItemBinding, categories: List<ItemCategory>): PackItemForm {
        return PackItemForm(
            binding.nameEdit.text?.toString().orEmpty(),
            binding.countEdit.text?.toString().orEmpty(),
            binding.desiredAmountEdit.text?.toString().orEmpty(),
            categories[binding.categorySpinner.selectedItemPosition],
            binding.itemWeightInput.value,
            binding.optionalSwitch.isChecked
        )
    }

    private fun saveItem(item: PackItem, weightUnit: WeightUnits?) = launchAction {
        val prefs = getAppService<UserPreferences>().packs
        prefs.lastItemCategory = item.category
        weightUnit?.let { prefs.lastItemWeightUnit = it }
        packRepo.addItem(item)
        withResumed { findNavController().popBackStack() }
    }
}
