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
import com.postpole.dartlane.data.ExpertResultDao
import com.postpole.dartlane.data.MIGRATION_1_2
import com.postpole.dartlane.data.GeneratedLevelSource
import com.postpole.dartlane.data.LevelRepository
import com.postpole.dartlane.data.LevelResultDao
import com.postpole.dartlane.data.LevelSource
import com.postpole.dartlane.data.GameProgress
import com.postpole.dartlane.data.ProgressEraser
import com.postpole.dartlane.ads.AdsConfigSource
import com.postpole.dartlane.ads.AdsController
import com.postpole.dartlane.ads.AdsLevelFlowHooks
import com.postpole.dartlane.ads.AdsPolicy
import com.postpole.dartlane.ads.AdsSdk
import com.postpole.dartlane.ads.AdsStore
import com.postpole.dartlane.ads.ConsentManager
import com.postpole.dartlane.ads.GoogleAdsSdk
import com.postpole.dartlane.ads.InterstitialController
import com.postpole.dartlane.ads.ProPromptCoordinator
import com.postpole.dartlane.ads.ProPromptPolicy
import com.postpole.dartlane.ads.ProPromptSignals
import com.postpole.dartlane.ads.ProPromptStore
import com.postpole.dartlane.billing.ProductIds
import com.postpole.dartlane.ads.RemoteHintConfig
import com.postpole.dartlane.ads.RewardedHintController
import com.postpole.dartlane.ads.RewardedHints
import com.postpole.dartlane.ads.SessionTracker
import com.postpole.dartlane.ads.UmpConsentClient
import com.postpole.dartlane.ads.createAdsConfigSource
import com.postpole.dartlane.data.GameSettings
import com.postpole.dartlane.data.HintAllowance
import com.postpole.dartlane.data.HintBudget
import com.postpole.dartlane.data.HintConfig
import com.postpole.dartlane.data.SettingsRepository
import com.postpole.dartlane.data.ProgressRepository
import com.postpole.dartlane.engine.Track
import com.postpole.dartlane.ui.game.LevelFlowHooks
import com.postpole.dartlane.ui.stats.StatsSource
import com.postpole.dartlane.ui.levels.LevelsSource
import com.postpole.dartlane.analytics.safeScope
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
        Room.databaseBuilder(context, AppDatabase::class.java, "app.db")
            .addMigrations(MIGRATION_1_2)
            .build()

    @Provides
    @Singleton
    fun provideLevelSource(): LevelSource = GeneratedLevelSource()

    @Provides
    @Singleton
    fun provideLevelRepository(source: LevelSource): LevelRepository = LevelRepository(source)

    @Provides
    fun provideGameProgress(progress: ProgressRepository): GameProgress = progress

    @Provides
    fun provideProgressEraser(progress: ProgressRepository): ProgressEraser = progress

    @Provides
    fun provideStatsSource(progress: ProgressRepository, billing: BillingRepository): StatsSource =
        object : StatsSource {
            override fun resultsFor(track: Track) = progress.resultsFor(track)
            override val isPro = billing.isPro
        }

    @Provides
    fun provideLevelsSource(progress: ProgressRepository): LevelsSource =
        object : LevelsSource {
            override fun currentLevelFor(track: Track) = progress.currentLevelFor(track)
            override fun resultsFor(track: Track) = progress.resultsFor(track)
            override fun savedGameLevelFor(track: Track) = progress.savedGameLevelFor(track)
        }

    @Provides
    fun provideLevelFlowHooks(interstitial: InterstitialController, prompts: ProPromptCoordinator): LevelFlowHooks =
        AdsLevelFlowHooks(interstitial, prompts)

    @Provides
    @Singleton
    fun provideProPromptStore(dataStore: DataStore<Preferences>): ProPromptStore = ProPromptStore(dataStore)

    @Provides
    @Singleton
    fun provideProPromptCoordinator(
        store: ProPromptStore,
        sessions: SessionTracker,
        source: AdsConfigSource,
        billing: BillingRepository,
        clock: Clock,
        analytics: Analytics,
    ): ProPromptCoordinator = ProPromptCoordinator(
        store = store,
        sessions = sessions,
        configSource = source,
        entitlements = billing.entitlements,
        price = billing.price(ProductIds.PRO),
        policy = ProPromptPolicy(),
        clock = clock,
        analytics = analytics,
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    )

    @Provides
    fun provideProPromptSignals(coordinator: ProPromptCoordinator): ProPromptSignals = coordinator

    @Provides
    fun provideLevelResultDao(db: AppDatabase): LevelResultDao = db.levelResultDao()

    @Provides
    fun provideExpertResultDao(db: AppDatabase): ExpertResultDao = db.expertResultDao()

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
    fun provideAdsConfigSource(@ApplicationContext context: Context): AdsConfigSource =
        createAdsConfigSource(context)

    @Provides
    @Singleton
    fun provideHintConfig(source: AdsConfigSource): HintConfig = RemoteHintConfig(source)

    @Provides
    @Singleton
    fun provideAdsSdk(@ApplicationContext context: Context): AdsSdk = GoogleAdsSdk(context)

    @Provides
    @Singleton
    fun provideConsentManager(
        @ApplicationContext context: Context,
        sdk: AdsSdk,
        analytics: Analytics,
    ): ConsentManager = ConsentManager(UmpConsentClient(context), sdk, analytics)

    @Provides
    @Singleton
    fun provideSessionTracker(dataStore: DataStore<Preferences>, clock: Clock): SessionTracker =
        SessionTracker(dataStore, clock) { ZoneId.systemDefault() }

    @Provides
    @Singleton
    fun provideAdsStore(dataStore: DataStore<Preferences>): AdsStore = AdsStore(dataStore)

    @Provides
    @Singleton
    fun provideAdsController(
        billing: BillingRepository,
        source: AdsConfigSource,
        consent: ConsentManager,
        sessions: SessionTracker,
        store: AdsStore,
        clock: Clock,
    ): AdsController = AdsController(
        entitlements = billing.entitlements,
        configSource = source,
        consent = consent,
        sessions = sessions,
        store = store,
        policy = AdsPolicy(clock, ZoneId.systemDefault()),
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    )

    @Provides
    @Singleton
    fun provideInterstitialController(
        sdk: AdsSdk,
        ads: AdsController,
        store: AdsStore,
        clock: Clock,
        analytics: Analytics,
    ): InterstitialController = InterstitialController(sdk, ads, store, clock, analytics)

    @Provides
    @Singleton
    fun provideRewardedHintController(
        sdk: AdsSdk,
        ads: AdsController,
        store: AdsStore,
        clock: Clock,
        analytics: Analytics,
    ): RewardedHintController = RewardedHintController(sdk, ads, store, clock, analytics)

    @Provides
    fun provideRewardedHints(controller: RewardedHintController): RewardedHints = controller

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
    fun provideBillingGateway(@ApplicationContext context: Context, analytics: Analytics): BillingGateway =
        PlayBillingGateway(context, onError = analytics::recordNonFatal)

    @Provides
    @Singleton
    fun provideBillingRepository(
        gateway: BillingGateway,
        dataStore: DataStore<Preferences>,
        analytics: Analytics,
    ): BillingRepository = BillingRepository(
        gateway = gateway,
        dataStore = dataStore,
        scope = safeScope(analytics),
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
