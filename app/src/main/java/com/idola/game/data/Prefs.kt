package com.idola.game.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.idola.game.net.SessionInfo
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.serialization.json.Json
import javax.inject.Inject
import javax.inject.Singleton

private val Context.dataStore by preferencesDataStore(name = "idola_prefs")

/** Préférences locales : conservées sur le téléphone, jamais envoyées ailleurs. */
data class AppPrefs(
    val nickname: String = "",
    val avatar: Int = 0,
    val darkTheme: Boolean = true,
    val sound: Boolean = true,
    val volume: Float = 0.7f,
    val animations: Boolean = true,
    val vibration: Boolean = true,
    val textScale: Float = 1f,
)

@Singleton
class PrefsRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val json: Json,
) {
    private object K {
        val nickname = stringPreferencesKey("nickname")
        val avatar = intPreferencesKey("avatar")
        val dark = booleanPreferencesKey("dark")
        val sound = booleanPreferencesKey("sound")
        val volume = floatPreferencesKey("volume")
        val animations = booleanPreferencesKey("animations")
        val vibration = booleanPreferencesKey("vibration")
        val textScale = floatPreferencesKey("text_scale")
        val session = stringPreferencesKey("session")
    }

    private val data: Flow<Preferences> = context.dataStore.data.catch { emit(emptyPreferences()) }

    val prefs: Flow<AppPrefs> = data.map { p ->
        AppPrefs(
            nickname = p[K.nickname].orEmpty(),
            avatar = p[K.avatar] ?: 0,
            darkTheme = p[K.dark] ?: true,
            sound = p[K.sound] ?: true,
            volume = p[K.volume] ?: 0.7f,
            animations = p[K.animations] ?: true,
            vibration = p[K.vibration] ?: true,
            textScale = p[K.textScale] ?: 1f,
        )
    }

    val session: Flow<SessionInfo?> = data.map { p ->
        p[K.session]?.let { runCatching { json.decodeFromString(SessionInfo.serializer(), it) }.getOrNull() }
    }

    suspend fun setNickname(v: String) = context.dataStore.edit { it[K.nickname] = v.trim().take(20) }
    suspend fun setAvatar(v: Int) = context.dataStore.edit { it[K.avatar] = v }
    suspend fun setDark(v: Boolean) = context.dataStore.edit { it[K.dark] = v }
    suspend fun setSound(v: Boolean) = context.dataStore.edit { it[K.sound] = v }
    suspend fun setVolume(v: Float) = context.dataStore.edit { it[K.volume] = v.coerceIn(0f, 1f) }
    suspend fun setAnimations(v: Boolean) = context.dataStore.edit { it[K.animations] = v }
    suspend fun setVibration(v: Boolean) = context.dataStore.edit { it[K.vibration] = v }
    suspend fun setTextScale(v: Float) = context.dataStore.edit { it[K.textScale] = v.coerceIn(0.85f, 1.4f) }

    suspend fun saveSession(info: SessionInfo?) {
        context.dataStore.edit {
            if (info == null) it.remove(K.session) else it[K.session] = json.encodeToString(SessionInfo.serializer(), info)
        }
    }
}
