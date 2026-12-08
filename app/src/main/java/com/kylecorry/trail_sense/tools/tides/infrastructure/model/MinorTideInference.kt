package com.kylecorry.trail_sense.tools.tides.infrastructure.model

import com.kylecorry.sol.math.trigonometry.Trigonometry.deltaAngle
import com.kylecorry.sol.math.trigonometry.Trigonometry.normalizeAngle
import com.kylecorry.sol.science.oceanography.TidalHarmonic
import com.kylecorry.sol.science.oceanography.TideConstituent

/**
 * Derives the small constituents from the large ones, which are far better known near coasts. Their amplitudes follow
 * the strength of the astronomical forcing, and their phases vary linearly with frequency.
 */
internal object MinorTideInference {

    /**
     * @param steps how far the constituent's speed is from the reference's, as a fraction of the speed from N2 to M2
     */
    private class Inference(
        val constituent: TideConstituent,
        val reference: TideConstituent,
        val amplitudeRatio: Float,
        val steps: Float = 0f
    )

    private val inferences = listOf(
        Inference(TideConstituent.P1, TideConstituent.K1, 0.331f),
        Inference(TideConstituent.T2, TideConstituent.S2, 0.059f),
        Inference(TideConstituent.TWO_N2, TideConstituent.N2, 0.133f, -1f),
        Inference(TideConstituent.MU2, TideConstituent.N2, 0.16f, -0.87f),
        Inference(TideConstituent.NU2, TideConstituent.N2, 0.194f, 0.13f),
        Inference(TideConstituent.L2, TideConstituent.M2, 0.028f, 1f)
    )

    fun infer(harmonics: List<TidalHarmonic>): List<TidalHarmonic> {
        val byConstituent = harmonics.associateBy { it.constituent }
        val m2 = byConstituent[TideConstituent.M2] ?: return harmonics
        val n2 = byConstituent[TideConstituent.N2] ?: return harmonics
        val step = deltaAngle(n2.phase, m2.phase)

        val inferred = inferences.mapNotNull {
            val reference = byConstituent[it.reference] ?: return@mapNotNull null
            TidalHarmonic(
                it.constituent,
                reference.amplitude * it.amplitudeRatio,
                normalizeAngle(reference.phase + it.steps * step)
            )
        }
        return harmonics + inferred
    }
}
