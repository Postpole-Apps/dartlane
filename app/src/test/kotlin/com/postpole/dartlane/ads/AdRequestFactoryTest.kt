package com.postpole.dartlane.ads

import com.google.android.gms.ads.AdRequest
import com.google.android.gms.ads.RequestConfiguration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File

@RunWith(RobolectricTestRunner::class)
class AdRequestFactoryTest {
    private fun assertPlain(request: AdRequest) {
        assertNull("content URL", request.contentUrl)
        assertTrue("neighbouring URLs", request.neighboringContentUrls.isEmpty())
        assertTrue("keywords", request.keywords.isEmpty())
        assertTrue("custom targeting", request.customTargeting.isEmpty)
    }

    // build() takes no consent or app input at all, so the request is the same plain one in every
    // consent state (and consent itself is handled by the UMP SDK, not by request extras).
    @Test fun request_hasNoUrlsKeywordsTargetingOrExtras_inEveryConsentState() {
        val parameters = AdRequestFactory::class.java.declaredMethods.filter { it.name == "build" }
        assertTrue(parameters.all { it.parameterCount == 0 })
        for (status in ConsentStatus.entries) {
            assertPlain(AdRequestFactory.build())
        }
    }

    @Test fun contentRating_isPgByDefault_andGOnlyOnRequest() {
        assertEquals(RequestConfiguration.MAX_AD_CONTENT_RATING_PG, AdRequestFactory.requestConfiguration("PG").maxAdContentRating)
        assertEquals(RequestConfiguration.MAX_AD_CONTENT_RATING_G, AdRequestFactory.requestConfiguration("G").maxAdContentRating)
        for (other in listOf("MA", "T", "", "pg", "X")) {
            assertEquals(
                other,
                RequestConfiguration.MAX_AD_CONTENT_RATING_PG,
                AdRequestFactory.requestConfiguration(other).maxAdContentRating,
            )
        }
    }

    @Test fun childAndUnderAgeTags_areUnspecified() {
        val c = AdRequestFactory.requestConfiguration("PG")
        assertEquals(RequestConfiguration.TAG_FOR_CHILD_DIRECTED_TREATMENT_UNSPECIFIED, c.tagForChildDirectedTreatment)
        assertEquals(RequestConfiguration.TAG_FOR_UNDER_AGE_OF_CONSENT_UNSPECIFIED, c.tagForUnderAgeOfConsent)
    }

    // Acceptance: the SDK is only touched from ads/, and only the factory builds requests.
    @Test fun sdkAndRequestBuilder_stayInsideTheAdsPackage() {
        val root = File("src/main/kotlin")
        val files = root.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
        assertTrue(files.isNotEmpty())
        val sdkImport = "com.google.android.gms." + "ads"
        val builder = "AdRequest" + ".Builder("
        for (f in files) {
            val text = f.readText()
            val inAds = f.invariantSeparatorsPath.contains("/ads/")
            if (!inAds) assertTrue("${f.path} imports the ads SDK", !text.contains(sdkImport))
            if (f.name != "AdRequestFactory.kt") assertTrue("${f.path} builds an AdRequest", !text.contains(builder))
        }
    }
}
