package com.kylecorry.trail_sense.tools.navigation.ui

import com.kylecorry.andromeda.sense.orientation.DeviceOrientation
import com.kylecorry.trail_sense.tools.navigation.infrastructure.ICompassStylePreferences
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.Arguments
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.MethodSource
import org.mockito.kotlin.mock
import org.mockito.kotlin.whenever
import java.util.stream.Stream

internal class CompassStyleChooserTest {

    @ParameterizedTest
    @MethodSource("provideStyle")
    fun `chooses the compass style for the device orientation`(
        useLinear: Boolean,
        orientation: DeviceOrientation.Orientation,
        expected: CompassStyle
    ) {
        val prefs = mock<ICompassStylePreferences>()
        whenever(prefs.useLinearCompass).thenReturn(useLinear)
        val chooser = CompassStyleChooser(prefs, true)
        assertEquals(expected, chooser.getStyle(orientation))
    }

    @ParameterizedTest
    @CsvSource(
        "0, Linear",
        "-29, Linear",
        "-30, Radar",
        "-90, Radar"
    )
    fun `chooses the compass style based on incline`(incline: Float, expected: CompassStyle) {
        val prefs = mock<ICompassStylePreferences>()
        whenever(prefs.useLinearCompass).thenReturn(true)
        val chooser = CompassStyleChooser(prefs, true)
        assertEquals(expected, chooser.getStyle(incline))
    }

    @Test
    fun `uses radar instead of a linear compass when the compass sensor is missing`() {
        val prefs = mock<ICompassStylePreferences>()
        whenever(prefs.useLinearCompass).thenReturn(true)
        val chooser = CompassStyleChooser(prefs, false)
        assertEquals(CompassStyle.Radar, chooser.getStyle(DeviceOrientation.Orientation.Portrait))
    }

    @Test
    fun `uses radar instead of a round compass when the compass sensor is missing`() {
        val prefs = mock<ICompassStylePreferences>()
        whenever(prefs.useLinearCompass).thenReturn(true)
        val chooser = CompassStyleChooser(prefs, false)
        assertEquals(CompassStyle.Radar, chooser.getStyle(DeviceOrientation.Orientation.Flat))
    }

    companion object {

        @JvmStatic
        fun provideStyle(): Stream<Arguments> {
            return Stream.of(
                Arguments.of(true, DeviceOrientation.Orientation.Portrait, CompassStyle.Linear),
                Arguments.of(true, DeviceOrientation.Orientation.PortraitInverse, CompassStyle.Radar),
                Arguments.of(true, DeviceOrientation.Orientation.Landscape, CompassStyle.Radar),
                Arguments.of(true, DeviceOrientation.Orientation.LandscapeInverse, CompassStyle.Radar),
                Arguments.of(true, DeviceOrientation.Orientation.Flat, CompassStyle.Radar),
                Arguments.of(true, DeviceOrientation.Orientation.FlatInverse, CompassStyle.Radar),
                Arguments.of(false, DeviceOrientation.Orientation.Portrait, CompassStyle.Radar),
                Arguments.of(false, DeviceOrientation.Orientation.PortraitInverse, CompassStyle.Radar),
                Arguments.of(false, DeviceOrientation.Orientation.Landscape, CompassStyle.Radar),
                Arguments.of(false, DeviceOrientation.Orientation.LandscapeInverse, CompassStyle.Radar),
                Arguments.of(false, DeviceOrientation.Orientation.Flat, CompassStyle.Radar),
                Arguments.of(false, DeviceOrientation.Orientation.FlatInverse, CompassStyle.Radar),
            )
        }
    }

}
