package com.titan.assistant.di

import android.content.Context
import com.titan.core.ai.TitanAiClient
import com.titan.core.commands.InstantCommandExecutor
import com.titan.core.database.PreferencesRepository
import com.titan.core.database.TitanDatabase
import com.titan.core.memory.TitanMemoryRepository
import com.titan.core.planner.ReminderScheduler
import com.titan.core.research.ResearchEngine
import com.titan.core.security.GuardEngine
import com.titan.core.security.KeystoreVault
import com.titan.core.voice.GeminiLiveEngine
import com.titan.core.voice.TitanVoiceEngine
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    @Provides @Singleton
    fun provideGuard(): GuardEngine = GuardEngine()

    @Provides @Singleton
    fun provideVault(@ApplicationContext context: Context): KeystoreVault = KeystoreVault(context)

    @Provides @Singleton
    fun provideDatabase(@ApplicationContext context: Context): TitanDatabase = TitanDatabase.build(context)

    @Provides @Singleton
    fun providePreferences(@ApplicationContext context: Context): PreferencesRepository = PreferencesRepository(context)

    @Provides @Singleton
    fun provideAiClient(vault: KeystoreVault): TitanAiClient = TitanAiClient(vault)

    @Provides @Singleton
    fun provideVoiceEngine(@ApplicationContext context: Context): TitanVoiceEngine = TitanVoiceEngine(context)

    @Provides @Singleton
    fun provideGeminiLiveEngine(): GeminiLiveEngine = GeminiLiveEngine()

    @Provides @Singleton
    fun provideMemoryRepo(db: TitanDatabase): TitanMemoryRepository = TitanMemoryRepository(db.memoryDao())

    @Provides @Singleton
    fun provideCommandExecutor(@ApplicationContext context: Context, guard: GuardEngine): InstantCommandExecutor =
        InstantCommandExecutor(context, guard)

    @Provides @Singleton
    fun provideReminderScheduler(@ApplicationContext context: Context): ReminderScheduler = ReminderScheduler(context)

    @Provides @Singleton
    fun provideResearchEngine(): ResearchEngine = ResearchEngine()
}
