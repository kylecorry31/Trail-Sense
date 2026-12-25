package com.kylecorry.trail_sense.tools.packs.ui

import com.kylecorry.trail_sense.tools.packs.domain.Pack

sealed interface PackListScreen {
    data object Loading : PackListScreen
    data class Ready(val packs: List<Pack>) : PackListScreen

    companion object {
        /**
         * @param packs the packs, or null if they are still loading
         */
        fun from(packs: List<Pack>?): PackListScreen {
            packs ?: return Loading
            return Ready(packs.sortedByDescending { it.id })
        }
    }
}
