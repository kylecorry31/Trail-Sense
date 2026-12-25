package com.kylecorry.trail_sense.tools.packs.ui

import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import androidx.lifecycle.withResumed
import androidx.navigation.fragment.findNavController
import com.kylecorry.andromeda.alerts.toast
import com.kylecorry.andromeda.core.tryOrNothing
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.databinding.FragmentPackListBinding
import com.kylecorry.trail_sense.shared.extensions.TrailSenseReactiveFragment
import com.kylecorry.trail_sense.shared.extensions.askForText
import com.kylecorry.trail_sense.shared.extensions.confirm
import com.kylecorry.trail_sense.shared.extensions.launchAction
import com.kylecorry.trail_sense.shared.extensions.useBackPressedCallback
import com.kylecorry.trail_sense.shared.extensions.useBinding
import com.kylecorry.trail_sense.shared.extensions.useLiveData
import com.kylecorry.trail_sense.shared.extensions.useRender
import com.kylecorry.trail_sense.tools.packs.domain.Pack
import com.kylecorry.trail_sense.tools.packs.infrastructure.PackRepo
import com.kylecorry.trail_sense.tools.packs.ui.commands.ExportPackingListCommand
import com.kylecorry.trail_sense.tools.packs.ui.commands.ImportPackingListCommand
import com.kylecorry.trail_sense.tools.packs.ui.mappers.PackAction
import com.kylecorry.trail_sense.tools.packs.ui.mappers.PackListItemMapper

class PackListFragment : TrailSenseReactiveFragment(R.layout.fragment_pack_list) {

    private val packRepo by lazy { PackRepo.getInstance(requireContext()) }

    override fun update() {
        val binding = useBinding(FragmentPackListBinding::bind)

        val packs = useLiveData(useMemo { packRepo.getPacks() }) { it }
        val screen = useMemo(packs) { PackListScreen.from(packs) }

        useEffect(binding) {
            binding.createMenu.setOverlay(binding.overlayMask)
            binding.createMenu.fab = binding.addBtn
            binding.createMenu.hideOnMenuOptionSelected = true
            binding.createMenu.setOnMenuItemClickListener {
                when (it.itemId) {
                    R.id.action_import_packing_list -> ImportPackingListCommand(this).execute()
                    R.id.action_create_packing_list -> createPack()
                }
                true
            }
        }

        useBackPressedCallback(binding) {
            val wasOpen = binding.createMenu.isVisible
            binding.createMenu.hide()
            wasOpen
        }

        useRender(screen) {
            if (it is PackListScreen.Ready) {
                binding.packList.emptyView = binding.emptyText
                binding.packList.setItems(it.packs, PackListItemMapper(requireContext(), ::handlePackAction))
            }
        }
    }

    private fun handlePackAction(pack: Pack, action: PackAction) {
        when (action) {
            PackAction.Rename -> renamePack(pack)
            PackAction.Copy -> copyPack(pack)
            PackAction.Delete -> deletePack(pack)
            PackAction.Open -> openPack(pack.id)
            PackAction.Export -> ExportPackingListCommand(this).execute(pack)
            PackAction.ClearAmounts -> clearPackedAmounts(pack)
        }
    }

    private fun createPack() = launchAction {
        val name = askForText(getString(R.string.new_packing_list), getString(R.string.name)) ?: return@launchAction
        val packId = packRepo.addPack(Pack(0, name))
        withResumed { openPack(packId) }
    }

    private fun copyPack(pack: Pack) = launchAction {
        val name = askForText(getString(R.string.new_packing_list), getString(R.string.name)) ?: return@launchAction
        val packId = packRepo.copyPack(pack, Pack(0, name))
        withResumed { openPack(packId) }
    }

    private fun renamePack(pack: Pack) = launchAction {
        val name = askForText(getString(R.string.rename), getString(R.string.name), pack.name) ?: return@launchAction
        packRepo.addPack(pack.copy(name = name))
    }

    private fun deletePack(pack: Pack) = launchAction {
        if (confirm(getString(R.string.delete_pack), pack.name)) {
            packRepo.deletePack(pack)
        }
    }

    private fun clearPackedAmounts(pack: Pack) = launchAction {
        if (confirm(getString(R.string.clear_amounts), getString(R.string.action_inventory_clear_confirm))) {
            packRepo.clearPackedAmounts(pack.id)
            toast(getString(R.string.packed_amounts_cleared))
        }
    }

    private fun openPack(packId: Long) {
        tryOrNothing {
            findNavController().navigate(R.id.action_pack_to_pack_items, bundleOf("pack_id" to packId))
        }
    }
}
