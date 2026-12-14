package com.postpole.dartlane.ads

import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.RequestConfiguration

/**
 * The only place that creates an [AdRequest] or a [RequestConfiguration].
 *
 * Requests carry no content URL, no neighbouring URLs, no keywords, no custom targeting and no
 * extras built from app data (no level numbers, no progress). The game is rated 13+, isn't in the
 * Families programme and doesn't target children, so both child tags stay unspecified.
 */
object AdRequestFactory {
    fun build(): AdRequest = AdRequest.Builder().build()

    /** [maxRating] is `G` or anything else; anything but `G` clamps to PG. */
    fun requestConfiguration(maxRating: String): RequestConfiguration =
        RequestConfiguration.Builder()
            .setMaxAdContentRating(
                if (maxRating == AdsConfig.RATING_G) {
                    RequestConfiguration.MAX_AD_CONTENT_RATING_G
                } else {
                    RequestConfiguration.MAX_AD_CONTENT_RATING_PG
                },
            )
            .setTagForChildDirectedTreatment(RequestConfiguration.TAG_FOR_CHILD_DIRECTED_TREATMENT_UNSPECIFIED)
            .setTagForUnderAgeOfConsent(RequestConfiguration.TAG_FOR_UNDER_AGE_OF_CONSENT_UNSPECIFIED)
            .build()
}
