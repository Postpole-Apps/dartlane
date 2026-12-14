package com.postpole.dartlane.billing

/** What the player owns. Pending purchases are not owned. */
data class Entitlements(
    val ownsPro: Boolean = false,
    val ownsRemoveAds: Boolean = false,
) {
    /** Ads are never shown to an owner of either product. */
    val adsHidden: Boolean get() = ownsRemoveAds || ownsPro
    val isPro: Boolean get() = ownsPro

    /** Value of the `entitlement` user property; Pro wins. */
    val analyticsName: String
        get() = when {
            ownsPro -> "pro"
            ownsRemoveAds -> "remove_ads"
            else -> "free"
        }
}
