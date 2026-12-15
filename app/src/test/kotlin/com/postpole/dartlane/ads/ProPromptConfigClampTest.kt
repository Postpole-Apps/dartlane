package com.postpole.dartlane.ads

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration

class ProPromptConfigClampTest {
    private fun from(vararg pairs: Pair<String, String>) = ProPromptConfig.from(mapOf(*pairs))

    @Test fun defaults() {
        val c = from()
        assertTrue(c.enabled)
        assertEquals(3, c.minSession)
        assertEquals(30, c.clearsThreshold)
        assertEquals(c, AdsConfig.from(emptyMap()).proPrompt)
    }

    @Test fun threshold_isClampedTo20_80() {
        fun t(v: String) = from(ConfigKeys.AUTO_CLEARS_THRESHOLD to v).clearsThreshold
        assertEquals(20, t("19"))
        assertEquals(20, t("20"))
        assertEquals(21, t("21"))
        assertEquals(79, t("79"))
        assertEquals(80, t("80"))
        assertEquals(80, t("81"))
        assertEquals(30, t("many"))
    }

    @Test fun minSession_isClampedTo2_10_andASheetIsStillNeverBeforeSession3() {
        fun m(v: String) = from(ConfigKeys.PRO_AUTO_PROMPT_MIN_SESSION to v)
        assertEquals(2, m("1").minSession)
        assertEquals(2, m("2").minSession)
        assertEquals(10, m("10").minSession)
        assertEquals(10, m("11").minSession)
        assertEquals(3, m("1").sheetMinSession)
        assertEquals(3, m("2").sheetMinSession)
        assertEquals(7, m("7").sheetMinSession)

        // The policy applies the floor even if a config object is built by hand.
        val policy = ProPromptPolicy()
        val state = ProPromptState(pending = listOf(pendingMilestone(NOON.minus(Duration.ofHours(1)))))
        val ctx = allowingContext().copy(sessionNumber = 2)
        assertEquals(ProPromptAction.DEFER, policy.evaluate(RestPoint.CLEARED, ctx, state, m("1"), NOON).action)
        assertEquals(ProPromptAction.DEFER, policy.evaluate(RestPoint.CLEARED, ctx, state, ProPromptConfig(minSession = 0), NOON).action)
        assertEquals(ProPromptAction.SHOW, policy.evaluate(RestPoint.CLEARED, ctx.copy(sessionNumber = 3), state, m("1"), NOON).action)
        // A stricter remote value delays the sheet further.
        assertEquals(ProPromptAction.DEFER, policy.evaluate(RestPoint.CLEARED, ctx.copy(sessionNumber = 5), state, m("6"), NOON).action)
    }

    @Test fun killSwitch() {
        assertFalse(from(ConfigKeys.PRO_AUTO_PROMPT_ENABLED to "false").enabled)
        assertTrue(from(ConfigKeys.PRO_AUTO_PROMPT_ENABLED to "true").enabled)
        assertTrue(from(ConfigKeys.PRO_AUTO_PROMPT_ENABLED to "garbage").enabled)
    }
}
