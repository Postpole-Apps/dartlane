package com.postpole.dartlane.analytics

/** Event and parameter names. Values mirror Firebase's standard names where one exists. */
object AnalyticsEvents {
    const val APP_OPEN = "app_open"
    const val FIRST_LAUNCH = "first_launch"
    const val SCREEN_VIEW = "screen_view"
    const val PRO_SCREEN_VIEW = "pro_screen_view"
    const val PURCHASE_STARTED = "purchase_started"
    const val PURCHASE = "purchase"
    const val PURCHASE_RESTORED = "purchase_restored"
    const val LEVEL_SELECTED = "level_selected"
    const val BACKUP_EXPORTED = "backup_exported"
    const val BACKUP_IMPORTED = "backup_imported"
    const val LEVEL_START = "level_start"
    const val LEVEL_COMPLETE = "level_complete"
    const val LEVEL_RESTART = "level_restart"
    const val HINT_USED = "hint_used"
    const val HINTS_OUT = "hints_out"
    const val REMOVE_ADS_VIEW = "remove_ads_view"
    const val ADS_CONSENT_RESULT = "ads_consent_result"
    const val PRO_PROMPT_SHOWN = "pro_prompt_shown"
    const val PRO_PROMPT_DISMISSED = "pro_prompt_dismissed"
    const val PRO_PROMPT_CTA_TAP = "pro_prompt_cta_tap"
}

object AnalyticsUserProperties {
    /** `free`, `remove_ads` or `pro`; pro wins. */
    const val ENTITLEMENT = "entitlement"
}

object AnalyticsParams {
    const val SCREEN_NAME = "screen_name"
    const val VALUE = "value"
    const val CURRENCY = "currency"
    const val ITEM_ID = "item_id"
    const val ITEM_COUNT = "item_count"
    const val FORMAT = "format"
    const val LEVEL_BAND = "level_band"
    const val RESUMED = "resumed"
    const val CLEAN = "clean"
    const val REPLAY = "replay"
    const val SOURCE = "source"
    const val SOURCE_FREE = "free"
    const val SOURCE_INTRO = "intro"
    const val SOURCE_REWARDED = "rewarded"
    /** Where the Pro screen was opened from: `settings`, `theme_locked`, `expert_locked` (an enum, never free text). */
    const val TRIGGER = "trigger"
    /** Automatic Pro prompt surface: `sheet` or `card`. */
    const val SURFACE = "surface"
    /** How an automatic Pro prompt was closed: `close`, `not_now` or `swipe`. */
    const val METHOD = "method"
    /** Logged as `expert` for Expert-track levels only. */
    const val TRACK = "track"
    const val PRODUCT = "product"
    const val PRODUCT_PRO = "pro"
    const val PRODUCT_REMOVE_ADS = "remove_ads"
    const val STATUS = "status"
    const val YES = "yes"
    const val NO = "no"
}

/**
 * App-facing analytics + crash reporting seam. Backed by Firebase when the app has a
 * google-services.json, otherwise [NoOpAnalytics]. Never put personal data in params.
 */
interface Analytics {
    /** Values may be String, Long, Int, Double or Boolean. */
    fun logEvent(name: String, params: Map<String, Any> = emptyMap())

    fun setUserProperty(name: String, value: String?)

    fun logScreenView(screenName: String)

    /** Records a handled exception (Crashlytics non-fatal). */
    fun recordNonFatal(throwable: Throwable)
}

/** Used when Firebase isn't configured: every call is safe and does nothing. */
object NoOpAnalytics : Analytics {
    override fun logEvent(name: String, params: Map<String, Any>) = Unit
    override fun setUserProperty(name: String, value: String?) = Unit
    override fun logScreenView(screenName: String) = Unit
    override fun recordNonFatal(throwable: Throwable) = Unit
}
