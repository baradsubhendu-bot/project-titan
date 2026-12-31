package com.titan.assistant

import com.titan.core.commands.InstantCommand
import com.titan.core.commands.InstantCommandParser
import com.titan.core.common.Certainty
import com.titan.core.common.Origin
import com.titan.core.companion.CompanionPairingParser
import com.titan.core.common.TitanResult
import com.titan.core.memory.LearnDecision
import com.titan.core.memory.MemoryGraphRules
import com.titan.core.planner.DeterministicPlanner
import com.titan.core.planner.PlanTask
import com.titan.core.voice.VoiceOption
import com.titan.core.voice.VoiceSelector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CoreEnginesTest {
    @Test
    fun instantCommandParserHandlesEnglishAndHinglish() {
        assertEquals(InstantCommand.BatteryStatus, InstantCommandParser.parse("what's my battery?"))
        assertEquals(InstantCommand.Torch(true), InstantCommandParser.parse("turn on the flashlight"))
        assertEquals(InstantCommand.Volume(40), InstantCommandParser.parse("volume 40"))
        assertEquals(InstantCommand.OpenApp("youtube"), InstantCommandParser.parse("YouTube kholo"))
        assertEquals(InstantCommand.SetAlarm(7, 30), InstantCommandParser.parse("set alarm for 7:30 am"))
        assertEquals(InstantCommand.SetTimer(600), InstantCommandParser.parse("set timer for 10 minutes"))
    }

    @Test
    fun voiceSelectorPrefersCountryOfflineAndQuality() {
        val voices = listOf(
            VoiceOption("en-in-x-end-network", "en", "IN", 500, isNetwork = true),
            VoiceOption("en-in-x-end-local", "en", "IN", 400, isNetwork = false),
            VoiceOption("en-us-x-gbb-local", "en", "US", 500, isNetwork = false),
        )
        val picked = VoiceSelector.pickBest(voices, "en", "IN", preferMale = true)
        assertEquals("en-in-x-end-local", picked?.name)
    }

    @Test
    fun memoryRulesBlockSecretsAndPreventExternalConfirm() {
        val secret = MemoryGraphRules.evaluateLearn(null, "wifi password", "secret123", Certainty.CONFIRMED, Origin.OWNER, 100L)
        assertTrue(secret is LearnDecision.RejectSecret)

        val external = MemoryGraphRules.evaluateLearn(null, "city", "Pune", Certainty.CONFIRMED, Origin.EXTERNAL, 100L)
        assertTrue(external is LearnDecision.Save && external.effectiveCertainty == Certainty.PROPOSED)
    }

    @Test
    fun plannerRespectsDependenciesAndDetectsLateTasks() {
        val now = 1_000_000_000L
        val t1 = PlanTask("a", "Draft", 60, dueAtMs = now + 30 * 60_000L)
        val t2 = PlanTask("b", "Submit", 30, dueAtMs = now + 45 * 60_000L)
        val plan = DeterministicPlanner.makePlan(now, listOf(t1, t2), listOf("b" to "a"))
        assertEquals("a", plan.blocks.first().taskId)
        assertTrue(plan.needsToday.isNotEmpty())
    }

    @Test
    fun companionRejectsUnencryptedPublicHttp() {
        val bad = CompanionPairingParser.parseQrJson("""{"url":"http://example.com","token":"1234567890abcdef"}""")
        assertTrue(bad is TitanResult.Denied)

        val ok = CompanionPairingParser.parseQrJson("""{"url":"http://100.64.0.12:8000","token":"1234567890abcdef","name":"Home PC"}""")
        assertTrue(ok is TitanResult.Success)
    }

    @Test
    fun whenParserUnderstandsEnglishAndHinglish() {
        val now = 1_700_000_000_000L
        val rel = com.titan.core.planner.WhenParser.parse("remind me in 20 minutes to stretch", now)
        assertTrue(rel != null && rel.epochMs > now)
        val kal = com.titan.core.planner.WhenParser.parse("study math kal 5 baje", now)
        assertTrue(kal != null && kal.hasExplicitTime)
    }
}
