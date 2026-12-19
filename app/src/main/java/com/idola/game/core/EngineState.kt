package com.idola.game.core

import kotlinx.serialization.Serializable

/** Résultat d'une commande traitée par le moteur. */
sealed class Outcome<out T> {
    data class Ok<T>(val value: T) : Outcome<T>()
    data class Err(val code: ErrorCode, val message: String) : Outcome<Nothing>()
}

@Serializable
data class PlayerState(
    val id: String,
    var name: String,
    var avatar: Int,
    /** Secret de session : n'est jamais diffusé aux autres joueurs. */
    val token: String,
    var connected: Boolean = true,
    var ready: Boolean = false,
    val isHost: Boolean = false,
    var disconnectedAt: Long? = null,
)

@Serializable
data class Assignment(
    val reviewerId: String,
    val sheetId: String,
    val ownerId: String,
    /** 1 = correction principale, 2 = départage d'un litige. */
    val stage: Int,
    val categoryIds: List<String>,
    var submitted: Boolean = false,
)

@Serializable
data class Vote(val ownerId: String, val categoryId: String, val reviewerId: String, val decision: Decision)

@Serializable
data class ReviewPair(val reviewerId: String, val ownerId: String)

@Serializable
class RoundState(
    val number: Int,
    val letter: String,
    /** joueur -> catégorie -> texte (brouillon, puis version définitive une fois verrouillé). */
    val answers: MutableMap<String, MutableMap<String, String>> = mutableMapOf(),
    var locked: Boolean = false,
    /** Identifiant opaque de feuille -> auteur. */
    val sheetIds: MutableMap<String, String> = mutableMapOf(),
    val assignments: MutableList<Assignment> = mutableListOf(),
    val votes: MutableList<Vote> = mutableListOf(),
    var stage: Int = 1,
) {
    fun answer(playerId: String, categoryId: String): String =
        answers[playerId]?.get(categoryId)?.trim().orEmpty()

    fun sheetIdOf(ownerId: String): String? = sheetIds.entries.firstOrNull { it.value == ownerId }?.key
}

/** État récupérable de la partie, sauvegardé régulièrement par l'hôte. */
@Serializable
data class GameSave(
    val version: Int,
    val roomCode: String,
    val settings: GameSettings,
    val passwordHash: String?,
    val players: List<PlayerState>,
    val phase: Phase,
    val roundNo: Int,
    val round: RoundState?,
    val usedLetters: List<String>,
    val results: List<RoundResult>,
    val reviewPairs: List<ReviewPair>,
    val phaseRemainingMs: Long?,
    val finishedBy: String?,
    val savedAt: Long,
)
