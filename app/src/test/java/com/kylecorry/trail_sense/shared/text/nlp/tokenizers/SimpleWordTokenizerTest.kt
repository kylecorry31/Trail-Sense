package com.kylecorry.trail_sense.shared.text.nlp.tokenizers

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class SimpleWordTokenizerTest {

    private val tokenizer = SimpleWordTokenizer()

    @Test
    fun `tokenizes words from international scripts`() {
        assertEquals(
            listOf("导航", "café", "नमस्ते", "مرحبا", "123"),
            tokenizer.tokenize("导航 café नमस्ते مرحبا 123")
        )
    }

    @Test
    fun `tokenizes letters with combining marks and non latin numbers`() {
        assertEquals(
            listOf("café", "١٢٣", "A1"),
            tokenizer.tokenize("\u0301café ١٢٣ A1")
        )
    }

    @Test
    fun `tokenizes words with straight and curly apostrophes`() {
        assertEquals(
            listOf("l'été", "don’t"),
            tokenizer.tokenize("l'été don’t")
        )
    }

    @Test
    fun `separates words at punctuation and hyphens`() {
        assertEquals(
            listOf("north", "east", "trail", "sense"),
            tokenizer.tokenize("north-east, trail/sense")
        )
    }

    @Test
    fun `keeps preserved multi word phrases together`() {
        val tokenizer = SimpleWordTokenizer(setOf("heart rate", "heart"))

        assertEquals(
            listOf("heart rate", "monitor"),
            tokenizer.tokenize("heart rate monitor")
        )
    }

    @Test
    fun `only preserves whole words`() {
        val tokenizer = SimpleWordTokenizer(setOf("ember"))

        assertEquals(
            listOf("remember", "ember"),
            tokenizer.tokenize("remember ember")
        )
    }

    @Test
    fun `ignores standalone combining marks and non word characters`() {
        assertEquals(
            emptyList<String>(),
            tokenizer.tokenize("\u0301 🧭 ---  ")
        )
    }

    @Test
    fun `ignores empty preserved words`() {
        val tokenizer = SimpleWordTokenizer(setOf(""))

        assertEquals(
            listOf("hello"),
            tokenizer.tokenize(" hello")
        )
    }
}
