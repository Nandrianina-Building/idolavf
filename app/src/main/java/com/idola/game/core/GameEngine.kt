package com.idola.game.core

import java.security.MessageDigest
import java.util.UUID
import kotlin.random.Random

/**
 * Moteur de jeu faisant autorité. Il ne connaît ni le réseau ni Android :
 * toutes les règles (tirage, verrouillage, correction, doublons, score) vivent ici.
 *
 * Le moteur n'est PAS thread-safe : l'appelant (GameHost) sérialise les accès.
 */
class GameEngine private constructor(
    val roomCode: String,
    private var settings: GameSettings,
    private val passwordHash: String?,
    private val clock: () -> Long,
    private val random: Random,
    private val idGen: () -> String,
) {
    private val players = LinkedHashMap<String, PlayerState>()
    private var phase = Phase.LOBBY
    private var roundNo = 0
    private var round: RoundState? = null
    private val usedLetters = mutableListOf<String>()
    private val results = mutableListOf<RoundResult>()
    private val reviewPairs = mutableListOf<ReviewPair>()
    private var phaseEndsAt: Long? = null
    private var suspended = false
    private var pausedRemainingMs: Long? = null
    private var finishedBy: String? = null
    private lateinit var hostPlayerId: String

    // ------------------------------------------------------------------ accès

    val hostId: String get() = hostPlayerId
    val hostToken: String get() = players.getValue(hostPlayerId).token
    val currentPhase: Phase get() = phase
    val currentSettings: GameSettings get() = settings
    val isSuspended: Boolean get() = suspended
    fun playerInfos(): List<PlayerInfo> = players.values.map { it.toInfo() }
    fun roundResults(): List<RoundResult> = results.toList()
    fun hasPlayer(id: String) = players.containsKey(id)

    // ------------------------------------------------------------ connexion

    fun join(name: String, avatar: Int, password: String?): Outcome<PlayerState> {
        if (phase != Phase.LOBBY) return err(ErrorCode.GAME_STARTED, "La partie a déjà commencé.")
        if (passwordHash != null && !constantTimeEquals(hash(roomCode, password.orEmpty()), passwordHash)) {
            return err(ErrorCode.BAD_PASSWORD, "Mot de passe incorrect.")
        }
        if (players.size >= settings.maxPlayers) return err(ErrorCode.ROOM_FULL, "La salle est complète.")
        val clean = cleanName(name) ?: return err(ErrorCode.INVALID_NAME, "Pseudonyme invalide (1 à $MAX_NAME_LENGTH caractères).")
        if (nameTaken(clean, null)) return err(ErrorCode.NAME_TAKEN, "Ce pseudonyme est déjà utilisé dans la salle.")
        val p = PlayerState(id = idGen(), name = clean, avatar = avatar.coerceAtLeast(0), token = idGen())
        players[p.id] = p
        return Outcome.Ok(p)
    }

    fun rejoin(token: String): Outcome<PlayerState> {
        val p = players.values.firstOrNull { constantTimeEquals(it.token, token) }
            ?: return err(ErrorCode.UNKNOWN_SESSION, "Session inconnue ou expirée.")
        p.connected = true
        p.disconnectedAt = null
        return Outcome.Ok(p)
    }

    fun disconnect(playerId: String) {
        val p = players[playerId] ?: return
        if (!p.connected) return
        p.connected = false
        p.disconnectedAt = clock()
    }

    /** Départ volontaire : retiré du salon avant le début, simplement déconnecté ensuite. */
    fun leave(playerId: String) {
        val p = players[playerId] ?: return
        if (phase == Phase.LOBBY && !p.isHost) players.remove(playerId) else disconnect(playerId)
    }

    // ---------------------------------------------------------------- lobby

    fun setReady(playerId: String, ready: Boolean): Outcome<Unit> {
        if (phase != Phase.LOBBY) return wrongPhase()
        val p = players[playerId] ?: return err(ErrorCode.UNKNOWN_SESSION, "Joueur inconnu.")
        p.ready = ready
        return Outcome.Ok(Unit)
    }

    fun updateSettings(playerId: String, newSettings: GameSettings): Outcome<Unit> {
        hostCheck(playerId)?.let { return it }
        if (phase != Phase.LOBBY) return wrongPhase()
        val s = newSettings.copy(passwordProtected = passwordHash != null)
        val errors = s.validate()
        if (errors.isNotEmpty()) return err(ErrorCode.INVALID_SETTINGS, errors.first())
        if (s.maxPlayers < players.size) return err(ErrorCode.INVALID_SETTINGS, "Il y a déjà ${players.size} joueurs dans la salle.")
        settings = s
        return Outcome.Ok(Unit)
    }

    fun kick(hostId: String, targetId: String): Outcome<PlayerState> {
        hostCheck(hostId)?.let { return it }
        if (phase != Phase.LOBBY) return wrongPhase()
        if (targetId == hostId) return err(ErrorCode.BAD_REQUEST, "L'hôte ne peut pas s'expulser.")
        val removed = players.remove(targetId) ?: return err(ErrorCode.BAD_REQUEST, "Joueur introuvable.")
        return Outcome.Ok(removed)
    }

    fun start(hostId: String): Outcome<Unit> {
        hostCheck(hostId)?.let { return it }
        if (phase != Phase.LOBBY) return wrongPhase()
        val errors = settings.validate()
        if (errors.isNotEmpty()) return err(ErrorCode.INVALID_SETTINGS, errors.first())
        val connected = players.values.filter { it.connected }
        if (connected.size < MIN_PLAYERS) return err(ErrorCode.CANNOT_START, "Il faut au moins $MIN_PLAYERS joueurs connectés.")
        if (connected.any { !it.isHost && !it.ready }) return err(ErrorCode.CANNOT_START, "Tous les joueurs doivent être prêts.")
        players.values.removeAll { !it.connected }
        startRound()
        return Outcome.Ok(Unit)
    }

    // ----------------------------------------------------------------- manche

    fun updateAnswers(playerId: String, answers: Map<String, String>): Outcome<Unit> {
        val r = round
        if (phase != Phase.PLAYING || r == null || r.locked) return wrongPhase()
        if (!players.containsKey(playerId)) return err(ErrorCode.UNKNOWN_SESSION, "Joueur inconnu.")
        r.answers[playerId] = sanitize(answers)
        return Outcome.Ok(Unit)
    }

    /** Bouton FINI : verrouille la feuille de tous les joueurs et lance la correction. */
    fun finish(playerId: String, answers: Map<String, String>): Outcome<Unit> {
        val r = round
        if (phase != Phase.PLAYING || r == null || r.locked) return wrongPhase()
        if (!players.containsKey(playerId)) return err(ErrorCode.UNKNOWN_SESSION, "Joueur inconnu.")
        r.answers[playerId] = sanitize(answers)
        lockAndReview(playerId)
        return Outcome.Ok(Unit)
    }

    fun submitReview(playerId: String, sheetId: String, decisions: Map<String, Decision>): Outcome<Unit> {
        val r = round
        if (phase != Phase.REVIEWING || r == null) return wrongPhase()
        val a = r.assignments.firstOrNull { it.reviewerId == playerId && it.sheetId == sheetId && it.stage == r.stage }
            ?: return err(ErrorCode.BAD_REQUEST, "Cette feuille ne vous est pas attribuée.")
        if (a.submitted) return err(ErrorCode.ALREADY_SUBMITTED, "Feuille déjà soumise.")
        if (!a.categoryIds.all { it in decisions }) {
            return err(ErrorCode.INCOMPLETE_REVIEW, "Toutes les réponses non vides doivent être évaluées.")
        }
        a.categoryIds.forEach { c -> r.votes += Vote(a.ownerId, c, playerId, decisions.getValue(c)) }
        a.submitted = true
        advanceReview()
        return Outcome.Ok(Unit)
    }

    fun nextRound(hostId: String): Outcome<Unit> {
        hostCheck(hostId)?.let { return it }
        if (phase != Phase.ROUND_RESULTS) return wrongPhase()
        if (roundNo >= settings.rounds || availableLetters().isEmpty()) {
            phase = Phase.FINISHED
            phaseEndsAt = null
        } else {
            startRound()
        }
        return Outcome.Ok(Unit)
    }

    /**
     * Fin anticipée décidée par l'hôte, à tout moment après le démarrage.
     * La manche en cours (non terminée) n'est pas comptée : le classement final porte sur les manches déjà notées.
     */
    fun endGame(hostId: String): Outcome<Unit> {
        hostCheck(hostId)?.let { return it }
        if (phase == Phase.LOBBY || phase == Phase.FINISHED) return wrongPhase()
        phase = Phase.FINISHED
        phaseEndsAt = null
        suspended = false
        pausedRemainingMs = null
        return Outcome.Ok(Unit)
    }

    /** Reprise d'une partie restaurée (les minuteurs étaient figés). */
    fun resume(hostId: String): Outcome<Unit> {
        hostCheck(hostId)?.let { return it }
        if (!suspended) return Outcome.Ok(Unit)
        phaseEndsAt = pausedRemainingMs?.let { clock() + it }
        pausedRemainingMs = null
        suspended = false
        return Outcome.Ok(Unit)
    }

    /** Fait avancer les minuteurs. Retourne true si l'état a changé. */
    fun tick(): Boolean {
        if (suspended) return false
        val now = clock()
        val end = phaseEndsAt
        return when (phase) {
            Phase.DRAWING -> if (end != null && now >= end) { enterPlaying(); true } else false
            Phase.PLAYING -> if (end != null && now >= end) { lockAndReview(null); true } else false
            Phase.REVIEWING -> advanceReview()
            else -> false
        }
    }

    // ---------------------------------------------------------------- interne

    private fun availableLetters(): List<Char> =
        settings.availableLetters.filter { it.toString() !in usedLetters }

    private fun startRound() {
        val pool = availableLetters()
        val letter = pool[random.nextInt(pool.size)].toString()
        usedLetters += letter
        roundNo += 1
        round = RoundState(number = roundNo, letter = letter)
        finishedBy = null
        if (settings.drawAnimation) {
            phase = Phase.DRAWING
            phaseEndsAt = clock() + DRAW_MS
        } else {
            enterPlaying()
        }
    }

    private fun enterPlaying() {
        phase = Phase.PLAYING
        phaseEndsAt = if (settings.unlimited) null else clock() + settings.timerSeconds * 1000L
    }

    private fun lockAndReview(finisher: String?) {
        val r = round ?: return
        r.locked = true
        finishedBy = finisher
        startReview(r)
    }

    private fun startReview(r: RoundState) {
        phase = Phase.REVIEWING
        r.stage = 1
        val cats = settings.activeCategories
        val authors = players.keys.filter { pid -> cats.any { r.answer(pid, it.id).isNotBlank() } }
        val reviewers = players.values.filter { it.connected }.map { it.id }
        val perSheet = if (reviewers.size >= 3) 2 else 1
        authors.forEach { r.sheetIds[idGen()] = it }
        val pairs = ReviewAssigner.assign(
            authors, reviewers, perSheet, reviewPairs.map { it.reviewerId to it.ownerId }.toSet(), random,
        )
        for ((reviewer, owner) in pairs) {
            val needed = cats.filter { r.answer(owner, it.id).isNotBlank() }.map { it.id }
            r.assignments += Assignment(reviewer, r.sheetIdOf(owner)!!, owner, 1, needed)
            reviewPairs += ReviewPair(reviewer, owner)
        }
        phaseEndsAt = clock() + settings.reviewTimeoutSeconds * 1000L
        advanceReview()
    }

    private fun stageComplete(r: RoundState): Boolean {
        val now = clock()
        return r.assignments.filter { it.stage == r.stage }.all { a ->
            val p = players[a.reviewerId]
            a.submitted || p == null ||
                (!p.connected && now - (p.disconnectedAt ?: now) >= DISCONNECT_GRACE_MS)
        }
    }

    private fun advanceReview(): Boolean {
        val r = round ?: return false
        var changed = false
        while (phase == Phase.REVIEWING) {
            val end = phaseEndsAt
            val timedOut = end != null && clock() >= end
            if (!stageComplete(r) && !timedOut) break
            // Les feuilles non rendues sont abandonnées : le score se fait sur les votes reçus.
            r.assignments.filter { it.stage == r.stage && !it.submitted }.forEach { it.submitted = true }
            changed = true
            if (r.stage == 1 && createTiebreaks(r)) {
                r.stage = 2
                phaseEndsAt = clock() + maxOf(15, settings.reviewTimeoutSeconds / 2) * 1000L
            } else {
                scoreRound(r)
            }
        }
        return changed
    }

    /** Désigne un troisième joueur pour chaque réponse en litige. */
    private fun createTiebreaks(r: RoundState): Boolean {
        val cats = settings.activeCategories
        val connected = players.values.filter { it.connected }.map { it.id }.shuffled(random)
        val load = mutableMapOf<String, Int>()
        val grouped = LinkedHashMap<Pair<String, String>, MutableList<String>>()
        for (owner in r.sheetIds.values) {
            for (c in cats) {
                val votes = r.votes.filter { it.ownerId == owner && it.categoryId == c.id }
                if (votes.map { it.decision }.distinct().size < 2) continue
                val used = votes.map { it.reviewerId }.toSet()
                val third = connected.filter { it != owner && it !in used }.minByOrNull { load[it] ?: 0 } ?: continue
                load[third] = (load[third] ?: 0) + 1
                grouped.getOrPut(third to owner) { mutableListOf() } += c.id
            }
        }
        for ((key, categoryIds) in grouped) {
            r.assignments += Assignment(key.first, r.sheetIdOf(key.second)!!, key.second, 2, categoryIds)
            reviewPairs += ReviewPair(key.first, key.second)
        }
        return grouped.isNotEmpty()
    }

    /**
     * Décision finale : majorité des évaluations. Règle de secours (aucune majorité
     * claire, ou aucun troisième correcteur disponible) : ÉGALITÉ, la décision
     * intermédiaire. Sans aucune évaluation : OUI si la réponse est unique, ÉGALITÉ si doublon.
     */
    internal fun resolve(votes: List<Decision>, duplicate: Boolean): Decision {
        if (votes.isEmpty()) return if (duplicate) Decision.TIE else Decision.YES
        val counts = votes.groupingBy { it }.eachCount()
        val top = counts.values.max()
        val leaders = counts.filterValues { it == top }.keys
        return if (leaders.size == 1) leaders.first() else Decision.TIE
    }

    private fun scoreRound(r: RoundState) {
        phaseEndsAt = null
        if (results.none { it.round == r.number }) { // idempotent : jamais de double attribution
            val cats = settings.activeCategories
            val rules = settings.scoring
            val dupCounts: Map<String, Map<String, Int>> = cats.associate { c ->
                c.id to players.keys
                    .map { r.answer(it, c.id) }
                    .filter { it.isNotBlank() }
                    .groupingBy { TextNormalizer.normalize(it) }
                    .eachCount()
            }
            val details = players.keys.map { pid ->
                val lines = cats.map { c ->
                    val text = r.answer(pid, c.id)
                    if (text.isBlank()) {
                        AnswerLine(c.id, "", null, rules.empty, duplicate = false, disputed = false)
                    } else {
                        val votes = r.votes.filter { it.ownerId == pid && it.categoryId == c.id }.map { it.decision }
                        val dup = (dupCounts.getValue(c.id)[TextNormalizer.normalize(text)] ?: 1) > 1
                        val decision = resolve(votes, dup)
                        AnswerLine(c.id, text, decision, rules.pointsFor(decision), dup, votes.distinct().size > 1)
                    }
                }
                PlayerRoundDetail(pid, lines.sumOf { it.points }, lines)
            }
            results += RoundResult(r.number, r.letter, details)
        }
        phase = Phase.ROUND_RESULTS
    }

    // --------------------------------------------------------------- classement

    private fun totals(through: Int): Map<String, Int> = players.keys.associateWith { pid ->
        results.filter { it.round <= through }.sumOf { rr -> rr.details.firstOrNull { it.playerId == pid }?.points ?: 0 }
    }

    private fun positions(totals: Map<String, Int>): Map<String, Int> =
        totals.mapValues { (_, t) -> 1 + totals.values.count { it > t } }

    fun standings(): List<StandingRow> {
        val through = results.lastOrNull()?.round ?: 0
        val now = totals(through)
        val pos = positions(now)
        val prevPos = if (through >= 2) positions(totals(through - 1)) else null
        val last = results.lastOrNull()
        return players.values
            .map { p ->
                StandingRow(
                    playerId = p.id, name = p.name, avatar = p.avatar,
                    total = now.getValue(p.id), position = pos.getValue(p.id),
                    delta = prevPos?.let { it.getValue(p.id) - pos.getValue(p.id) } ?: 0,
                    roundPoints = last?.details?.firstOrNull { it.playerId == p.id }?.points ?: 0,
                )
            }
            .sortedWith(compareBy({ it.position }, { it.name.lowercase() }))
    }

    // -------------------------------------------------------------------- vues

    fun viewFor(playerId: String): GameView {
        val r = round
        val tasks = if (phase == Phase.REVIEWING && r != null) {
            r.assignments.filter { it.reviewerId == playerId }.map { a ->
                ReviewTask(a.sheetId, a.stage, a.categoryIds.map { cid -> reviewItem(r, a.ownerId, cid) }, a.submitted)
            }
        } else emptyList()
        val progress = if (phase == Phase.REVIEWING && r != null) {
            val cur = r.assignments.filter { it.stage == r.stage }
            ReviewProgress(cur.count { it.submitted }, cur.size, r.stage)
        } else null
        val resultView = if ((phase == Phase.ROUND_RESULTS || phase == Phase.FINISHED) && results.isNotEmpty()) {
            buildResultView(results.last(), playerId)
        } else null
        val remaining = if (suspended) pausedRemainingMs else phaseEndsAt?.let { (it - clock()).coerceAtLeast(0) }
        return GameView(
            roomCode = roomCode,
            settings = settings,
            phase = phase,
            players = playerInfos(),
            me = playerId,
            round = roundNo,
            totalRounds = settings.rounds,
            letter = r?.letter?.takeIf { phase != Phase.LOBBY },
            usedLetters = usedLetters.toList(),
            phaseRemainingMs = remaining,
            suspended = suspended,
            myAnswers = if (phase == Phase.PLAYING || phase == Phase.DRAWING) r?.answers?.get(playerId).orEmpty() else emptyMap(),
            finishedBy = finishedBy?.let { players[it]?.name },
            reviewTasks = tasks,
            reviewProgress = progress,
            result = resultView,
            standings = standings(),
        )
    }

    private fun reviewItem(r: RoundState, ownerId: String, categoryId: String): ReviewItem {
        val text = r.answer(ownerId, categoryId)
        val norm = TextNormalizer.normalize(text)
        val others = players.keys.count { it != ownerId && TextNormalizer.normalize(r.answer(it, categoryId)) == norm && norm.isNotEmpty() }
        return ReviewItem(categoryId, text, others, !TextNormalizer.startsWithLetter(text, r.letter))
    }

    private fun buildResultView(rr: RoundResult, viewer: String): RoundResultView {
        val totals = totals(rr.round)
        val reveal = settings.revealAuthors
        val rows = rr.details.mapNotNull { d ->
            val p = players[d.playerId] ?: return@mapNotNull null
            PlayerResultView(
                playerId = p.id, name = p.name, avatar = p.avatar, points = d.points,
                total = totals.getValue(p.id),
                lines = if (reveal || p.id == viewer) d.lines else null,
            )
        }.sortedWith(compareByDescending<PlayerResultView> { it.points }.thenBy { it.name.lowercase() })
        return RoundResultView(rr.round, rr.letter, rows, reveal)
    }

    fun discoveryInfo(port: Int) = DiscoveryInfo(
        protocol = PROTOCOL_VERSION, code = roomCode, name = settings.roomName,
        players = players.values.count { it.connected }, maxPlayers = settings.maxPlayers,
        passwordProtected = passwordHash != null, port = port,
        open = phase == Phase.LOBBY && players.size < settings.maxPlayers,
    )

    // ------------------------------------------------------------ persistance

    fun export(): GameSave = GameSave(
        version = 1, roomCode = roomCode, settings = settings, passwordHash = passwordHash,
        players = players.values.map { it.copy() }, phase = phase, roundNo = roundNo, round = round,
        usedLetters = usedLetters.toList(), results = results.toList(), reviewPairs = reviewPairs.toList(),
        phaseRemainingMs = if (suspended) pausedRemainingMs else phaseEndsAt?.let { (it - clock()).coerceAtLeast(0) },
        finishedBy = finishedBy, savedAt = clock(),
    )

    // ---------------------------------------------------------------- utilitaires

    private fun PlayerState.toInfo() = PlayerInfo(id, name, avatar, connected, ready || isHost, isHost)

    private fun sanitize(raw: Map<String, String>): MutableMap<String, String> {
        val ids = settings.activeCategories.map { it.id }.toSet()
        return raw.filterKeys { it in ids }
            .mapValues { it.value.replace(Regex("[\\r\\n\\t]+"), " ").trim().take(MAX_ANSWER_LENGTH) }
            .toMutableMap()
    }

    private fun cleanName(raw: String): String? {
        val n = raw.trim().replace(Regex("\\s+"), " ")
        return n.takeIf { it.isNotEmpty() && it.length <= MAX_NAME_LENGTH }
    }

    private fun nameTaken(name: String, exceptId: String?) =
        players.values.any { it.id != exceptId && TextNormalizer.normalize(it.name) == TextNormalizer.normalize(name) }

    private fun hostCheck(playerId: String): Outcome.Err? =
        if (playerId != hostPlayerId) Outcome.Err(ErrorCode.NOT_HOST, "Action réservée à l'hôte.") else null

    private fun wrongPhase() = err(ErrorCode.WRONG_PHASE, "Action impossible dans la phase actuelle.")

    private fun err(code: ErrorCode, message: String) = Outcome.Err(code, message)

    companion object {
        const val DRAW_MS = 3500L
        const val DISCONNECT_GRACE_MS = 15_000L

        fun hash(roomCode: String, password: String): String {
            val bytes = MessageDigest.getInstance("SHA-256").digest("$roomCode:$password".toByteArray())
            return bytes.joinToString("") { "%02x".format(it) }
        }

        fun constantTimeEquals(a: String, b: String): Boolean =
            MessageDigest.isEqual(a.toByteArray(), b.toByteArray())

        fun create(
            roomCode: String,
            settings: GameSettings,
            password: String?,
            hostName: String,
            hostAvatar: Int,
            clock: () -> Long = { System.currentTimeMillis() },
            random: Random = Random.Default,
            idGen: () -> String = { UUID.randomUUID().toString() },
        ): GameEngine {
            val protectedRoom = !password.isNullOrEmpty()
            val s = settings.copy(passwordProtected = protectedRoom)
            val errors = s.validate()
            require(errors.isEmpty()) { errors.first() }
            val engine = GameEngine(roomCode, s, if (protectedRoom) hash(roomCode, password!!) else null, clock, random, idGen)
            val name = engine.cleanName(hostName) ?: "Hôte"
            val host = PlayerState(id = idGen(), name = name, avatar = hostAvatar.coerceAtLeast(0), token = idGen(), isHost = true)
            engine.players[host.id] = host
            engine.hostPlayerId = host.id
            return engine
        }

        /** Restaure une partie sauvegardée : tous les joueurs sont déconnectés, minuteurs figés. */
        fun restore(
            save: GameSave,
            clock: () -> Long = { System.currentTimeMillis() },
            random: Random = Random.Default,
            idGen: () -> String = { UUID.randomUUID().toString() },
        ): GameEngine {
            val e = GameEngine(save.roomCode, save.settings, save.passwordHash, clock, random, idGen)
            val now = clock()
            save.players.forEach { e.players[it.id] = it.copy(connected = false, disconnectedAt = now) }
            e.hostPlayerId = save.players.first { it.isHost }.id
            e.phase = save.phase
            e.roundNo = save.roundNo
            e.round = save.round
            e.usedLetters += save.usedLetters
            e.results += save.results
            e.reviewPairs += save.reviewPairs
            e.finishedBy = save.finishedBy
            if (save.phase in setOf(Phase.DRAWING, Phase.PLAYING, Phase.REVIEWING)) {
                e.suspended = true
                e.pausedRemainingMs = save.phaseRemainingMs
            }
            return e
        }
    }
}
