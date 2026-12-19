package com.idola.game.core

import org.junit.Test
import kotlin.random.Random
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class UtilsTest {
    private fun same(a: String, b: String) = TextNormalizer.normalize(a) == TextNormalizer.normalize(b)

    @Test
    fun normalizationExamplesFromSpecification() {
        assertTrue(same("Madagascar", "madagascar"))
        assertTrue(same("Éléphant", "Elephant"))
        assertTrue(same("Pomme", "Pomme"))
        assertTrue(same("Paris", "PARIS"))
        assertTrue(same("New York", "New  York"))
        assertFalse(same("Pomme", "Poire"))
        assertTrue(same("  cœur ", "coeur"))
        assertTrue(same("Zoë", "zoe"))
    }

    @Test
    fun startsWithLetterIgnoresCaseAndAccents() {
        assertTrue(TextNormalizer.startsWithLetter("Éléphant", "E"))
        assertFalse(TextNormalizer.startsWithLetter("Lion", "E"))
    }

    @Test
    fun assignerIsBalancedAndNeverSelfAssigns() {
        for (n in 2..9) for (seed in 0 until 15) {
            val players = (1..n).map { "p$it" }
            val k = if (n >= 3) 2 else 1
            val pairs = ReviewAssigner.assign(players, players, k, emptySet(), Random(seed))
            assertEquals(n * k, pairs.size)
            assertTrue(pairs.none { it.first == it.second })
            assertEquals(pairs.size, pairs.toSet().size)
            val load = pairs.groupingBy { it.first }.eachCount()
            assertTrue(load.values.all { it == k }, "charge déséquilibrée pour n=$n: $load")
            val perSheet = pairs.groupingBy { it.second }.eachCount()
            assertTrue(perSheet.values.all { it == k })
        }
    }

    @Test
    fun assignerHandlesPartialReviewerSets() {
        val authors = listOf("a", "b", "c", "d")
        val reviewers = listOf("a", "b") // c et d déconnectés
        val pairs = ReviewAssigner.assign(authors, reviewers, 1, emptySet(), Random(3))
        assertTrue(pairs.none { it.first == it.second })
        assertTrue(pairs.map { it.second }.toSet().containsAll(authors))
    }

    @Test
    fun assignerAvoidsRepeatsWhenPossible() {
        val players = listOf("a", "b", "c", "d", "e")
        val past = setOf("a" to "b", "b" to "c", "c" to "d", "d" to "e", "e" to "a")
        val pairs = ReviewAssigner.assign(players, players, 1, past, Random(7))
        assertEquals(0, pairs.count { it in past })
    }

    @Test
    fun defaultSettingsAreValid() {
        assertEquals(emptyList(), GameSettings().validate())
        assertEquals(8, GameSettings().activeCategories.size)
    }
}
