package com.idola.game.core

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// ---------------------------------------------------------------------------
// Vues envoyées par le serveur (l'état officiel reste côté serveur).
// ---------------------------------------------------------------------------

@Serializable
data class StandingRow(
    val playerId: String,
    val name: String,
    val avatar: Int,
    val total: Int,
    val position: Int,
    /** Évolution de position par rapport à la manche précédente (positif = progression). */
    val delta: Int,
    val roundPoints: Int,
)

@Serializable
data class ReviewItem(
    val categoryId: String,
    val text: String,
    /** Nombre d'autres joueurs ayant donné la même réponse (après normalisation). */
    val duplicateCount: Int,
    /** Aide à la correction : la réponse ne commence pas par la lettre de la manche. */
    val wrongLetter: Boolean,
)

@Serializable
data class ReviewTask(
    /** Identifiant opaque : ne révèle pas l'auteur de la feuille. */
    val sheetId: String,
    val stage: Int,
    val items: List<ReviewItem>,
    val submitted: Boolean,
)

@Serializable
data class ReviewProgress(val submitted: Int, val total: Int, val stage: Int)

@Serializable
data class AnswerLine(
    val categoryId: String,
    val text: String,
    val decision: Decision?,
    val points: Int,
    val duplicate: Boolean,
    val disputed: Boolean,
)

@Serializable
data class PlayerRoundDetail(val playerId: String, val points: Int, val lines: List<AnswerLine>)

@Serializable
data class RoundResult(val round: Int, val letter: String, val details: List<PlayerRoundDetail>)

@Serializable
data class PlayerResultView(
    val playerId: String,
    val name: String,
    val avatar: Int,
    val points: Int,
    val total: Int,
    /** Null lorsque l'option de révélation des auteurs est désactivée (sauf pour sa propre feuille). */
    val lines: List<AnswerLine>?,
)

@Serializable
data class RoundResultView(
    val round: Int,
    val letter: String,
    val players: List<PlayerResultView>,
    val authorsRevealed: Boolean,
)

@Serializable
data class GameView(
    val roomCode: String,
    val settings: GameSettings,
    val phase: Phase,
    val players: List<PlayerInfo>,
    val me: String,
    val round: Int,
    val totalRounds: Int,
    val letter: String?,
    val usedLetters: List<String>,
    /** Temps restant de la phase courante (null = pas de limite). */
    val phaseRemainingMs: Long?,
    val suspended: Boolean,
    val myAnswers: Map<String, String>,
    val finishedBy: String?,
    val reviewTasks: List<ReviewTask>,
    val reviewProgress: ReviewProgress?,
    val result: RoundResultView?,
    val standings: List<StandingRow>,
)

@Serializable
data class DiscoveryInfo(
    val protocol: Int,
    val code: String,
    val name: String,
    val players: Int,
    val maxPlayers: Int,
    val passwordProtected: Boolean,
    val port: Int,
    val open: Boolean,
    /** Renseigné côté client à partir de l'adresse de l'expéditeur. */
    val ip: String = "",
)

// ---------------------------------------------------------------------------
// Messages WebSocket
// ---------------------------------------------------------------------------

@Serializable
enum class ErrorCode {
    BAD_REQUEST,
    PROTOCOL_MISMATCH,
    BAD_ROOM_CODE,
    BAD_PASSWORD,
    ROOM_FULL,
    GAME_STARTED,
    NAME_TAKEN,
    INVALID_NAME,
    UNKNOWN_SESSION,
    NOT_AUTHENTICATED,
    NOT_HOST,
    WRONG_PHASE,
    INVALID_SETTINGS,
    CANNOT_START,
    INCOMPLETE_REVIEW,
    ALREADY_SUBMITTED,
    TOO_MANY_ATTEMPTS,
}

@Serializable
sealed class ClientMsg {
    @Serializable @SerialName("join")
    data class Join(
        val protocol: Int,
        val roomCode: String,
        val name: String,
        val avatar: Int,
        val password: String? = null,
    ) : ClientMsg()

    @Serializable @SerialName("rejoin")
    data class Rejoin(val protocol: Int, val token: String) : ClientMsg()

    @Serializable @SerialName("ready")
    data class SetReady(val ready: Boolean) : ClientMsg()

    @Serializable @SerialName("settings")
    data class UpdateSettings(val settings: GameSettings) : ClientMsg()

    @Serializable @SerialName("kick")
    data class Kick(val playerId: String) : ClientMsg()

    @Serializable @SerialName("start")
    object StartGame : ClientMsg()

    @Serializable @SerialName("sync")
    data class SyncAnswers(val answers: Map<String, String>) : ClientMsg()

    @Serializable @SerialName("finish")
    data class Finish(val answers: Map<String, String>) : ClientMsg()

    @Serializable @SerialName("review")
    data class SubmitReview(val sheetId: String, val decisions: Map<String, Decision>) : ClientMsg()

    @Serializable @SerialName("next")
    object NextRound : ClientMsg()

    @Serializable @SerialName("end")
    object EndGame : ClientMsg()

    @Serializable @SerialName("resume")
    object Resume : ClientMsg()

    @Serializable @SerialName("leave")
    object Leave : ClientMsg()

    @Serializable @SerialName("ping")
    object Ping : ClientMsg()
}

@Serializable
sealed class ServerMsg {
    @Serializable @SerialName("welcome")
    data class Welcome(val playerId: String, val token: String, val view: GameView) : ServerMsg()

    @Serializable @SerialName("state")
    data class State(val view: GameView) : ServerMsg()

    @Serializable @SerialName("error")
    data class Error(val code: ErrorCode, val message: String) : ServerMsg()

    @Serializable @SerialName("kicked")
    object Kicked : ServerMsg()

    @Serializable @SerialName("pong")
    object Pong : ServerMsg()
}
