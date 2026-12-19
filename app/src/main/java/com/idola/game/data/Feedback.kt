package com.idola.game.data

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import com.idola.game.di.AppScope
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton

/** Effets sonores (tonalités système, aucun fichier audio) et vibrations, selon les paramètres. */
@Singleton
class Feedback @Inject constructor(
    @ApplicationContext context: Context,
    prefs: PrefsRepository,
    @AppScope scope: CoroutineScope,
) {
    @Volatile private var current = AppPrefs()
    private val handler = Handler(Looper.getMainLooper())

    @Suppress("DEPRECATION")
    private val vibrator = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator

    init {
        scope.launch { prefs.prefs.collect { current = it } }
    }

    fun tap() = vibrate(12)
    fun tick() { tone(ToneGenerator.TONE_PROP_BEEP, 70); vibrate(20) }
    fun reveal() { tone(ToneGenerator.TONE_PROP_ACK, 160); vibrate(30) }
    fun success() { tone(ToneGenerator.TONE_PROP_PROMPT, 220); vibrate(40) }
    fun alert() { tone(ToneGenerator.TONE_PROP_NACK, 220); vibrate(80) }

    private fun vibrate(ms: Long) {
        if (!current.vibration) return
        runCatching { vibrator?.vibrate(VibrationEffect.createOneShot(ms, VibrationEffect.DEFAULT_AMPLITUDE)) }
    }

    private fun tone(type: Int, durationMs: Int) {
        if (!current.sound) return
        runCatching {
            val gen = ToneGenerator(AudioManager.STREAM_MUSIC, (current.volume * 100).toInt().coerceIn(1, 100))
            gen.startTone(type, durationMs)
            handler.postDelayed({ gen.release() }, durationMs + 150L)
        }
    }
}
