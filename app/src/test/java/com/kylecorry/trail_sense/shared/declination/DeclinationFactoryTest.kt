package com.kylecorry.trail_sense.shared.declination

import com.kylecorry.andromeda.sense.location.IGPS
import com.kylecorry.trail_sense.settings.infrastructure.IDeclinationPreferences
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.kotlin.whenever

internal class DeclinationFactoryTest {

    @Test
    fun `automatic declination uses the GPS location`() {
        val prefs = mock(IDeclinationPreferences::class.java)
        val gps = mock(IGPS::class.java)
        whenever(prefs.useAutoDeclination).thenReturn(true)

        val provider = DeclinationFactory()

        val strategy = provider.getDeclinationStrategy(prefs, gps)

        assertTrue(strategy is GPSDeclinationStrategy)
    }

    @Test
    fun `manual declination uses the configured value`() {
        val prefs = mock(IDeclinationPreferences::class.java)
        val gps = mock(IGPS::class.java)
        whenever(prefs.useAutoDeclination).thenReturn(false)

        val provider = DeclinationFactory()

        val strategy = provider.getDeclinationStrategy(prefs, gps)

        assertTrue(strategy is OverrideDeclinationStrategy)
    }

    @Test
    fun `missing GPS data falls back to the configured declination`() {
        val prefs = mock(IDeclinationPreferences::class.java)
        whenever(prefs.useAutoDeclination).thenReturn(true)

        val provider = DeclinationFactory()

        val strategy = provider.getDeclinationStrategy(prefs)

        assertTrue(strategy is OverrideDeclinationStrategy)
    }
}
