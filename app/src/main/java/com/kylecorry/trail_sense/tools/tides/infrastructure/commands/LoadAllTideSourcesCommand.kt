package com.kylecorry.trail_sense.tools.tides.infrastructure.commands

import android.content.Context
import com.kylecorry.luna.concurrency.onIO
import com.kylecorry.trail_sense.tools.tides.domain.TideSource
import com.kylecorry.trail_sense.tools.tides.infrastructure.persistence.TideSourceRepo

class LoadAllTideSourcesCommand(context: Context) {

    private val repo = TideSourceRepo.getInstance(context)

    suspend fun execute(): List<TideSource> = onIO {
        repo.getTideSources()
    }

}
