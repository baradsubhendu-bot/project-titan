package com.titan.assistant

import com.titan.core.pilot.DoneProofVerifier
import com.titan.core.pilot.LocalDecider
import com.titan.core.pilot.PilotMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FreefallEngineTest {
    @Test
    fun `local decider catches stop commands in English and Hinglish`() {
        assertTrue(LocalDecider.isStopCommand("stop"))
        assertTrue(LocalDecider.isStopCommand("ruko abhi"))
        assertTrue(LocalDecider.isStopCommand("band karo"))
        assertFalse(LocalDecider.isStopCommand("open calculator"))
    }

    @Test
    fun `local decider flags irreversible actions and personal data handoff`() {
        val sendRisk = LocalDecider.assessRisk("click Send", "Send")
        assertTrue(sendRisk.requiresConfirm)

        val shareRisk = LocalDecider.assessRisk("click Share", "Share my location")
        assertTrue(shareRisk.requiresConfirm)
        assertTrue(LocalDecider.isPersonalDataHandoff("share my contacts"))

        val cancelRisk = LocalDecider.assessRisk("click Cancel", "Cancel")
        assertFalse(cancelRisk.requiresConfirm)

        val scrollRisk = LocalDecider.assessRisk("scroll down", "")
        assertFalse(scrollRisk.requiresConfirm)
    }

    @Test
    fun `done proof catches unanswered questions, even toggle flips, and glued text`() {
        val q = DoneProofVerifier.verifyDone(
            goal = "What is the battery percentage?",
            summary = "",
            didSteps = listOf("click Battery -> ok"),
            screenText = "Battery 82%",
        )
        assertFalse(q.proved)

        val toggle = DoneProofVerifier.verifyDone(
            goal = "Turn on dark mode",
            summary = "Done toggling dark mode",
            didSteps = listOf("click Dark mode -> ok", "click Dark mode -> ok"),
            screenText = "Dark mode",
            toggledLabels = listOf("Dark mode", "Dark mode"),
        )
        assertFalse(toggle.proved)

        val glued = DoneProofVerifier.verifyDone(
            goal = "Set exposure to 1.0",
            summary = "Set exposure",
            didSteps = listOf("type #1 \"1.0\" -> ok"),
            screenText = "Exposure 0.01.0",
            lastTypedPairs = listOf("1.0" to "0.01.0"),
        )
        assertFalse(glued.proved)

        val ok = DoneProofVerifier.verifyDone(
            goal = "Turn on Wi-Fi",
            summary = "Wi-Fi is on",
            didSteps = listOf("click Wi-Fi -> tapped \"Wi-Fi\""),
            screenText = "#1 switch \"Wi-Fi\" (on)",
        )
        assertTrue(ok.proved)
    }

    @Test
    fun `pilot mode parses safely with dry-run default`() {
        assertEquals(PilotMode.DRIVE, PilotMode.fromStored("DRIVE"))
        assertEquals(PilotMode.GUIDE, PilotMode.fromStored("guide"))
        assertEquals(PilotMode.DRY_RUN, PilotMode.fromStored("unknown"))
    }
}
