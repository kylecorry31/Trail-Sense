package com.kylecorry.trail_sense.tools.tides.infrastructure.model

import com.kylecorry.sol.math.ComplexNumber
import com.kylecorry.sol.math.MathExtensions.toDegrees
import com.kylecorry.sol.math.MathExtensions.toRadians
import com.kylecorry.sol.math.trigonometry.Trigonometry.normalizeAngle
import com.kylecorry.sol.science.oceanography.TidalHarmonic
import com.kylecorry.sol.science.oceanography.TideConstituent

internal fun tidePhasor(amplitude: Float, phaseDegrees: Float): ComplexNumber {
    return ComplexNumber.exp(phaseDegrees.toRadians()) * amplitude
}

internal fun TidalHarmonic.toPhasor(): ComplexNumber {
    return tidePhasor(amplitude, phase)
}

internal fun ComplexNumber.toHarmonic(constituent: TideConstituent): TidalHarmonic {
    return TidalHarmonic(constituent, magnitude, normalizeAngle(phase.toDegrees()))
}
