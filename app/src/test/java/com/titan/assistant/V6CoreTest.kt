package com.titan.assistant

import com.titan.core.common.EndpointCodec
import com.titan.core.common.OperatingMode
import com.titan.core.vision.ScreenCaptureOptimizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class V6CoreTest {

    @Test
    fun operatingMode_autoRecommendsForHardware() {
        assertEquals(OperatingMode.LITE, OperatingMode.recommendedForDevice(totalRamMb = 2800, freeStorageMb = 2400))
        assertEquals(OperatingMode.BALANCED, OperatingMode.recommendedForDevice(totalRamMb = 4096, freeStorageMb = 12000))
        assertEquals(OperatingMode.PERFORMANCE, OperatingMode.recommendedForDevice(totalRamMb = 8192, freeStorageMb = 40000))
    }

    @Test
    fun operatingMode_dataSaverCapsDimensionQualityAndThrottle() {
        val perf = OperatingMode.PERFORMANCE
        assertEquals(640, perf.effectiveVisionDimension(dataSaver = true))
        assertEquals(55, perf.effectiveJpegQuality(dataSaver = true))
        assertEquals(2500L, perf.effectiveThrottleMs(dataSaver = true))
        assertEquals(1280, perf.effectiveVisionDimension(dataSaver = false))
    }

    @Test
    fun operatingMode_fromStoredFallsBackToBalanced() {
        assertEquals(OperatingMode.LITE, OperatingMode.fromStored("lite"))
        assertEquals(OperatingMode.BALANCED, OperatingMode.fromStored("unknown_mode"))
        assertEquals(OperatingMode.BALANCED, OperatingMode.fromStored(null))
    }

    @Test
    fun endpointCodec_encodesDecodesAndValidates() {
        assertTrue(EndpointCodec.isValidEndpoint("https://api.example.com/v1"))
        assertTrue(EndpointCodec.isValidEndpoint("http://127.0.0.1:11434/v1"))
        assertTrue(EndpointCodec.isValidEndpoint("http://100.64.1.2:8000/v1"))
        assertFalse(EndpointCodec.isValidEndpoint("http://evil.com/v1"))
        assertFalse(EndpointCodec.isValidEndpoint("ftp://127.0.0.1/v1"))

        val encoded = EndpointCodec.withEndpoint("", "ollama", "http://127.0.0.1:11434/v1/")
        val decoded = EndpointCodec.decode(encoded)
        assertEquals("http://127.0.0.1:11434/v1", decoded["ollama"])

        val removed = EndpointCodec.withEndpoint(encoded, "ollama", "")
        assertTrue(EndpointCodec.decode(removed).isEmpty())
    }

    @Test
    fun screenCaptureOptimizer_scalesDownPreservingAspectRatio() {
        val s = ScreenCaptureOptimizer.computeScaledSize(1080, 2400, 640)
        assertEquals(640, s.height)
        assertEquals(288, s.width)

        val small = ScreenCaptureOptimizer.computeScaledSize(400, 600, 896)
        assertEquals(400, small.width)
        assertEquals(600, small.height)
    }

    @Test
    fun screenCaptureOptimizer_dHashDetectsDuplicateAndDifferentFrames() {
        val flat = IntArray(72) { 100 }
        val almostFlat = IntArray(72) { idx -> if (idx == 0) 120 else 100 }
        val checkerboard = IntArray(72) { idx -> if ((idx % 2) == 0) 240 else 10 }

        val h1 = ScreenCaptureOptimizer.computeDHashFromLumaGrid(flat)
        val h2 = ScreenCaptureOptimizer.computeDHashFromLumaGrid(almostFlat)
        val h3 = ScreenCaptureOptimizer.computeDHashFromLumaGrid(checkerboard)

        assertTrue(ScreenCaptureOptimizer.isDuplicateFrame(h1, h2))
        assertFalse(ScreenCaptureOptimizer.isDuplicateFrame(h1, h3))
    }

    @Test
    fun screenCaptureOptimizer_throttlesWithinWindow() {
        assertFalse(ScreenCaptureOptimizer.shouldThrottle(0L, 1000L, 1200L))
        assertTrue(ScreenCaptureOptimizer.shouldThrottle(1000L, 1800L, 1200L))
        assertFalse(ScreenCaptureOptimizer.shouldThrottle(1000L, 2500L, 1200L))
    }
}
