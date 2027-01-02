package com.kylecorry.trail_sense.tools.tides.domain

import com.kylecorry.sol.science.oceanography.TidalHarmonic
import com.kylecorry.sol.science.oceanography.TideConstituent
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

internal class TideFrequencyClassifierTest {

    @ParameterizedTest
    @CsvSource(
        "1.4, 0.2, 0.14, 0.11, true",
        "0.06, 0.02, 0.4, 0.38, false",
        "1.5, 0.5, 0.33, 0.34, true",
        "0.0, 0.0, 0.1, 0.1, false"
    )
    fun `distinguishes semidiurnal tides from other patterns`(m2: Float, s2: Float, k1: Float, o1: Float, expected: Boolean) {
        val harmonics = listOf(
            TidalHarmonic(TideConstituent.M2, m2, 0f),
            TidalHarmonic(TideConstituent.S2, s2, 0f),
            TidalHarmonic(TideConstituent.K1, k1, 0f),
            TidalHarmonic(TideConstituent.O1, o1, 0f)
        )

        assertEquals(expected, TideFrequencyClassifier.isSemidiurnal(harmonics))
    }
}
