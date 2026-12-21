package com.kylecorry.trail_sense.tools.beacons.infrastructure.commands

import android.content.Context
import com.kylecorry.luna.concurrency.onIO
import com.kylecorry.trail_sense.main.getAppService
import com.kylecorry.trail_sense.shared.commands.CoroutineCommand
import com.kylecorry.trail_sense.shared.io.FileSubsystem
import com.kylecorry.trail_sense.tools.beacons.infrastructure.persistence.BeaconRepo
import kotlinx.coroutines.flow.first

class BeaconCleanupCommand(context: Context) : CoroutineCommand {

    private val repo = BeaconRepo.getInstance(context)
    private val files = getAppService<FileSubsystem>()

    override suspend fun execute() = onIO {
        val usedFiles = repo.getBeacons().first().flatMap { it.images }.toSet()
        files.list("beacons")
            .map { "beacons/${it.name}" }
            .filterNot { it in usedFiles }
            .forEach { files.delete(it) }
    }
}
