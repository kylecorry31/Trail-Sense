package com.kylecorry.trail_sense.shared.text.nlp.processors

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource

class EnglishStopWordRemoverTest {

    private val remover = EnglishStopWordRemover()

    @ParameterizedTest
    @ValueSource(
        strings = ["i", "we", "you", "he", "she", "it", "they", "what", "this", "am", "is",
            "are", "was", "have", "do", "a", "an", "the", "and", "but", "if", "of", "at",
            "for", "with", "to", "from", "in", "on", "when", "how", "all", "no", "not",
            "so", "very", "can", "will", "just", "now", "much", "onto"]
    )
    fun `removes stop words`(word: String) {
        assertEquals(emptyList<String>(), remover.clean(listOf(word)))
    }

    @ParameterizedTest
    @ValueSource(strings = ["im", "ive", "youre", "dont", "wasnt", "cant", "shouldve", "aint", "hows"])
    fun `removes contractions written without apostrophes`(word: String) {
        assertEquals(emptyList<String>(), remover.clean(listOf(word)))
    }

    @Test
    fun `keeps meaningful words`() {
        assertEquals(
            listOf("compass", "points", "north"),
            remover.clean(listOf("the", "compass", "points", "to", "the", "north"))
        )
    }

    @Test
    fun `preserves order and duplicates`() {
        assertEquals(
            listOf("map", "trail", "map"),
            remover.clean(listOf("map", "and", "trail", "and", "map"))
        )
    }

    @Test
    fun `strips possessive suffix`() {
        assertEquals(listOf("hiker", "pack"), remover.clean(listOf("hiker's", "pack")))
    }

    @Test
    fun `leaves plurals alone`() {
        assertEquals(listOf("trails"), remover.clean(listOf("trails")))
    }

    @Test
    fun `is case sensitive`() {
        // Input is expected to already be lowercase
        assertEquals(listOf("The", "Compass"), remover.clean(listOf("The", "Compass")))
    }

    @Test
    fun `additional stop words supplement the defaults`() {
        val remover = EnglishStopWordRemover(setOf("compass"))

        assertEquals(listOf("north"), remover.clean(listOf("the", "compass", "north")))
    }

    @Test
    fun `process delegates to clean`() {
        assertEquals(listOf("compass"), remover.process(listOf("the", "compass")))
    }

    @Test
    fun `handles empty input`() {
        assertEquals(emptyList<String>(), remover.clean(emptyList()))
    }

    @Test
    fun `can remove every word`() {
        assertEquals(emptyList<String>(), remover.clean(listOf("the", "and", "of")))
    }
}
