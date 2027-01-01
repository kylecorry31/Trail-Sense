package com.kylecorry.trail_sense.tools.beacons.infrastructure.sort

import com.kylecorry.andromeda.core.cache.DependencyRegistry
import com.kylecorry.sol.units.Coordinate
import com.kylecorry.trail_sense.shared.FormatService
import com.kylecorry.trail_sense.tools.beacons.domain.Beacon
import com.kylecorry.trail_sense.tools.beacons.domain.BeaconGroup
import com.kylecorry.trail_sense.tools.beacons.domain.IBeacon
import kotlinx.coroutines.runBlocking
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import org.mockito.kotlin.any
import org.mockito.kotlin.doAnswer
import org.mockito.kotlin.mock

internal class NameBeaconSortTest {

    @BeforeEach
    fun setup() {
        val formatter = mock<FormatService> {
            on { formatBeaconName(any()) } doAnswer { it.getArgument<Beacon>(0).name }
        }
        DependencyRegistry.addSingleton(formatter)
    }

    @Test
    fun `sorts beacons by name`() = runBlocking {

        val sort = NameBeaconSort()

        val beacons = listOf(
            Beacon(1, "Test 2", Coordinate.zero),
            Beacon(2, "Test 0", Coordinate.zero),
            BeaconGroup(3, "Test 1"),
        )

        val expected = listOf(
            beacons[1], beacons[2], beacons[0]
        )

        val sorted = sort.sort(beacons)

        assertEquals(expected, sorted)
    }

    @Test
    fun `sorting an empty list returns no beacons`() = runBlocking {
        val sort = NameBeaconSort()

        val sorted = sort.sort(emptyList())

        assertEquals(emptyList<IBeacon>(), sorted)
    }
}
