package com.kylecorry.trail_sense.tools.packs.ui

import android.view.View
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import androidx.lifecycle.withResumed
import androidx.navigation.fragment.findNavController
import com.kylecorry.andromeda.core.ui.useService
import com.kylecorry.andromeda.fragments.useArgument
import com.kylecorry.andromeda.pickers.CoroutinePickers
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.databinding.FragmentItemListBinding
import com.kylecorry.trail_sense.main.getAppService
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.shared.Units
import com.kylecorry.trail_sense.shared.UserPreferences
import com.kylecorry.trail_sense.shared.extensions.TrailSenseReactiveFragment
import com.kylecorry.trail_sense.shared.extensions.askForText
import com.kylecorry.trail_sense.shared.extensions.confirm
import com.kylecorry.trail_sense.shared.extensions.launchAction
import com.kylecorry.trail_sense.shared.extensions.showMenu
import com.kylecorry.trail_sense.shared.extensions.useBinding
import com.kylecorry.trail_sense.shared.extensions.useClick
import com.kylecorry.trail_sense.shared.extensions.useLiveData
import com.kylecorry.trail_sense.shared.extensions.useRender
import com.kylecorry.trail_sense.shared.extensions.useSettings
import com.kylecorry.trail_sense.tools.packs.domain.Pack
import com.kylecorry.trail_sense.tools.packs.domain.PackItem
import com.kylecorry.trail_sense.tools.packs.domain.sort.PackItemSortMethod
import com.kylecorry.trail_sense.tools.packs.infrastructure.PackRepo
import com.kylecorry.trail_sense.tools.packs.ui.commands.ExportPackingListCommand
import com.kylecorry.trail_sense.tools.packs.ui.mappers.PackItemAction
import com.kylecorry.trail_sense.tools.packs.ui.mappers.PackItemListItemMapper

class PackItemListFragment : TrailSenseReactiveFragment(R.layout.fragment_item_list) {

    private val packRepo by lazy { PackRepo.getInstance(requireContext()) }

    override fun update() {
        val binding = useBinding(FragmentItemListBinding::bind)

        val formatter = useService<FormatService>()
        val packId = useArgument<Long>("pack_id") ?: 0L

        val pack = useLiveData(useMemo { packRepo.getPacks() }) { packs -> packs.firstOrNull { it.id == packId } }
        val items = useLiveData(useMemo(packId) { packRepo.getItemsFromPack(packId) }) { it }
        val settings = useSettings { PackItemListSettings(packs.packSort, weightUnits) }
        val screen = useMemo(pack, items, settings) { PackItemListScreen.from(pack, items, settings) }

        useClick(binding.addBtn) { openItemForm(packId) }
        useClick(binding.inventoryListTitle.rightButton, (screen as? PackItemListScreen.Ready)?.pack) {
            showPackMenu(binding.inventoryListTitle.rightButton, it)
        }

        useRender(screen) {
            if (it !is PackItemListScreen.Ready) {
                return@useRender
            }
            binding.inventoryListTitle.title.text = it.pack.name
            binding.itemWeightOverview.isVisible = it.packedWeight != null
            binding.totalPackedWeight.text = it.packedWeight?.let { weight ->
                formatter.formatWeight(weight, Units.getDecimalPlaces(weight.units), false)
            }
            binding.totalPercentPacked.text =
                getString(R.string.percent_packed, formatter.formatPercentage(it.percentPacked))
            binding.inventoryList.emptyView = binding.inventoryEmptyText
            binding.inventoryList.setItems(it.items, PackItemListItemMapper(requireContext(), ::handleAction))
        }
    }

    private fun showPackMenu(anchor: View, pack: Pack) {
        showMenu(
            anchor,
            R.string.sort to { changeSort() },
            R.string.rename to { renamePack(pack) },
            R.string.export to { ExportPackingListCommand(this).execute(pack) },
            R.string.delete to { deletePack(pack) },
            R.string.clear_amounts to { clearPackedAmounts(pack) }
        )
    }

    private fun handleAction(item: PackItem, action: PackItemAction) {
        when (action) {
            PackItemAction.Check -> toggleItem(item)
            PackItemAction.Add -> changeAmount(item, R.string.add) { item.amount + it }
            PackItemAction.Subtract -> changeAmount(item, R.string.subtract) { item.amount - it }
            PackItemAction.Edit -> openItemForm(item.packId, item.id)
            PackItemAction.Delete -> deleteItem(item)
        }
    }

    private fun changeSort() = launchAction {
        val preferences = getAppService<UserPreferences>().packs
        val sorts = PackItemSortMethod.entries
        val selected = CoroutinePickers.item(
            requireContext(),
            getString(R.string.sort),
            sorts.map { getSortTitle(it) },
            sorts.indexOf(preferences.packSort)
        ) ?: return@launchAction
        preferences.packSort = sorts[selected]
    }

    private fun renamePack(pack: Pack) = launchAction {
        val name = askForText(getString(R.string.rename), getString(R.string.name), pack.name) ?: return@launchAction
        packRepo.addPack(pack.copy(name = name))
    }

    private fun deletePack(pack: Pack) = launchAction {
        if (confirm(getString(R.string.delete_pack), pack.name)) {
            packRepo.deletePack(pack)
            withResumed { findNavController().popBackStack() }
        }
    }

    private fun clearPackedAmounts(pack: Pack) = launchAction {
        if (confirm(getString(R.string.clear_amounts), getString(R.string.action_inventory_clear_confirm))) {
            packRepo.clearPackedAmounts(pack.id)
        }
    }

    private fun toggleItem(item: PackItem) = launchAction {
        val amount = when {
            item.isFullyPacked -> 0.0
            item.desiredAmount == 0.0 -> 1.0
            else -> item.desiredAmount
        }
        packRepo.addItem(item.copy(amount = amount))
    }

    private fun changeAmount(item: PackItem, title: Int, getAmount: (change: Double) -> Double) = launchAction {
        val change = CoroutinePickers.number(
            requireContext(),
            getString(title),
            allowNegative = false,
            hint = getString(R.string.dialog_item_amount)
        ) ?: return@launchAction
        packRepo.addItem(item.copy(amount = getAmount(change.toDouble()).coerceAtLeast(0.0)))
    }

    private fun deleteItem(item: PackItem) = launchAction {
        if (confirm(getString(R.string.delete_packing_list_item), item.name)) {
            packRepo.deleteItem(item)
        }
    }

    private fun openItemForm(packId: Long, itemId: Long = 0L) {
        findNavController().navigate(
            R.id.action_action_inventory_to_createItemFragment,
            bundleOf("pack_id" to packId, "edit_item_id" to itemId)
        )
    }

    private fun getSortTitle(sort: PackItemSortMethod): String {
        return getString(
            when (sort) {
                PackItemSortMethod.Category -> R.string.category
                PackItemSortMethod.PercentPackedAscending -> R.string.pack_sort_percent_low_to_high
                PackItemSortMethod.PercentPackedDescending -> R.string.pack_sort_percent_high_to_low
                PackItemSortMethod.WeightAscending -> R.string.pack_sort_weight_low_to_high
                PackItemSortMethod.WeightDescending -> R.string.pack_sort_weight_high_to_low
            }
        )
    }
}
