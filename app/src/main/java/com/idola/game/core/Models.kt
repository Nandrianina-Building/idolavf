package com.idola.game.core

import kotlinx.serialization.Serializable

/** Version du protocole réseau. Incrémentée à chaque changement incompatible. */
const val PROTOCOL_VERSION = 1

/** Alphabet utilisé pour le tirage (lettres sans accent). */
const val ALPHABET = "ABCDEFGHIJKLMNOPQRSTUVWXYZ"

const val MIN_PLAYERS = 2
const val MAX_ANSWER_LENGTH = 60
const val MAX_NAME_LENGTH = 20

@Serializable
enum class Decision { YES, NO, TIE }

@Serializable
enum class Phase { LOBBY, DRAWING, PLAYING, REVIEWING, ROUND_RESULTS, FINISHED }

@Serializable
data class Category(
    val id: String,
    val name: String,
    val description: String = "",
    /** Clé d'icône vectorielle (voir IconCatalog côté UI). */
    val icon: String = "tag",
    val enabled: Boolean = true,
)

/** Catégories prédéfinies proposées à l'hôte. */
object DefaultCategories {
    private fun c(id: String, name: String, icon: String, on: Boolean = false) =
        Category(id = id, name = name, icon = icon, enabled = on)

    val all: List<Category> = listOf(
        c("prenom", "Prénom", "user", true),
        c("nom", "Nom", "badge"),
        c("pays", "Pays", "globe", true),
        c("ville", "Ville", "city", true),
        c("animal", "Animal", "paw", true),
        c("fruit", "Fruit", "fruit", true),
        c("legume", "Légume", "veg", true),
        c("metier", "Métier", "work", true),
        c("objet", "Objet", "box", true),
        c("marque", "Marque", "tag"),
        c("aliment", "Aliment", "food"),
        c("sport", "Sport", "sport"),
        c("celebrite", "Célébrité", "star"),
        c("film", "Film", "film"),
        c("serie", "Série", "tv"),
        c("vetement", "Vêtement", "shirt"),
        c("transport", "Transport", "car"),
        c("corps", "Partie du corps", "body"),
        c("instrument", "Instrument de musique", "music"),
        c("personnage", "Personnage fictif", "sparkles"),
    )
}

@Serializable
data class ScoringRules(
    val yes: Int = 2,
    val no: Int = 0,
    val tie: Int = 1,
    val empty: Int = 0,
) {
    fun isValid(): Boolean = listOf(yes, no, tie, empty).all { it in MIN_POINTS..MAX_POINTS }

    fun pointsFor(decision: Decision?): Int = when (decision) {
        Decision.YES -> yes
        Decision.NO -> no
        Decision.TIE -> tie
        null -> empty
    }

    companion object {
        const val MIN_POINTS = -10
        const val MAX_POINTS = 20
    }
}

@Serializable
data class GameSettings(
    val roomName: String = "Ma salle",
    val maxPlayers: Int = 8,
    /** Information publique : le mot de passe lui-même n'est jamais diffusé. */
    val passwordProtected: Boolean = false,
    val categories: List<Category> = DefaultCategories.all,
    val rounds: Int = 10,
    val timerSeconds: Int = 60,
    val unlimited: Boolean = false,
    /** Lettres exclues du tirage, en majuscules (ex. "WXYZ"). */
    val excludedLetters: String = "WXYZ",
    val drawAnimation: Boolean = true,
    /** Délai maximal accordé à chaque étape de correction. */
    val reviewTimeoutSeconds: Int = 90,
    /** Si vrai, le détail des feuilles est publié avec le nom de leurs auteurs. */
    val revealAuthors: Boolean = true,
    val scoring: ScoringRules = ScoringRules(),
) {
    val activeCategories: List<Category> get() = categories.filter { it.enabled }

    val availableLetters: List<Char>
        get() = ALPHABET.filter { it !in excludedLetters.uppercase() }.toList()

    /** Retourne la liste des problèmes de configuration (vide si valide). */
    fun validate(): List<String> {
        val errors = mutableListOf<String>()
        if (roomName.isBlank() || roomName.length > 30) errors += "Le nom de la salle doit contenir 1 à 30 caractères."
        if (maxPlayers !in MIN_PLAYERS..12) errors += "Le nombre de joueurs doit être compris entre $MIN_PLAYERS et 12."
        if (activeCategories.isEmpty()) errors += "Activez au moins une catégorie."
        val names = categories.map { TextNormalizer.normalize(it.name) }
        if (names.any { it.isBlank() }) errors += "Chaque catégorie doit avoir un nom."
        if (names.toSet().size != names.size) errors += "Une catégorie ne peut apparaître qu'une seule fois."
        if (categories.map { it.id }.toSet().size != categories.size) errors += "Identifiants de catégories en double."
        if (rounds !in 1..ALPHABET.length) errors += "Le nombre de manches doit être compris entre 1 et ${ALPHABET.length}."
        if (rounds > availableLetters.size) errors += "Pas assez de lettres disponibles (${availableLetters.size}) pour $rounds manches."
        if (!unlimited && timerSeconds !in 10..600) errors += "Le chronomètre doit être compris entre 10 et 600 secondes."
        if (reviewTimeoutSeconds !in 20..600) errors += "Le délai de correction doit être compris entre 20 et 600 secondes."
        if (!scoring.isValid()) errors += "Le barème doit rester entre ${ScoringRules.MIN_POINTS} et ${ScoringRules.MAX_POINTS} points."
        return errors
    }
}

@Serializable
data class PlayerInfo(
    val id: String,
    val name: String,
    val avatar: Int,
    val connected: Boolean,
    val ready: Boolean,
    val isHost: Boolean,
)

/** Normalisation utilisée pour la détection des doublons. */
object TextNormalizer {
    private val spaces = Regex("[\\s\\u00A0]+")

    fun normalize(input: String): String {
        val decomposed = java.text.Normalizer.normalize(input, java.text.Normalizer.Form.NFD)
        val sb = StringBuilder(decomposed.length)
        for (ch in decomposed) {
            if (Character.getType(ch) != Character.NON_SPACING_MARK.toInt()) sb.append(ch)
        }
        val lowered = sb.toString().lowercase()
            .replace("œ", "oe").replace("æ", "ae").replace("ß", "ss")
        val collapsed = spaces.replace(lowered, " ").trim()
        return java.text.Normalizer.normalize(collapsed, java.text.Normalizer.Form.NFC)
    }

    fun startsWithLetter(text: String, letter: String): Boolean =
        normalize(text).startsWith(normalize(letter))
}
