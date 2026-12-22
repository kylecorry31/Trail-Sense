package com.kylecorry.trail_sense.tools.offline_maps.domain.trail_maps

import com.kylecorry.sol.units.Coordinate
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Test

internal class TrailRouterTest {

    private val start = Coordinate(41.5, -72.5)
    private val east = Coordinate(41.5, -72.499)
    private val end = Coordinate(41.501, -72.499)

    @Test
    fun snapsToATrailWithinTheTolerance() {
        val tap = Coordinate(41.50005, -72.4995)
        val router = TrailRouter(listOf(listOf(start, east)))

        assertPoints(listOf(Coordinate(41.5, -72.4995)), listOf(router.snap(tap, 6.0)))
        assertEquals(tap, router.snap(tap, 5.0))
        assertEquals(tap, TrailRouter(emptyList()).snap(tap, 6.0))
    }

    @Test
    fun choosesTheShortestRouteAcrossTrails() {
        val detour = Coordinate(41.5015, -72.5005)

        assertRoute(listOf(east, end), start, end, listOf(start, detour, end), listOf(start, east), listOf(east, end))
    }

    @Test
    fun prefersALongerTrailOverARoad() {
        val bend = Coordinate(41.5003, -72.4995)

        assertRoute(listOf(bend, east), start, east, listOf(start, bend, east), roads = listOf(listOf(start, east)))
    }

    @Test
    fun usesARoadWhenTheTrailIsMuchLonger() {
        val bend = Coordinate(41.502, -72.4995)

        assertRoute(listOf(east), start, east, listOf(start, bend, east), roads = listOf(listOf(start, east)))
    }

    @Test
    fun prefersALongerTrailOverCrossingAGap() {
        val nearEnd = Coordinate(41.50007, -72.499)
        val bend = Coordinate(41.50003, -72.49885)

        assertRoute(
            listOf(bend, nearEnd, end), start, end, listOf(east, bend, nearEnd), listOf(nearEnd, end),
            roads = listOf(listOf(start, east))
        )
    }

    @Test
    fun doesNotCutAcrossTightSwitchbacks() {
        val turn = Coordinate(41.50002, -72.498)
        val upper = Coordinate(41.50004, -72.499)
        val top = Coordinate(41.50004, -72.5)

        assertRoute(listOf(turn, top), start, top, listOf(start, east), listOf(east, turn, upper), listOf(upper, top))
    }

    @Test
    fun crossesARoadBetweenTrailsWithoutFollowingIt() {
        val south = Coordinate(41.499, -72.4995)
        val southEdge = Coordinate(41.49996, -72.4995)
        val northEdge = Coordinate(41.50004, -72.4995)
        val north = Coordinate(41.501, -72.4995)

        assertRoute(
            listOf(north), south, north, listOf(south, southEdge), listOf(northEdge, north),
            roads = listOf(listOf(start, east))
        )
    }

    @Test
    fun joinsEndpointsThatAreDecodedDifferently() {
        val bridgeStart = Coordinate(41.50000002, -72.49900002)

        assertRoute(listOf(east, end), start, end, listOf(start, east), listOf(bridgeStart, end))
    }

    @Test
    fun joinsTrailsThatCrossAtAPointDecodedDifferently() {
        val south = Coordinate(41.499, -72.499)
        val farEast = Coordinate(41.5, -72.498)
        val crossing = Coordinate(41.500000000001, -72.499)
        val bend = Coordinate(41.5005, -72.4985)

        assertRoute(listOf(east, bend, end), start, end, listOf(start, east, farEast), listOf(south, crossing, bend, end))
    }

    @Test
    fun joinsATrailClippedPartwayAlongAnother() {
        val clipped = Coordinate(41.500004, -72.4995)
        val destination = Coordinate(41.501, -72.4995)

        assertRoute(listOf(clipped, destination), start, destination, listOf(start, east), listOf(clipped, destination))
    }

    @Test
    fun joinsATrailThatStopsAtTheEdgeOfARoad() {
        val edge = Coordinate(41.50007, -72.499)

        assertRoute(listOf(east, end), start, end, listOf(edge, end), roads = listOf(listOf(start, east)))
    }

    @Test
    fun crossesAParkingLotBetweenARoadAndATrail() {
        val lot = Coordinate(41.5003, -72.499)
        val farRoad = Coordinate(41.5, -72.49)
        val farTrail = Coordinate(41.501, -72.49)

        assertRoute(
            listOf(east, end), start, end, listOf(lot, end, farTrail, farRoad),
            roads = listOf(listOf(start, farRoad))
        )
    }

    @Test
    fun doesNotSnapToAGap() {
        val tap = Coordinate(41.50015, -72.49895)
        val lot = Coordinate(41.5003, -72.499)
        val router = TrailRouter(listOf(listOf(lot, end)), listOf(listOf(start, east)))

        assertEquals(tap, router.snap(tap, 10.0))
    }

    @Test
    fun doesNotLeaveTheEndOfARoadForATrail() {
        val driveway = Coordinate(41.5003, -72.4995)
        val north = Coordinate(41.501, -72.4995)

        assertRoute(listOf(north), start, north, listOf(start, east), roads = listOf(listOf(north, driveway)))
    }

    @Test
    fun doesNotJoinTrailsThatCrossWithoutAJunction() {
        val south = Coordinate(41.499, -72.4995)
        val north = Coordinate(41.501, -72.4995)

        assertRoute(listOf(north), start, north, listOf(start, east), listOf(south, north))
    }

    @Test
    fun startsAndEndsPartwayAlongATrail() {
        val from = Coordinate(41.5, -72.4998)
        val to = Coordinate(41.5005, -72.499)

        assertRoute(listOf(east, to), from, to, listOf(start, east, end))
    }

    @Test
    fun followsTheTrailBeforeLeavingItForAnOffTrailPoint() {
        val tap = Coordinate(41.5003, -72.499)

        assertRoute(listOf(east, tap), start, tap, listOf(start, east))
    }

    @Test
    fun leavesTheTrailInsteadOfTakingALongDetour() {
        val far = Coordinate(41.52, -72.5)
        val nearTap = Coordinate(41.5004, -72.499)
        val tap = Coordinate(41.5003, -72.499)

        assertRoute(listOf(east, tap), start, tap, listOf(start, east), listOf(start, far, nearTap))
    }

    @Test
    fun followsTheTrailNearestToATapEvenIfItIsLonger() {
        val bend = Coordinate(41.5005, -72.4995)
        val other = Coordinate(41.50006, -72.499)
        val tap = Coordinate(41.50005, -72.499)

        assertRoute(listOf(bend, other), start, tap, listOf(start, east), listOf(start, bend, other))
    }

    @Test
    fun doesNotBacktrackToATrailThatDoesNotHelp() {
        val tap = Coordinate(41.501, -72.5)
        val trail = listOf(Coordinate(41.4995, -72.5), Coordinate(41.4995, -72.4995))

        assertRoute(listOf(tap), start, tap, trail)
    }

    @Test
    fun walksToATrailThatHelps() {
        val trail = listOf(Coordinate(41.5002, -72.5), Coordinate(41.5002, -72.49))
        val tap = Coordinate(41.5, -72.49)

        assertRoute(trail + tap, start, tap, trail)
    }

    @Test
    fun simplifiesSmallBendsButKeepsTurns() {
        val smallBend = Coordinate(41.50001, -72.4995)

        assertRoute(listOf(east, end), start, end, listOf(start, smallBend, east, end))
    }

    @Test
    fun goesStraightToTheDestinationWhenItIsCloserThanAnyTrail() {
        val trail = listOf(Coordinate(41.6, -72.5), Coordinate(41.6, -72.499))

        assertRoute(listOf(end), start, end, trail)
        assertRoute(listOf(end), start, end)
    }

    private fun assertRoute(
        expected: List<Coordinate>,
        from: Coordinate,
        to: Coordinate,
        vararg trails: List<Coordinate>,
        roads: List<List<Coordinate>> = emptyList()
    ) {
        assertPoints(expected, TrailRouter(trails.toList(), roads).route(from, to, 8.0))
    }

    private fun assertPoints(expected: List<Coordinate>, actual: List<Coordinate>) {
        assertEquals(expected.size, actual.size, "$actual")
        expected.zip(actual).forEach { (a, b) -> assertEquals(0f, a.distanceTo(b), 0.6f, "$actual") }
    }
}
