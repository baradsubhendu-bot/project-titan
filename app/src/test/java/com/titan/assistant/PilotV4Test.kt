package com.titan.assistant

import com.titan.core.commands.InstantCommand
import com.titan.core.commands.InstantCommandParser
import com.titan.core.pilot.LocalDecider
import com.titan.core.pilot.PilotRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PilotV4Test {
    @Test
    fun `instant parser handles phone nav, dial, media query, volume step, and hinglish`() {
        assertEquals(InstantCommand.PhoneNav("scroll_down"), InstantCommandParser.parse("scroll down"))
        assertEquals(InstantCommand.PhoneNav("scroll_up"), InstantCommandParser.parse("upar scroll karo"))
        assertEquals(InstantCommand.PhoneNav("back"), InstantCommandParser.parse("go back"))
        assertEquals(InstantCommand.PhoneNav("notifications"), InstantCommandParser.parse("open notifications"))
        assertEquals(InstantCommand.DialCall("9876543210"), InstantCommandParser.parse("call 98765 43210"))
        assertEquals(InstantCommand.VolumeStep(true), InstantCommandParser.parse("louder"))
        assertEquals(InstantCommand.VolumeStep(false), InstantCommandParser.parse("awaz kam karo"))
        assertEquals(InstantCommand.PlayMediaQuery("kesariya"), InstantCommandParser.parse("play kesariya on youtube"))
        assertEquals(InstantCommand.OpenSettings("storage"), InstantCommandParser.parse("open storage settings"))
        assertNull(InstantCommandParser.parse("open YouTube and search for lofi beats"))
    }

    @Test
    fun `firstApp extracts mentioned app and ignores blocked apps`() {
        val apps = listOf("YouTube", "Calculator", "Chrome", "PhonePe")
        assertEquals("YouTube", PilotRules.firstApp("open YouTube and search lofi", apps))
        assertEquals("Calculator", PilotRules.firstApp("Calculator mein 2+2 karo", apps))
        assertNull(PilotRules.firstApp("open PhonePe and pay 500", apps))
    }

    @Test
    fun `sameControls detects identical keypad screens`() {
        assertTrue(PilotRules.sameControls(listOf("1", "2", "+"), listOf("1", "2", "+")))
        assertFalse(PilotRules.sameControls(listOf("1", "2"), listOf("1", "3")))
    }

    @Test
    fun `local decider catches natural Hindi and English phone control tasks`() {
        assertTrue(LocalDecider.looksLikePilotTask("open YouTube and search for cats"))
        assertTrue(LocalDecider.looksLikePilotTask("Calculator kholke 2+2 karo"))
        assertTrue(LocalDecider.looksLikePilotTask("scroll down"))
        assertFalse(LocalDecider.looksLikePilotTask("what is quantum computing"))
    }
}
