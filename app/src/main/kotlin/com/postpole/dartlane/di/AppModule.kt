package com.postpole.dartlane.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.room.Room
import com.postpole.dartlane.analytics.Analytics
import com.postpole.dartlane.analytics.createAnalytics
import com.postpole.dartlane.review.ReviewPolicy
import com.postpole.dartlane.review.ReviewPrompter
import com.postpole.dartlane.billing.BillingGateway
import com.postpole.dartlane.billing.BillingRepository
import com.postpole.dartlane.billing.PlayBillingGateway
import com.postpole.dartlane.data.AppDatabase
import com.postpole.dartlane.data.GeneratedLevelSource
import com.postpole.dartlane.data.LevelRepository
import com.postpole.dartlane.data.LevelResultDao
import com.postpole.dartlane.data.LevelSource
import com.postpole.dartlane.data.GameProgress
import com.postpole.dartlane.data.DefaultHintConfig
import com.postpole.dartlane.data.GameSettings
import com.postpole.dartlane.data.HintAllowance
import com.postpole.dartlane.data.HintBudget
import com.postpole.dartlane.data.HintConfig
import com.postpole.dartlane.data.SettingsRepository
import com.postpole.dartlane.data.ProgressRepository
import com.postpole.dartlane.ui.game.DefaultLevelFlowHooks
import com.postpole.dartlane.ui.game.LevelFlowHooks
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.time.Clock
import java.time.ZoneId
import javax.inject.Named
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): AppDatabase =
        Room.databaseBuilder(context, AppDatabase::class.java, "app.db").build()

    @Provides
    @Singleton
    fun provideLevelSource(): LevelSource = GeneratedLevelSource()

    @Provides
    @Singleton
    fun provideLevelRepository(source: LevelSource): LevelRepository = LevelRepository(source)

    @Provides
    fun provideGameProgress(progress: ProgressRepository): GameProgress = progress

    @Provides
    fun provideLevelFlowHooks(): LevelFlowHooks = DefaultLevelFlowHooks()

    @Provides
    fun provideLevelResultDao(db: AppDatabase): LevelResultDao = db.levelResultDao()

    @Provides
    @Singleton
    fun provideClock(): Clock = Clock.systemDefaultZone()

    @Provides
    @Singleton
    @Named("progress")
    fun provideProgressDataStore(@ApplicationContext context: Context): DataStore<Preferences> =
        PreferenceDataStoreFactory.create { context.preferencesDataStoreFile("progress") }

    @Provides
    @Singleton
    fun provideHintConfig(): HintConfig = DefaultHintConfig()

    @Provides
    @Singleton
    fun provideHintBudget(
        @Named("progress") dataStore: DataStore<Preferences>,
        clock: Clock,
        config: HintConfig,
    ): HintBudget = HintAllowance(dataStore, clock, config) { ZoneId.systemDefault() }

    @Provides
    fun provideGameSettings(settings: SettingsRepository): GameSettings = settings

    @Provides
    @Singleton
    fun provideBillingGateway(@ApplicationContext context: Context): BillingGateway =
        PlayBillingGateway(context)

    @Provides
    @Singleton
    fun provideBillingRepository(
        gateway: BillingGateway,
        dataStore: DataStore<Preferences>,
        analytics: Analytics,
    ): BillingRepository = BillingRepository(
        gateway = gateway,
        dataStore = dataStore,
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
        analytics = analytics,
    )

    @Provides
    @Singleton
    fun provideAnalytics(@ApplicationContext context: Context): Analytics = createAnalytics(context)

    @Provides
    fun provideReviewPrompter(policy: ReviewPolicy): ReviewPrompter = policy

    @Provides
    @Singleton
    fun provideDataStore(@ApplicationContext context: Context): DataStore<Preferences> =
        PreferenceDataStoreFactory.create { context.preferencesDataStoreFile("settings") }
}
