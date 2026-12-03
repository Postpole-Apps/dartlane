package com.postpole.dartlane

import org.junit.Assert.assertEquals
import org.junit.Test

class AppIdTest {
    @Test fun applicationId() {
        assertEquals("com.postpole.dartlane", BuildConfig.APPLICATION_ID)
    }
}
