package com.postpole.dartlane

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import java.io.File

class AppConfigTest {
    private val xml = File("src/main/res/values/app_config.xml").readText()

    private fun value(name: String) =
        Regex("<string\\s+name=\"$name\"[^>]*>(.*?)</string>").find(xml)!!.groupValues[1]

    @Test fun privacyPolicyUrl_isThePublishedDartlanePage() {
        assertEquals("https://pocket-ledger-postpole.web.app/dartlane/privacy", value("privacy_policy_url"))
    }

    @Test fun supportEmail_isTheRealAddress() {
        assertEquals("admin@postpole.com", value("support_email"))
    }

    @Test fun noPlaceholdersLeft() {
        assertFalse(xml.contains("example.com"))
    }
}
