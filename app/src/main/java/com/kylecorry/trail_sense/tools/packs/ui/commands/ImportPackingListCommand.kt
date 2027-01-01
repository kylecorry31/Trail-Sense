package com.kylecorry.trail_sense.tools.packs.ui.commands

import android.net.Uri
import android.os.Bundle
import androidx.navigation.fragment.findNavController
import com.kylecorry.andromeda.alerts.Alerts
import com.kylecorry.andromeda.alerts.toast
import com.kylecorry.andromeda.core.coroutines.BackgroundMinimumState
import com.kylecorry.andromeda.fragments.AndromedaFragment
import com.kylecorry.andromeda.fragments.inBackground
import com.kylecorry.andromeda.pickers.CoroutinePickers
import com.kylecorry.luna.concurrency.onIO
import com.kylecorry.trail_sense.R
import com.kylecorry.trail_sense.shared.commands.Command
import com.kylecorry.trail_sense.shared.io.FileSubsystem
import com.kylecorry.trail_sense.shared.navigateWithAnimation
import com.kylecorry.trail_sense.shared.text.unslugify
import com.kylecorry.trail_sense.tools.packs.domain.Pack
import com.kylecorry.trail_sense.tools.packs.domain.PackItem
import com.kylecorry.trail_sense.tools.packs.infrastructure.LighterPackIOService
import com.kylecorry.trail_sense.tools.packs.infrastructure.PackRepo

class ImportPackingListCommand(private val fragment: AndromedaFragment) : Command {

    private val importService = LighterPackIOService.create(fragment)
    private val files = FileSubsystem.getInstance(fragment.requireContext())
    private val repo = PackRepo.getInstance(fragment.requireContext())

    override fun execute() {
        fragment.inBackground(BackgroundMinimumState.Created) {
            var items: List<PackItem>? = null
            var defaultName: String? = null
            Alerts.withLoading(fragment.requireContext(), fragment.getString(R.string.loading)) {
                val uri = importService.pickFile() ?: return@withLoading
                items = importService.import(uri)
                defaultName = getDefaultName(uri)
            }

            if (items.isNullOrEmpty()) {
                fragment.toast(fragment.getString(R.string.no_items_found))
                return@inBackground
            }

            val name = CoroutinePickers.text(
                fragment.requireContext(),
                fragment.getString(R.string.name),
                default = defaultName
            ) ?: return@inBackground

            var packId = 0L
            Alerts.withLoading(fragment.requireContext(), fragment.getString(R.string.loading)) {
                packId = repo.addPack(Pack(0, name))
                for (item in items) {
                    val newItem = item.copy(packId = packId)
                    repo.addItem(newItem)
                }
            }

            val bundle = Bundle().apply {
                putLong("pack_id", packId)
            }
            fragment.findNavController().navigateWithAnimation(R.id.packItemListFragment, bundle)
        }
    }

    private suspend fun getDefaultName(uri: Uri): String? = onIO {
        files.getFileName(uri, withExtension = false, fallbackToPathName = false)
            ?.unslugify()
    }
}
