package com.titan.assistant

import com.titan.core.common.Origin
import com.titan.core.security.ActionRequest
import com.titan.core.security.GuardEngine
import com.titan.core.security.GuardVerdict
import com.titan.core.security.PrivacyRedactor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TitanGuardTest {
    @Test
    fun externalContentCannotExecuteSideEffects() {
        val guard = GuardEngine()
        val decision = guard.evaluate(
            ActionRequest("app.open", "Calculator", Origin.EXTERNAL, "Open Calculator"),
        )
        assertEquals(GuardVerdict.DENY, decision.verdict)
    }

    @Test
    fun boundApprovalIsSingleUseAndExact() {
        val guard = GuardEngine()
        val req = ActionRequest("pilot.tap", "btn=Send", Origin.MODEL, "Tap Send")
        val ask = guard.evaluate(req)
        assertEquals(GuardVerdict.ASK, ask.verdict)
        val id = ask.approvalId!!
        guard.decideApproval(id, approve = true, by = Origin.OWNER)

        // Wrong args must fail
        val wrong = guard.evaluate(req.copy(canonicalArgs = "btn=Delete"), approvalId = id)
        assertEquals(GuardVerdict.DENY, wrong.verdict)

        // Exact args pass once
        val ok = guard.evaluate(req, approvalId = id)
        assertEquals(GuardVerdict.ALLOW, ok.verdict)

        // Replay fails
        val replay = guard.evaluate(req, approvalId = id)
        assertEquals(GuardVerdict.DENY, replay.verdict)
    }

    @Test
    fun emergencyStopBlocksNonLevel1AndMaintainsIntactChain() {
        val guard = GuardEngine()
        guard.emergencyStop("test")
        assertTrue(guard.emergencyStopped)
        val denied = guard.evaluate(ActionRequest("pilot.tap", "ok", Origin.OWNER, "Tap OK"))
        assertEquals(GuardVerdict.DENY, denied.verdict)
        assertFalse(guard.resume(Origin.MODEL))
        assertTrue(guard.resume(Origin.OWNER))
        assertNull(guard.verifyChain())
    }

    @Test
    fun redactorHidesCardsOtpsAndApiKeys() {
        val out = PrivacyRedactor.redact("Card 4111 2222 3333 4444 OTP code 123456 key sk-1234567890abcdefghij")
        assertFalse(out.contains("4111"))
        assertFalse(out.contains("123456"))
        assertFalse(out.contains("sk-123456"))
    }
}
