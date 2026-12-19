package com.idola.game.core

import org.junit.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class GameEngineTest {

    // ------------------------------------------------------------- lobby

    @Test
    fun joinRejectsDuplicateNameBadPasswordAndFullRoom() {
        val f = Fixture(password = "secret")
        assertEquals(ErrorCode.BAD_PASSWORD, f.engine.join("Anna", 0, "faux").errCode())
        assertTrue(f.engine.join("Anna", 0, "secret") is Outcome.Ok)
        assertEquals(ErrorCode.NAME_TAKEN, f.engine.join("  anna ", 0, "secret").errCode())
        assertEquals(ErrorCode.INVALID_NAME, f.engine.join("   ", 0, "secret").errCode())
        repeat(4) { assertTrue(f.engine.join("P$it", 0, "secret") is Outcome.Ok) }
        assertEquals(ErrorCode.ROOM_FULL, f.engine.join("Trop", 0, "secret").errCode())
    }

    @Test
    fun joinIsRefusedOnceGameStarted() {
        val f = Fixture(extraPlayers = 1)
        f.startGame()
        assertEquals(ErrorCode.GAME_STARTED, f.engine.join("Retard", 0, null).errCode())
    }

    @Test
    fun startRequiresMinimumPlayersAndReadiness() {
        val f = Fixture()
        assertEquals(ErrorCode.CANNOT_START, f.engine.start(f.host).errCode())
        val p = f.addPlayer("Anna")
        assertEquals(ErrorCode.CANNOT_START, f.engine.start(f.host).errCode())
        f.engine.setReady(p, true)
        assertTrue(f.engine.start(f.host) is Outcome.Ok)
        assertEquals(Phase.PLAYING, f.engine.currentPhase)
    }

    @Test
    fun onlyHostCanStartKickAndChangeSettings() {
        val f = Fixture(extraPlayers = 2)
        val p = f.others[0]
        assertEquals(ErrorCode.NOT_HOST, f.engine.start(p).errCode())
        assertEquals(ErrorCode.NOT_HOST, f.engine.kick(p, f.others[1]).errCode())
        assertEquals(ErrorCode.NOT_HOST, f.engine.updateSettings(p, testSettings()).errCode())
        assertTrue(f.engine.kick(f.host, f.others[1]) is Outcome.Ok)
        assertFalse(f.engine.hasPlayer(f.others[1]))
    }

    @Test
    fun invalidSettingsAreRejected() {
        val f = Fixture(extraPlayers = 1)
        val none = testSettings(cats = emptyList())
        assertEquals(ErrorCode.INVALID_SETTINGS, f.engine.updateSettings(f.host, none).errCode())
        val dup = testSettings().let { s -> s.copy(categories = s.categories + Category("x", "pays")) }
        assertTrue(dup.validate().isNotEmpty())
        val tooMany = testSettings(rounds = 20) { it.copy(excludedLetters = "ABCDEFGHIJKLMNOP") }
        assertTrue(tooMany.validate().isNotEmpty())
        assertTrue(testSettings().copy(scoring = ScoringRules(yes = 99)).validate().isNotEmpty())
    }

    // ----------------------------------------------------------- lettres

    @Test
    fun lettersNeverRepeatNorUseExcluded() {
        val s = testSettings(rounds = 22) { it.copy(excludedLetters = "WXYZ", unlimited = true) }
        val f = Fixture(extraPlayers = 1, settings = s)
        f.startGame()
        val seen = mutableListOf<String>()
        repeat(22) {
            val letter = f.engine.viewFor(f.host).letter!!
            seen += letter
            f.finish(f.host) // feuilles vides : correction immédiate
            assertEquals(Phase.ROUND_RESULTS, f.engine.currentPhase)
            assertTrue(f.engine.nextRound(f.host) is Outcome.Ok)
        }
        assertEquals(22, seen.toSet().size)
        assertTrue(seen.none { it in "WXYZ" })
        assertEquals(Phase.FINISHED, f.engine.currentPhase)
    }

    // ----------------------------------------------------------- FINI

    @Test
    fun finishLocksEveryoneAndStartsReview() {
        val f = Fixture(extraPlayers = 2)
        f.startGame()
        val (a, b) = f.others
        f.engine.updateAnswers(a, f.answers("prenom" to "Alice"))
        f.finish(b, f.answers("prenom" to "Bob"))
        assertEquals(Phase.REVIEWING, f.engine.currentPhase)
        assertEquals(ErrorCode.WRONG_PHASE, f.engine.updateAnswers(a, f.answers("prenom" to "Autre")).errCode())
        assertEquals(ErrorCode.WRONG_PHASE, f.engine.finish(a, emptyMap()).errCode())
        assertEquals("Joueur2", f.engine.viewFor(a).finishedBy)
    }

    @Test
    fun timerExpiryLocksTheRound() {
        val f = Fixture(extraPlayers = 1)
        f.startGame()
        f.now += 29_000
        assertFalse(f.engine.tick())
        f.now += 2_000
        assertTrue(f.engine.tick())
        assertNotEquals(Phase.PLAYING, f.engine.currentPhase)
    }

    @Test
    fun drawingPhaseLeadsToPlaying() {
        val f = Fixture(extraPlayers = 1, settings = testSettings(animation = true))
        f.startGame()
        assertEquals(Phase.DRAWING, f.engine.currentPhase)
        f.now += GameEngine.DRAW_MS + 1
        assertTrue(f.engine.tick())
        assertEquals(Phase.PLAYING, f.engine.currentPhase)
    }

    @Test
    fun unlimitedModeNeverExpires() {
        val f = Fixture(extraPlayers = 1, settings = testSettings { it.copy(unlimited = true) })
        f.startGame()
        f.now += 10_000_000
        assertFalse(f.engine.tick())
        assertEquals(null, f.engine.viewFor(f.host).phaseRemainingMs)
    }

    // ------------------------------------------------------ correction

    @Test
    fun nobodyReviewsOwnSheetAndSheetsAreAnonymous() {
        repeat(10) { seed ->
            val f = Fixture(extraPlayers = 3, seed = seed)
            f.startGame()
            f.everyone.forEach { f.engine.updateAnswers(it, f.answers("prenom" to "X$it")) }
            f.finish(f.host, f.answers("prenom" to "Xhost"))
            val ids = f.everyone.toSet()
            val sheetsPerReviewer = f.everyone.associateWith { f.engine.viewFor(it).reviewTasks }
            sheetsPerReviewer.values.forEach { tasks ->
                assertEquals(2, tasks.size) // 4 joueurs, 2 correcteurs par feuille => 2 feuilles chacun
                tasks.forEach { assertTrue(it.sheetId !in ids) } // identifiant opaque
            }
            // une feuille donnée ne peut pas être corrigée par son auteur
            f.everyone.forEach { owner ->
                val ownText = "X$owner".let { if (owner == f.host) "Xhost" else it }
                sheetsPerReviewer[owner]!!.forEach { t -> assertTrue(t.items.none { it.text == ownText }) }
            }
            // chaque feuille a exactement 2 correcteurs
            val reviewersPerSheet = sheetsPerReviewer.values.flatten().groupingBy { it.sheetId }.eachCount()
            assertEquals(4, reviewersPerSheet.size)
            assertTrue(reviewersPerSheet.values.all { it == 2 })
        }
    }

    @Test
    fun reviewMustCoverEveryNonEmptyAnswer() {
        val f = Fixture(extraPlayers = 1)
        f.startGame()
        f.finish(f.others[0], f.answers("prenom" to "Alice", "pays" to "France"))
        val task = f.engine.viewFor(f.host).reviewTasks.single()
        assertEquals(2, task.items.size)
        val partial = mapOf("prenom" to Decision.YES)
        assertEquals(ErrorCode.INCOMPLETE_REVIEW, f.engine.submitReview(f.host, task.sheetId, partial).errCode())
        assertEquals(Phase.REVIEWING, f.engine.currentPhase)
    }

    @Test
    fun scoringMatchesSpecificationExample() {
        val s = testSettings(cats = listOf("prenom", "pays", "animal", "metier", "fruit"))
        val f = Fixture(extraPlayers = 1, settings = s)
        f.startGame()
        val author = f.others[0]
        f.finish(author, f.answers("prenom" to "Mathieu", "pays" to "Madagascar", "animal" to "Mouton", "fruit" to "Mangue"))
        val task = f.engine.viewFor(f.host).reviewTasks.single()
        val decisions = mapOf(
            "prenom" to Decision.YES, "pays" to Decision.TIE, "animal" to Decision.YES, "fruit" to Decision.NO,
        )
        assertTrue(f.engine.submitReview(f.host, task.sheetId, decisions) is Outcome.Ok)
        assertEquals(Phase.ROUND_RESULTS, f.engine.currentPhase)
        val row = f.engine.standings().first { it.playerId == author }
        assertEquals(5, row.total) // 2 + 1 + 2 + 0 + 0
        val lines = f.engine.roundResults().single().details.first { it.playerId == author }.lines
        assertEquals(listOf(2, 1, 2, 0, 0), lines.map { it.points })
        assertEquals(null, lines.first { it.categoryId == "metier" }.decision)
    }

    @Test
    fun customScoringIsApplied() {
        val s = testSettings { it.copy(scoring = ScoringRules(yes = 10, no = -3, tie = 5, empty = -1)) }
        val f = Fixture(extraPlayers = 1, settings = s)
        f.startGame()
        f.finish(f.others[0], f.answers("prenom" to "Alice", "pays" to "France"))
        val task = f.engine.viewFor(f.host).reviewTasks.single()
        f.engine.submitReview(f.host, task.sheetId, mapOf("prenom" to Decision.YES, "pays" to Decision.NO))
        val row = f.engine.standings().first { it.playerId == f.others[0] }
        assertEquals(10 - 3 - 1, row.total) // animal vide = -1
    }

    @Test
    fun duplicatesAreDetectedAfterNormalization() {
        val f = Fixture(extraPlayers = 2)
        f.startGame()
        val (a, b) = f.others
        f.engine.updateAnswers(a, f.answers("animal" to "Éléphant"))
        f.engine.updateAnswers(b, f.answers("animal" to "  elephant "))
        f.finish(f.host, f.answers("animal" to "Lion"))
        // chaque correcteur voit le compteur de doublons sur les feuilles concernées
        val items = f.everyone.flatMap { f.engine.viewFor(it).reviewTasks }.flatMap { it.items }
        assertTrue(items.filter { it.text.trim().lowercase() in listOf("éléphant", "elephant") }.all { it.duplicateCount == 1 })
        assertTrue(items.filter { it.text == "Lion" }.all { it.duplicateCount == 0 })
        // tout le monde valide : les doublons sont marqués dans les résultats, sans validation automatique
        f.everyone.forEach { rid ->
            f.engine.viewFor(rid).reviewTasks.filter { !it.submitted }.forEach { t ->
                f.engine.submitReview(rid, t.sheetId, t.items.associate { it.categoryId to Decision.TIE })
            }
        }
        val lines = f.engine.roundResults().single().details.flatMap { it.lines }
        assertEquals(2, lines.count { it.duplicate })
    }

    @Test
    fun disagreementGoesToThirdPlayerAndMajorityWins() {
        val f = Fixture(extraPlayers = 3)
        f.startGame()
        val author = f.others[0]
        f.finish(author, f.answers("prenom" to "Alice"))
        val reviewers = f.everyone.filter { f.engine.viewFor(it).reviewTasks.isNotEmpty() }
        assertEquals(2, reviewers.size)
        val (r1, r2) = reviewers
        f.engine.submitReview(r1, f.engine.viewFor(r1).reviewTasks.single().sheetId, mapOf("prenom" to Decision.YES))
        f.engine.submitReview(r2, f.engine.viewFor(r2).reviewTasks.single().sheetId, mapOf("prenom" to Decision.NO))
        assertEquals(Phase.REVIEWING, f.engine.currentPhase)
        val third = f.everyone.single { f.engine.viewFor(it).reviewTasks.any { t -> t.stage == 2 } }
        assertTrue(third != author && third != r1 && third != r2)
        val t = f.engine.viewFor(third).reviewTasks.single { it.stage == 2 }
        f.engine.submitReview(third, t.sheetId, mapOf("prenom" to Decision.NO))
        assertEquals(Phase.ROUND_RESULTS, f.engine.currentPhase)
        val line = f.engine.roundResults().single().details.first { it.playerId == author }.lines.first { it.categoryId == "prenom" }
        assertEquals(Decision.NO, line.decision)
        assertTrue(line.disputed)
    }

    @Test
    fun disagreementWithoutThirdPlayerFallsBackToTieAndDoesNotBlock() {
        val f = Fixture(extraPlayers = 2) // 3 joueurs : pas de troisième correcteur possible
        f.startGame()
        val author = f.others[0]
        f.finish(author, f.answers("prenom" to "Alice"))
        val reviewers = f.everyone.filter { f.engine.viewFor(it).reviewTasks.isNotEmpty() }
        assertEquals(2, reviewers.size)
        f.engine.submitReview(reviewers[0], f.engine.viewFor(reviewers[0]).reviewTasks.single().sheetId, mapOf("prenom" to Decision.YES))
        f.engine.submitReview(reviewers[1], f.engine.viewFor(reviewers[1]).reviewTasks.single().sheetId, mapOf("prenom" to Decision.NO))
        assertEquals(Phase.ROUND_RESULTS, f.engine.currentPhase)
        val line = f.engine.roundResults().single().details.first { it.playerId == author }.lines.first { it.categoryId == "prenom" }
        assertEquals(Decision.TIE, line.decision)
        assertEquals(1, line.points)
    }

    @Test
    fun reviewTimeoutNeverBlocksTheGame() {
        val f = Fixture(extraPlayers = 2)
        f.startGame()
        f.finish(f.others[0], f.answers("prenom" to "Alice"))
        f.now += 61_000
        assertTrue(f.engine.tick())
        assertEquals(Phase.ROUND_RESULTS, f.engine.currentPhase)
        // aucune évaluation reçue : réponse unique acceptée par défaut
        val line = f.engine.roundResults().single().details.first { it.playerId == f.others[0] }.lines.first { it.categoryId == "prenom" }
        assertEquals(Decision.YES, line.decision)
    }

    @Test
    fun repeatedSubmissionNeverAwardsPointsTwice() {
        val f = Fixture(extraPlayers = 1)
        f.startGame()
        f.finish(f.others[0], f.answers("prenom" to "Alice"))
        val task = f.engine.viewFor(f.host).reviewTasks.single()
        val d = mapOf("prenom" to Decision.YES)
        assertTrue(f.engine.submitReview(f.host, task.sheetId, d) is Outcome.Ok)
        val before = f.engine.standings().first { it.playerId == f.others[0] }.total
        assertEquals(ErrorCode.WRONG_PHASE, f.engine.submitReview(f.host, task.sheetId, d).errCode())
        assertEquals(before, f.engine.standings().first { it.playerId == f.others[0] }.total)
        assertEquals(1, f.engine.roundResults().size)
    }

    @Test
    fun disconnectedReviewerDoesNotBlockAfterGracePeriod() {
        val f = Fixture(extraPlayers = 1)
        f.startGame()
        f.finish(f.others[0], f.answers("prenom" to "Alice"))
        f.engine.disconnect(f.host) // le seul correcteur disponible
        f.now += GameEngine.DISCONNECT_GRACE_MS + 1
        assertTrue(f.engine.tick())
        assertEquals(Phase.ROUND_RESULTS, f.engine.currentPhase)
    }

    // ------------------------------------------------- reconnexion / classement

    @Test
    fun reconnectionKeepsProgressAndPhase() {
        val f = Fixture(extraPlayers = 1)
        f.startGame()
        val p = f.others[0]
        f.engine.updateAnswers(p, f.answers("prenom" to "Alice"))
        val token = f.engine.export().players.first { it.id == p }.token
        f.engine.disconnect(p)
        assertFalse(f.engine.playerInfos().first { it.id == p }.connected)
        val back = f.engine.rejoin(token)
        assertTrue(back is Outcome.Ok)
        val view = f.engine.viewFor(p)
        assertEquals(Phase.PLAYING, view.phase)
        assertEquals("Alice", view.myAnswers["prenom"])
        assertEquals(ErrorCode.UNKNOWN_SESSION, f.engine.rejoin("mauvais-jeton").errCode())
    }

    @Test
    fun tiedPlayersShareTheSamePosition() {
        val f = Fixture(extraPlayers = 2)
        f.startGame()
        // seul le joueur 3 marque (sa feuille est la seule non vide)
        f.finish(f.others[1], f.answers("prenom" to "Zoe"))
        f.everyone.forEach { rid ->
            f.engine.viewFor(rid).reviewTasks.forEach { t ->
                f.engine.submitReview(rid, t.sheetId, t.items.associate { it.categoryId to Decision.YES })
            }
        }
        val s = f.engine.standings()
        assertEquals(1, s[0].position)
        assertEquals(f.others[1], s[0].playerId)
        assertEquals(2, s[1].position)
        assertEquals(2, s[2].position)
        assertEquals(2, s[0].total)
    }

    @Test
    fun savedGameCanBeRestoredAndResumed() {
        val f = Fixture(extraPlayers = 1)
        f.startGame()
        f.now += 10_000
        val save = f.engine.export()
        assertEquals(20_000L, save.phaseRemainingMs)
        val restored = GameEngine.restore(save, clock = { f.now }, random = kotlin.random.Random(5), idGen = { "n${f.now++}" })
        assertTrue(restored.isSuspended)
        f.now += 500_000
        assertFalse(restored.tick())
        assertEquals(Phase.PLAYING, restored.currentPhase)
        assertTrue(restored.playerInfos().none { it.connected })
        assertTrue(restored.rejoin(save.players[1].token) is Outcome.Ok)
        assertTrue(restored.resume(restored.hostId) is Outcome.Ok)
        assertFalse(restored.isSuspended)
        assertTrue(restored.viewFor(restored.hostId).phaseRemainingMs!! in 19_000L..20_000L)
    }

    @Test
    fun resultsHideOtherSheetsWhenAuthorsAreNotRevealed() {
        val f = Fixture(extraPlayers = 1, settings = testSettings { it.copy(revealAuthors = false) })
        f.startGame()
        f.finish(f.others[0], f.answers("prenom" to "Alice"))
        val task = f.engine.viewFor(f.host).reviewTasks.single()
        f.engine.submitReview(f.host, task.sheetId, mapOf("prenom" to Decision.YES))
        val hostView = f.engine.viewFor(f.host).result!!
        assertTrue(hostView.players.first { it.playerId == f.others[0] }.lines == null)
        assertTrue(hostView.players.first { it.playerId == f.host }.lines != null)
        val authorView = f.engine.viewFor(f.others[0]).result!!
        assertTrue(authorView.players.first { it.playerId == f.others[0] }.lines != null)
    }

    @Test
    fun hostCanEndGameEarlyButNotOthers() {
        val f = Fixture(extraPlayers = 1)
        assertEquals(ErrorCode.WRONG_PHASE, f.engine.endGame(f.host).errCode()) // pas avant le départ
        f.startGame()
        assertEquals(ErrorCode.NOT_HOST, f.engine.endGame(f.others[0]).errCode())
        // fin en pleine manche : la manche inachevée n'est pas comptée
        assertTrue(f.engine.endGame(f.host) is Outcome.Ok)
        assertEquals(Phase.FINISHED, f.engine.currentPhase)
        assertEquals(0, f.engine.roundResults().size)
        assertEquals(ErrorCode.WRONG_PHASE, f.engine.endGame(f.host).errCode())
    }

    @Test
    fun endGameAfterAScoredRoundKeepsItsPoints() {
        val f = Fixture(extraPlayers = 1)
        f.startGame()
        f.finish(f.others[0], f.answers("prenom" to "Alice"))
        val task = f.engine.viewFor(f.host).reviewTasks.single()
        f.engine.submitReview(f.host, task.sheetId, mapOf("prenom" to Decision.YES))
        assertEquals(Phase.ROUND_RESULTS, f.engine.currentPhase)
        assertTrue(f.engine.endGame(f.host) is Outcome.Ok)
        assertEquals(Phase.FINISHED, f.engine.currentPhase)
        assertEquals(2, f.engine.standings().first { it.playerId == f.others[0] }.total)
        assertTrue(f.engine.tick().not()) // plus aucun minuteur actif
    }
}
