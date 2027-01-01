package com.kylecorry.trail_sense.tools.field_guide.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.mockito.kotlin.mock
import java.time.Instant

class FieldGuideServiceTest {

    private val service = FieldGuideService(mock(), mock(), mock())

    @Test
    fun `recently sighted pages appear in order of last update`() {
        val pages = listOf(page(1, 10, 40), page(2, 30), page(3, 50))

        assertEquals(listOf(3L, 1L, 2L), service.getRecentlySightedPages(pages).map { it.id })
    }

    @Test
    fun `pages without sightings are excluded from recent sightings`() {
        val pages = listOf(page(1), page(2, 0))

        assertEquals(listOf(2L), service.getRecentlySightedPages(pages).map { it.id })
    }

    @Test
    fun `limits the number of recently sighted pages`() {
        val pages = listOf(page(1, 10), page(2, 20), page(3, 30), page(4, 40))

        assertEquals(listOf(4L, 3L, 2L), service.getRecentlySightedPages(pages).map { it.id })
    }

    private fun page(id: Long, vararg sightingUpdates: Long): FieldGuidePage {
        return FieldGuidePage(
            id,
            sightings = sightingUpdates.map {
                Sighting(0, id, updatedOn = Instant.ofEpochSecond(it))
            }
        )
    }
}
