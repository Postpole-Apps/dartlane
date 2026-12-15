package com.postpole.dartlane.ads

import android.content.Context
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.remoteconfig.FirebaseRemoteConfig
import com.google.firebase.remoteconfig.FirebaseRemoteConfigSettings
import com.postpole.dartlane.R
import com.postpole.dartlane.data.HintConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Every Remote Config key this app reads. */
object ConfigKeys {
    const val ADS_ENABLED = "ads_enabled"
    const val BANNER_ENABLED = "ads_banner_enabled"
    const val INTERSTITIAL_ENABLED = "ads_interstitial_enabled"
    const val REWARDED_ENABLED = "ads_rewarded_enabled"
    const val NATIVE_ENABLED = "ads_native_enabled"
    const val APP_OPEN_ENABLED = "ads_app_open_enabled"
    const val BLOCK_FIRST_SESSION = "ads_interstitial_block_first_session"
    const val MIN_INSTALL_DAYS = "ads_interstitial_min_install_days"
    const val MIN_INTERVAL_SEC = "ads_interstitial_min_interval_sec"
    const val MAX_PER_SESSION = "ads_interstitial_max_per_session"
    const val MAX_PER_DAY = "ads_interstitial_max_per_day"
    const val REWARDED_DAILY_LIMIT = "ads_rewarded_daily_limit"
    const val MAX_CONTENT_RATING = "ads_max_content_rating"
    const val INTERSTITIAL_MIN_LEVEL = "dl_interstitial_min_level"
    const val INTERSTITIAL_EVERY_LEVELS = "dl_interstitial_every_levels"
    const val FREE_HINTS_PER_DAY = "dl_free_hints_per_day"
    const val PRO_AUTO_PROMPT_ENABLED = "pro_auto_prompt_enabled"
    const val PRO_AUTO_PROMPT_MIN_SESSION = "pro_auto_prompt_min_session"
    const val AUTO_CLEARS_THRESHOLD = "dl_auto_clears_threshold"
}

/**
 * The ad and hint settings after clamping. The default values are the Remote Config defaults, so
 * `AdsConfig()` is what applies until the first fetch and when a fetch fails.
 */
data class AdsConfig(
    val adsEnabled: Boolean = true,
    val bannerEnabled: Boolean = true,
    val interstitialEnabled: Boolean = true,
    val rewardedEnabled: Boolean = false,
    /** Not built: always false. */
    val nativeEnabled: Boolean = false,
    /** Not built: always false. */
    val appOpenEnabled: Boolean = false,
    /** Always true: a false from Remote Config is ignored. */
    val blockFirstSession: Boolean = true,
    val minInstallDays: Int = 3,
    val minIntervalSec: Int = 480,
    val maxPerSession: Int = 1,
    val maxPerDay: Int = 3,
    val rewardedDailyLimit: Int = 1,
    /** `PG`, or `G`. */
    val maxContentRating: String = RATING_PG,
    val interstitialMinLevel: Int = 10,
    val interstitialEveryLevels: Int = 3,
    val freeHintsPerDay: Int = 3,
    /** The automatic Pro prompt settings, already clamped. */
    val proPrompt: ProPromptConfig = ProPromptConfig(),
) {
    companion object {
        const val RATING_G = "G"
        const val RATING_PG = "PG"

        /**
         * Builds the config from raw Remote Config strings. A missing or unreadable value uses its
         * default; a number outside its range is clamped to the nearest end.
         */
        fun from(raw: Map<String, String>): AdsConfig {
            val d = AdsConfig()
            fun bool(key: String, default: Boolean): Boolean = when (raw[key]?.trim()?.lowercase()) {
                "true" -> true
                "false" -> false
                else -> default
            }
            fun int(key: String, default: Int, range: IntRange): Int =
                raw[key]?.trim()?.toLongOrNull()?.coerceIn(range.first.toLong(), range.last.toLong())?.toInt()
                    ?: default
            return AdsConfig(
                adsEnabled = bool(ConfigKeys.ADS_ENABLED, d.adsEnabled),
                bannerEnabled = bool(ConfigKeys.BANNER_ENABLED, d.bannerEnabled),
                interstitialEnabled = bool(ConfigKeys.INTERSTITIAL_ENABLED, d.interstitialEnabled),
                rewardedEnabled = bool(ConfigKeys.REWARDED_ENABLED, d.rewardedEnabled),
                nativeEnabled = false,
                appOpenEnabled = false,
                blockFirstSession = true,
                minInstallDays = int(ConfigKeys.MIN_INSTALL_DAYS, d.minInstallDays, 2..30),
                minIntervalSec = int(ConfigKeys.MIN_INTERVAL_SEC, d.minIntervalSec, 300..3600),
                maxPerSession = int(ConfigKeys.MAX_PER_SESSION, d.maxPerSession, 1..2),
                maxPerDay = int(ConfigKeys.MAX_PER_DAY, d.maxPerDay, 1..5),
                rewardedDailyLimit = int(ConfigKeys.REWARDED_DAILY_LIMIT, d.rewardedDailyLimit, 0..3),
                maxContentRating = if (raw[ConfigKeys.MAX_CONTENT_RATING]?.trim() == RATING_G) RATING_G else RATING_PG,
                interstitialMinLevel = int(ConfigKeys.INTERSTITIAL_MIN_LEVEL, d.interstitialMinLevel, 10..50),
                interstitialEveryLevels = int(ConfigKeys.INTERSTITIAL_EVERY_LEVELS, d.interstitialEveryLevels, 3..10),
                freeHintsPerDay = int(
                    ConfigKeys.FREE_HINTS_PER_DAY,
                    d.freeHintsPerDay,
                    HintConfig.MIN_FREE_PER_DAY..HintConfig.MAX_FREE_PER_DAY,
                ),
                proPrompt = ProPromptConfig.from(raw),
            )
        }
    }
}

/** Where the live [AdsConfig] comes from. */
interface AdsConfigSource {
    val config: StateFlow<AdsConfig>

    /** Fetches and activates new values in the background; failures keep the current ones. */
    fun refresh()
}

/** Used when Firebase isn't configured, and in tests: the defaults, or whatever [set] was given. */
class StaticAdsConfigSource(initial: AdsConfig = AdsConfig()) : AdsConfigSource {
    private val state = MutableStateFlow(initial)
    override val config: StateFlow<AdsConfig> = state.asStateFlow()

    fun set(value: AdsConfig) {
        state.value = value
    }

    override fun refresh() = Unit
}

/** Remote Config backed source: 12 h fetch interval, defaults from `res/xml/remote_config_defaults.xml`. */
class RemoteAdsConfigSource(private val remote: FirebaseRemoteConfig) : AdsConfigSource {
    private val state = MutableStateFlow(AdsConfig())
    override val config: StateFlow<AdsConfig> = state.asStateFlow()

    init {
        remote.setConfigSettingsAsync(
            FirebaseRemoteConfigSettings.Builder().setMinimumFetchIntervalInSeconds(FETCH_INTERVAL_SEC).build(),
        )
        remote.setDefaultsAsync(R.xml.remote_config_defaults).addOnCompleteListener { publish() }
    }

    private fun publish() {
        state.value = AdsConfig.from(remote.all.mapValues { it.value.asString() })
    }

    override fun refresh() {
        remote.fetchAndActivate().addOnCompleteListener { task ->
            if (!task.isSuccessful) Log.w(TAG, "Remote Config fetch failed", task.exception)
            publish()
        }
    }

    private companion object {
        const val TAG = "RemoteAdsConfigSource"
        const val FETCH_INTERVAL_SEC = 12L * 60 * 60
    }
}

/** Remote Config when this app has a google-services.json, otherwise the defaults. */
fun createAdsConfigSource(context: Context): AdsConfigSource {
    val configured = runCatching { FirebaseApp.getApps(context).isNotEmpty() }.getOrDefault(false)
    if (!configured) return StaticAdsConfigSource()
    return runCatching { RemoteAdsConfigSource(FirebaseRemoteConfig.getInstance()) }
        .getOrElse { StaticAdsConfigSource() }
}

/** [HintConfig] backed by `dl_free_hints_per_day`. */
class RemoteHintConfig(private val source: AdsConfigSource) : HintConfig {
    override val freePerDay: Int get() = source.config.value.freeHintsPerDay
}
