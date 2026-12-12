package com.kylecorry.trail_sense.tools.tides.domain

import com.kylecorry.sol.science.oceanography.TidalHarmonic
import com.kylecorry.sol.science.oceanography.TideConstituent

object TideFrequencyClassifier {

    private const val MIN_DIURNAL_FORM_FACTOR = 3f

    fun isSemidiurnal(harmonics: List<TidalHarmonic>): Boolean {
        val amplitudes = harmonics.associate { it.constituent to it.amplitude }
        fun sum(vararg constituents: TideConstituent): Float {
            return constituents.sumOf { (amplitudes[it] ?: 0f).toDouble() }.toFloat()
        }

        val diurnal = sum(TideConstituent.K1, TideConstituent.O1)
        val semidiurnal = sum(TideConstituent.M2, TideConstituent.S2)
        return diurnal <= MIN_DIURNAL_FORM_FACTOR * semidiurnal
    }
}
