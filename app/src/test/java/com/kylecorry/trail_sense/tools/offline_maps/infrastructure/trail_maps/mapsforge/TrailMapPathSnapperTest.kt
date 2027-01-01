package com.kylecorry.trail_sense.tools.offline_maps.infrastructure.trail_maps.mapsforge

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource
import org.mapsforge.core.model.Tag

internal class TrailMapPathSnapperTest {

    @ParameterizedTest
    @CsvSource(
        "highway=path, true",
        "highway=cycleway, true",
        "highway=residential, true",
        "highway=tertiary, true",
        "highway=primary, true",
        "highway=motorway, false",
        "highway=trunk, false",
        "highway=service;access=acc_private, true",
        "highway=service;access=acc_private;foot=ft_private, true",
        "highway=service;access=acc_no, false",
        "highway=service;foot=ft_no, false",
        "waterway=stream, false",
        "highway=trunk;foot=ft_yes, true",
        "highway=trunk;foot=yes, true",
        "highway=secondary;foot=ft_no, false",
        "highway=path;foot=ft_no, false",
        "highway=path;access=acc_private, false",
        "highway=path;access=acc_no;foot=ft_designated, true",
        "highway=pedestrian;area=yes, false"
    )
    fun `only snaps to walkable paths`(tags: String, expected: Boolean) {
                assertEquals(expected, TrailMapPathSnapper.isWalkable(parse(tags)))
    }

    @ParameterizedTest
    @CsvSource(
        "highway=path, false",
        "highway=track, false",
        "highway=service, true",
        "highway=tertiary, true",
        "highway=trunk;foot=yes, true"
    )
    fun `separates roads from trails`(tags: String, expected: Boolean) {
        assertEquals(expected, TrailMapPathSnapper.isRoad(parse(tags)))
    }

    private fun parse(tags: String): List<Tag> {
        return tags.split(";").map { Tag(it.substringBefore("="), it.substringAfter("=")) }
    }
}
