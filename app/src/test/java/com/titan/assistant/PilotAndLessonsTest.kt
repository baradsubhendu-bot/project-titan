package com.titan.assistant

import com.titan.core.pilot.LessonsMatcher
import com.titan.core.pilot.PilotRules
import com.titan.core.pilot.ScreenSpot
import com.titan.core.pilot.TaughtAct
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PilotAndLessonsTest {
    @Test
    fun blocksFinancialAndPasswordApps() {
        assertTrue(PilotRules.isBlockedApp("com.phonepe.app"))
        assertTrue(PilotRules.isBlockedApp("com.bitwarden.mobile"))
        assertFalse(PilotRules.isBlockedApp("com.google.android.calculator"))
    }

    @Test
    fun detectsRiskyControlsAndRefusesAmbiguity() {
        assertTrue(PilotRules.isRiskyControl("Send message"))
        assertTrue(PilotRules.isRiskyControl("", "com.app:id/delete_button"))
        assertFalse(PilotRules.isRiskyControl("Like Asha's post"))

        val (idx, msg) = PilotRules.pickControlIndex(listOf("OK", "OK"), null, "OK")
        assertNull(idx)
        assertTrue(msg.contains("Ambiguous"))
    }

    @Test
    fun unprovedResultIsCaught() {
        assertEquals("9", PilotRules.isResultUnproved("5 + 4 = 9", "#1 button \"9\"\n#2 text \"55\""))
        assertNull(PilotRules.isResultUnproved("5 + 4 = 9", "#1 text \"9\""))
    }

    @Test
    fun lessonsMatcherHandlesCountersAndBlocksSecrets() {
        val act = TaughtAct("click", "com.chat", "Chats, 3 unread", "com.chat:id/tab_chats")
        val spots = listOf(ScreenSpot("com.chat", "Chats, 7 unread", "com.chat:id/tab_chats", false))
        val (matchIdx, err) = LessonsMatcher.findMatch(spots, act)
        assertEquals(0, matchIdx)
        assertEquals("", err)

        val steps = mutableListOf<TaughtAct>()
        assertFalse(LessonsMatcher.recordStep(steps, TaughtAct("type", "com.app", "OTP", "otp_box", "123456")))
        assertNotNull(steps)
        assertTrue(steps.isEmpty())
    }
}
