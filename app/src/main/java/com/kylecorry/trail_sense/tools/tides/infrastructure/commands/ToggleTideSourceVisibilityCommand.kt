package com.kylecorry.trail_sense.tools.tides.infrastructure.commands

import android.content.Context
import com.kylecorry.luna.concurrency.onIO
import com.kylecorry.trail_sense.tools.tides.domain.TideSource
import com.kylecorry.trail_sense.tools.tides.infrastructure.persistence.TideSourceRepo

class ToggleTideSourceVisibilityCommand(context: Context) {

    private val repo = TideSourceRepo.getInstance(context)

    suspend fun execute(source: TideSource): TideSource {
        val newSource = source.copy(isVisible = !source.isVisible)
        onIO {
            repo.addTideSource(newSource)
        }
        return newSource
    }

}
