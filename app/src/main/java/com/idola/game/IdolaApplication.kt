package com.idola.game

import android.app.Application
import com.idola.game.data.SessionKeeper
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class IdolaApplication : Application() {
    @Inject lateinit var sessionKeeper: SessionKeeper

    override fun onCreate() {
        super.onCreate()
        sessionKeeper.start()
    }
}
