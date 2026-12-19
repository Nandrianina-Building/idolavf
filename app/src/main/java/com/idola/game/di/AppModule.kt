package com.idola.game.di

import android.content.Context
import androidx.room.Room
import com.idola.game.data.GameDao
import com.idola.game.data.IdolaDatabase
import com.idola.game.net.GameClient
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.serialization.json.Json
import javax.inject.Qualifier
import javax.inject.Singleton

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class AppScope

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    @Provides @Singleton
    fun json(): Json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
        classDiscriminator = "type"
    }

    @Provides @Singleton @AppScope
    fun appScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Provides @Singleton
    fun database(@ApplicationContext context: Context): IdolaDatabase =
        Room.databaseBuilder(context, IdolaDatabase::class.java, "idola.db").build()

    @Provides
    fun dao(db: IdolaDatabase): GameDao = db.dao()

    @Provides @Singleton
    fun gameClient(json: Json, @AppScope scope: CoroutineScope): GameClient = GameClient(json, scope)
}
