package com.kylecorry.trail_sense.shared.text.search

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.junit.jupiter.params.provider.ValueSource

class TitleKeywordSearchTest {

    private val search = TitleKeywordSearch(
        listOf(
            SearchItem("beacons", "Beacons", setOf("waypoint", "map marker")),
            SearchItem("offline_maps", "Offline Maps", setOf("photo", "pdf")),
            SearchItem("map", "Map", setOf("terrain", "contour")),
            SearchItem("flashlight", "Flashlight", setOf("torch", "lamp")),
            SearchItem("layers", "Layers")
        )
    ) { it }

    @ParameterizedTest
    @CsvSource(
        "Flash, flashlight",
        "LIGHT, flashlight",
        "torch, flashlight",
        "Tor, flashlight",
        "layers, layers"
    )
    fun `matches titles and keywords`(query: String, expected: String) {
        assertEquals(listOf(expected), search(query))
    }

    @Test
    fun `orders by relevance`() {
        assertEquals(listOf("map", "offline_maps", "beacons"), search("map"))
    }

    @ParameterizedTest
    @ValueSource(strings = ["", "   ", "zzzz"])
    fun `returns nothing when there is no match`(query: String) {
        assertEquals(emptyList<String>(), search(query))
    }

    private fun search(query: String): List<String> {
        return search.search(query).map { it.id }
    }
}
