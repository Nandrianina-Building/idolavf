package com.idola.game.data

import com.idola.game.core.Phase
import com.idola.game.di.AppScope
import com.idola.game.net.ConnStatus
import com.idola.game.net.GameClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** Mémorise la session de jeu pour permettre la reprise, et l'oublie quand elle n'a plus de sens. */
@Singleton
class SessionKeeper @Inject constructor(
    private val client: GameClient,
    private val prefs: PrefsRepository,
    @AppScope private val scope: CoroutineScope,
) {
    private var started = false

    fun start() {
        if (started) return
        started = true
        client.onSession = { info -> scope.launch { prefs.saveSession(info) } }
        scope.launch {
            client.state.collect { st ->
                val finished = st.view?.phase == Phase.FINISHED
                if (st.status == ConnStatus.KICKED || st.status == ConnStatus.FAILED || finished) {
                    prefs.saveSession(null)
                }
            }
        }
    }
}
