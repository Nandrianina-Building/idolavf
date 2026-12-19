package com.idola.game.core

import kotlin.random.Random

/**
 * Répartition aléatoire et équilibrée des feuilles entre correcteurs.
 * Garanties : un joueur ne corrige jamais sa propre feuille, une feuille n'a jamais
 * deux fois le même correcteur, et la charge est équilibrée.
 * Résultat : liste de paires (correcteur, auteur de la feuille).
 */
object ReviewAssigner {

    fun assign(
        authors: List<String>,
        reviewers: List<String>,
        perSheet: Int,
        pastPairs: Set<Pair<String, String>>,
        random: Random,
        attempts: Int = 60,
    ): List<Pair<String, String>> {
        if (authors.isEmpty() || reviewers.isEmpty() || perSheet <= 0) return emptyList()
        val ringPossible = authors.toSet() == reviewers.toSet() && perSheet <= authors.size - 1

        var best: List<Pair<String, String>>? = null
        var bestScore = Pair(Int.MAX_VALUE, Int.MAX_VALUE)
        repeat(attempts) {
            val candidate = if (ringPossible) ring(authors, perSheet, random) else greedy(authors, reviewers, perSheet, pastPairs, random)
            val load = candidate.groupingBy { it.first }.eachCount()
            val score = Pair(load.values.maxOrNull() ?: 0, candidate.count { it in pastPairs })
            if (best == null || score.first < bestScore.first ||
                (score.first == bestScore.first && score.second < bestScore.second)
            ) {
                best = candidate
                bestScore = score
            }
        }
        return best ?: emptyList()
    }

    /** Anneau aléatoire : parfaitement équilibré quand tous les joueurs sont auteurs et correcteurs. */
    private fun ring(authors: List<String>, k: Int, random: Random): List<Pair<String, String>> {
        val order = authors.shuffled(random)
        val n = order.size
        val out = mutableListOf<Pair<String, String>>()
        for (i in 0 until n) {
            for (step in 1..k) out += order[(i + step) % n] to order[i]
        }
        return out
    }

    private fun greedy(
        authors: List<String>,
        reviewers: List<String>,
        perSheet: Int,
        past: Set<Pair<String, String>>,
        random: Random,
    ): List<Pair<String, String>> {
        val load = reviewers.associateWith { 0 }.toMutableMap()
        val out = mutableListOf<Pair<String, String>>()
        for (author in authors.shuffled(random)) {
            val eligible = reviewers.filter { it != author }
            val chosen = eligible.shuffled(random)
                .sortedWith(compareBy({ load.getValue(it) }, { if ((it to author) in past) 1 else 0 }))
                .take(minOf(perSheet, eligible.size))
            for (reviewer in chosen) {
                load[reviewer] = load.getValue(reviewer) + 1
                out += reviewer to author
            }
        }
        return out
    }
}
