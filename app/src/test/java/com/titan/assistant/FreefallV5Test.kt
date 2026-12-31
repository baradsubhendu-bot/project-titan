package com.titan.assistant

import com.titan.core.ai.SseLineBuffer
import com.titan.core.pilot.PilotCommandBridge
import com.titan.core.pilot.PilotMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FreefallV5Test {
    @Test
    fun `sse line buffer emits lines immediately and strips think blocks`() {
        val lines = mutableListOf<String>()
        val buf = SseLineBuffer { lines.add(it) }
        buf.feedDelta("<think>\ninternal reasoning\n</think>\nopen \"You")
        assertTrue(lines.isEmpty())
        buf.feedDelta("Tube\"\nscroll ")
        assertEquals(listOf("open \"YouTube\""), lines)
        buf.feedDelta("down\n")
        assertEquals(listOf("open \"YouTube\"", "scroll down"), lines)
        val full = buf.finish()
        assertEquals("open \"YouTube\"\nscroll down", full)
    }

    @Test
    fun `sse extractors parse OpenAI and Gemini chunks cleanly`() {
        val openAi = """{"choices":[{"delta":{"content":"click #3\n"}}]}"""
        assertEquals("click #3\n", SseLineBuffer.extractOpenAiDelta(openAi))
        assertEquals("", SseLineBuffer.extractOpenAiDelta("[DONE]"))

        val gemini = """{"candidates":[{"content":{"parts":[{"text":"scroll down\n"}]}}]}"""
        assertEquals("scroll down\n", SseLineBuffer.extractGeminiDelta(gemini))
    }

    @Test
    fun `command bridge dispatches mode cycling cleanly`() {
        var stopped = false
        PilotCommandBridge.listener = object : PilotCommandBridge.Listener {
            override fun onQuickVoice() = Unit
            override fun onQuickType() = Unit
            override fun onOpenApp() = Unit
            override fun onCycleMode(): PilotMode = PilotMode.GUIDE
            override fun onEmergencyStop() { stopped = true }
            override fun currentMode(): PilotMode = PilotMode.DRIVE
        }
        assertEquals(PilotMode.GUIDE, PilotCommandBridge.triggerCycleMode())
        PilotCommandBridge.triggerEmergencyStop()
        assertTrue(stopped)
        PilotCommandBridge.listener = null
    }
}
