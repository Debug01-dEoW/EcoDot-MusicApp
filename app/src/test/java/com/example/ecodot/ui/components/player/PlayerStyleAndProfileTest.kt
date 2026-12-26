package com.example.ecodot.ui.components.player

import androidx.compose.ui.graphics.Color
import com.example.ecodot.data.local.prefs.AudioQuality
import com.example.ecodot.util.AvatarCropMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerStyleAndProfileTest {

    @Test
    fun `smoothstep clamps inputs and follows cubic easing`() {
        assertEquals(0f, PlayerStyleMath.smoothstep(-0.5f), 0.0001f)
        assertEquals(0f, PlayerStyleMath.smoothstep(0f), 0.0001f)
        assertEquals(0.5f, PlayerStyleMath.smoothstep(0.5f), 0.0001f)
        assertEquals(1f, PlayerStyleMath.smoothstep(1f), 0.0001f)
        assertEquals(1f, PlayerStyleMath.smoothstep(2.0f), 0.0001f)
    }

    @Test
    fun `computeResponsiveVideoFrame preserves landscape 16-9 proportions above controls`() {
        val bounds = PlayerStyleMath.computeResponsiveVideoFrame(
            maxWidthDp = 400f,
            maxHeightDp = 500f,
            topChromeDp = 64f,
            bottomGapDp = 12f,
            aspectRatio = 16f / 9f
        )
        assertFalse(bounds.isPortrait)
        assertEquals(400f, bounds.widthDp, 0.5f)
        assertEquals(225f, bounds.heightDp, 0.5f)
        assertTrue(bounds.topDp >= 64f)
    }

    @Test
    fun `computeResponsiveVideoFrame fits tall 9-16 video within height budget`() {
        val bounds = PlayerStyleMath.computeResponsiveVideoFrame(
            maxWidthDp = 400f,
            maxHeightDp = 420f,
            topChromeDp = 60f,
            bottomGapDp = 12f,
            aspectRatio = 9f / 16f
        )
        assertTrue(bounds.isPortrait)
        // Available height = 420 - 60 - 12 = 348
        assertEquals(348f, bounds.heightDp, 0.5f)
        assertEquals(348f * (9f / 16f), bounds.widthDp, 0.5f)
        assertTrue(bounds.topDp >= 60f)
    }

    @Test
    fun `removed legacy styles fall back cleanly to material cube default`() {
        val styleNames = com.example.ecodot.data.local.prefs.PlayerStyle.entries.map { it.name }
        assertEquals(listOf("MATERIAL_CUBE", "APPLE_MUSIC"), styleNames)
        assertFalse("VINYL" in styleNames)
        assertFalse("ECODOT" in styleNames)
        assertFalse("SPOTIFY" in styleNames)
        assertEquals(
            com.example.ecodot.data.local.prefs.PlayerStyle.MATERIAL_CUBE,
            com.example.ecodot.data.local.prefs.PlayerStyle.fromPrefName("VINYL")
        )
        assertEquals(
            com.example.ecodot.data.local.prefs.PlayerStyle.MATERIAL_CUBE,
            com.example.ecodot.data.local.prefs.PlayerStyle.fromPrefName("ECODOT")
        )
        assertEquals(
            com.example.ecodot.data.local.prefs.PlayerStyle.MATERIAL_CUBE,
            com.example.ecodot.data.local.prefs.PlayerStyle.fromPrefName("SPOTIFY")
        )
        assertEquals(
            com.example.ecodot.data.local.prefs.PlayerStyle.APPLE_MUSIC,
            com.example.ecodot.data.local.prefs.PlayerStyle.fromPrefName("APPLE_MUSIC")
        )
        assertEquals(
            com.example.ecodot.data.local.prefs.PlayerStyle.MATERIAL_CUBE,
            com.example.ecodot.data.local.prefs.PlayerStyle.fromPrefName(null)
        )
    }

    @Test
    fun `formatAudioStreamBadge formats AAC, Opus, and downloaded prefixes accurately`() {
        val aac = PlayerStyleMath.formatAudioStreamBadge(
            bitrateBps = 256_000,
            sampleRateHz = 48_000,
            mimeType = "audio/mp4a-latm",
            codecs = "mp4a.40.2",
            fallbackQuality = AudioQuality.HIGH
        )
        assertEquals("256 kbps AAC · 48 kHz", aac)

        val opusOffline = PlayerStyleMath.formatAudioStreamBadge(
            bitrateBps = 160_000,
            sampleRateHz = 44_100,
            mimeType = "audio/opus",
            codecs = "opus",
            fallbackQuality = AudioQuality.HIGH,
            isLocalOrDownloaded = true
        )
        assertEquals("Downloaded · 160 kbps Opus · 44.1 kHz", opusOffline)

        val fallbackOnly = PlayerStyleMath.formatAudioStreamBadge(
            bitrateBps = 0,
            sampleRateHz = 0,
            mimeType = null,
            codecs = null,
            fallbackQuality = AudioQuality.HIGH_AAC
        )
        assertEquals("256 kbps AAC", fallbackOnly)

        val opusFallback = PlayerStyleMath.formatAudioStreamBadge(
            bitrateBps = 0,
            sampleRateHz = 0,
            mimeType = null,
            codecs = null,
            fallbackQuality = AudioQuality.HIGH
        )
        assertEquals("256 kbps Opus", opusFallback)
    }

    @Test
    fun `formatRealTimeAudioDetail formats real kbps and khz cleanly`() {
        assertEquals("140 kbps · 48 kHz", PlayerStyleMath.formatRealTimeAudioDetail(140_000, 48_000))
        assertEquals("129 kbps · 44.1 kHz", PlayerStyleMath.formatRealTimeAudioDetail(129_000, 44_100))
        assertEquals("48 kHz", PlayerStyleMath.formatRealTimeAudioDetail(0, 48_000))
        assertEquals(null, PlayerStyleMath.formatRealTimeAudioDetail(0, 0))
    }

    @Test
    fun `formatListeningTime handles zero, minutes, hours and 100plus hours`() {
        assertEquals("0m", PlayerStyleMath.formatListeningTime(-5))
        assertEquals("42m", PlayerStyleMath.formatListeningTime(42))
        assertEquals("2h 15m", PlayerStyleMath.formatListeningTime(135))
        assertEquals("105h", PlayerStyleMath.formatListeningTime(105 * 60 + 20))
    }

    @Test
    fun `parseFavoriteGenres trims whitespace and removes case-insensitive duplicates`() {
        val parsed = PlayerStyleMath.parseFavoriteGenres(" Lo-Fi , pop, Pop , Indie Rock ,, ambient ")
        assertEquals(listOf("Lo-Fi", "pop", "Indie Rock", "ambient"), parsed)
    }

    @Test
    fun `buildSmoothedMeshPixels produces smooth gradient across output dimensions`() {
        val srcWidth = 12
        val srcHeight = 12
        val src = IntArray(srcWidth * srcHeight) { idx ->
            if (idx < (srcWidth * srcHeight) / 2) 0xFFFF2244.toInt() else 0xFF2244FF.toInt()
        }
        val out = PlayerStyleMath.buildSmoothedMeshPixels(src, srcWidth, srcHeight, gridSize = 6, outSize = 32)
        assertEquals(32 * 32, out.size)
        // Top and bottom rows should differ distinctly from source red vs blue split
        assertTrue(out.first() != out.last())
    }

    @Test
    fun `appleMusicGradientColorAt darkens progressively from top to bottom`() {
        val seed = Color(0.8f, 0.4f, 0.3f)
        val top = PlayerStyleMath.appleMusicGradientColorAt(seed, 0f)
        val mid = PlayerStyleMath.appleMusicGradientColorAt(seed, 0.48f)
        val bottom = PlayerStyleMath.appleMusicGradientColorAt(seed, 1f)

        assertTrue(top.red > mid.red)
        assertTrue(mid.red > bottom.red)
    }

    @Test
    fun `avatar crop math maps zoom and pan accurately within image bounds`() {
        // Square 1000x1000 source at 1x zoom centered -> full 1000x1000 crop
        val full = AvatarCropMath.computeSourceCropRect(
            sourceWidth = 1000,
            sourceHeight = 1000,
            containerWidth = 1000f,
            containerHeight = 1000f,
            zoom = 1f,
            offsetX = 0f,
            offsetY = 0f
        )
        assertEquals(0f, full.left, 0.5f)
        assertEquals(0f, full.top, 0.5f)
        assertEquals(1000f, full.size, 0.5f)

        // 2x zoom centered on 1000x1000 -> center 500x500 crop
        val zoomed = AvatarCropMath.computeSourceCropRect(
            sourceWidth = 1000,
            sourceHeight = 1000,
            containerWidth = 1000f,
            containerHeight = 1000f,
            zoom = 2f,
            offsetX = 0f,
            offsetY = 0f
        )
        assertEquals(250f, zoomed.left, 0.5f)
        assertEquals(250f, zoomed.top, 0.5f)
        assertEquals(500f, zoomed.size, 0.5f)

        // Landscape 2000x1000 panned hard right -> clamped strictly to left edge (x = 0)
        val clampedRightDrag = AvatarCropMath.computeSourceCropRect(
            sourceWidth = 2000,
            sourceHeight = 1000,
            containerWidth = 1000f,
            containerHeight = 1000f,
            zoom = 1f,
            offsetX = 10_000f,
            offsetY = 0f
        )
        assertEquals(0f, clampedRightDrag.left, 0.5f)
        assertEquals(1000f, clampedRightDrag.size, 0.5f)

        // Landscape 2000x1000 panned hard left -> clamped strictly to right edge (x = 1000)
        val clampedLeftDrag = AvatarCropMath.computeSourceCropRect(
            sourceWidth = 2000,
            sourceHeight = 1000,
            containerWidth = 1000f,
            containerHeight = 1000f,
            zoom = 1f,
            offsetX = -10_000f,
            offsetY = 0f
        )
        assertEquals(1000f, clampedLeftDrag.left, 0.5f)
        assertEquals(1000f, clampedLeftDrag.size, 0.5f)
    }

    @Test
    fun `precision swipe down math classifies taps, horizontal, diagonal, upward and vertical drags`() {
        val slop = 24f

        // Small jitter below activation slop -> UNDECIDED (taps & holds untouched)
        assertEquals(
            SwipeDownLockDecision.UNDECIDED,
            PrecisionSwipeDownMath.classifyDragLock(totalDx = 8f, totalDy = 18f, touchSlopPx = slop, isTopHandleZone = false)
        )
        // Upward drag -> immediately REJECT
        assertEquals(
            SwipeDownLockDecision.REJECT,
            PrecisionSwipeDownMath.classifyDragLock(totalDx = 2f, totalDy = -40f, touchSlopPx = slop, isTopHandleZone = false)
        )
        assertEquals(
            SwipeDownLockDecision.REJECT,
            PrecisionSwipeDownMath.classifyDragLock(totalDx = 0f, totalDy = -25f, touchSlopPx = slop, isTopHandleZone = true)
        )
        // Horizontal artwork pager swipe -> REJECT
        assertEquals(
            SwipeDownLockDecision.REJECT,
            PrecisionSwipeDownMath.classifyDragLock(totalDx = 60f, totalDy = 15f, touchSlopPx = slop, isTopHandleZone = false)
        )
        // Diagonal 45-degree slip -> REJECT on both body and handle
        assertEquals(
            SwipeDownLockDecision.REJECT,
            PrecisionSwipeDownMath.classifyDragLock(totalDx = 45f, totalDy = 45f, touchSlopPx = slop, isTopHandleZone = false)
        )
        assertEquals(
            SwipeDownLockDecision.REJECT,
            PrecisionSwipeDownMath.classifyDragLock(totalDx = 45f, totalDy = 45f, touchSlopPx = slop, isTopHandleZone = true)
        )
        // Mildly slanted drag (ratio 1.5x): rejected on body (needs 1.85x), allowed on top grabber (needs 1.35x)
        assertEquals(
            SwipeDownLockDecision.REJECT,
            PrecisionSwipeDownMath.classifyDragLock(totalDx = 25f, totalDy = 38f, touchSlopPx = slop, isTopHandleZone = false)
        )
        assertEquals(
            SwipeDownLockDecision.LOCK_DISMISS,
            PrecisionSwipeDownMath.classifyDragLock(totalDx = 25f, totalDy = 38f, touchSlopPx = slop, isTopHandleZone = true)
        )
        // Deliberate straight-down pull -> LOCK_DISMISS on both body and top handle
        assertEquals(
            SwipeDownLockDecision.LOCK_DISMISS,
            PrecisionSwipeDownMath.classifyDragLock(totalDx = 8f, totalDy = 48f, touchSlopPx = slop, isTopHandleZone = false)
        )
        assertEquals(
            SwipeDownLockDecision.LOCK_DISMISS,
            PrecisionSwipeDownMath.classifyDragLock(totalDx = 4f, totalDy = 24f, touchSlopPx = slop, isTopHandleZone = true)
        )
    }

    @Test
    fun `precision swipe down release rules scale by density and reject upward flicks`() {
        val density = 3f
        val screenHeight = 2400f // 18% = 432px (144dp)

        // Small accidental wobble -> never dismiss
        assertFalse(PrecisionSwipeDownMath.shouldDismissOnRelease(90f, 400f, screenHeight, density))
        // Fast downward flick with almost zero travel -> never dismiss
        assertFalse(PrecisionSwipeDownMath.shouldDismissOnRelease(60f, 4500f, screenHeight, density))
        // Deliberate downward distance (>= 18% height) -> dismiss
        assertTrue(PrecisionSwipeDownMath.shouldDismissOnRelease(440f, 0f, screenHeight, density))
        // Pulled far down but flicked upward to cancel -> keep open
        assertFalse(PrecisionSwipeDownMath.shouldDismissOnRelease(500f, -1200f, screenHeight, density))
        // Decisive downward fling after >= 48dp (144px) -> dismiss
        assertTrue(PrecisionSwipeDownMath.shouldDismissOnRelease(180f, 3400f, screenHeight, density))
        // Pull resistance always dampens positive pull and smoothly returns toward zero
        val pulled = PrecisionSwipeDownMath.applyPullResistance(currentOffsetPx = 0f, deltaY = 100f, containerHeightPx = screenHeight)
        assertTrue(pulled in 45f..95f)
        val clampedZero = PrecisionSwipeDownMath.applyPullResistance(currentOffsetPx = 20f, deltaY = -100f, containerHeightPx = screenHeight)
        assertEquals(0f, clampedZero, 0.01f)
    }

    @Test
    fun `material cube scallop geometry and player style enum round-trip accurately`() {
        assertEquals(
            com.example.ecodot.data.local.prefs.PlayerStyle.MATERIAL_CUBE,
            com.example.ecodot.data.local.prefs.PlayerStyle.fromPrefName("MATERIAL_CUBE")
        )
        // 8 peaks occur evenly at every 1/8th turn starting at 12 o'clock (0f)
        val peakR = MaterialCubeMath.scallopRadiusAt(100f, 0f)
        val quarterPeakR = MaterialCubeMath.scallopRadiusAt(100f, 0.25f)
        val valleyR = MaterialCubeMath.scallopRadiusAt(100f, 1f / 16f)
        assertEquals(106.4f, peakR, 0.05f)
        assertEquals(peakR, quarterPeakR, 0.05f)
        assertEquals(93.6f, valleyR, 0.05f)

        // Clockwise angle mapping: 12->0, 3->0.25, 6->0.5, 9->0.75
        assertEquals(0f, MaterialCubeMath.touchOffsetToProgress01(0f, -100f), 0.005f)
        assertEquals(0.25f, MaterialCubeMath.touchOffsetToProgress01(100f, 0f), 0.005f)
        assertEquals(0.50f, MaterialCubeMath.touchOffsetToProgress01(0f, 100f), 0.005f)
        assertEquals(0.75f, MaterialCubeMath.touchOffsetToProgress01(-100f, 0f), 0.005f)

        // Ring hit-test accepts points on scalloped track and rejects artwork center
        assertTrue(MaterialCubeMath.isTouchOnScallopRing(0f, -106.4f, 100f, hitSlopPx = 20f))
        assertFalse(MaterialCubeMath.isTouchOnScallopRing(0f, 0f, 100f, hitSlopPx = 20f))

        // Morphing Material 3 shapes smoothly wrap over EXPRESSIVE_SHAPES.size
        val phase0Top = MaterialCubeMath.expressiveRadiusAt(100f, 0f, morphPhase = 0f)
        val phaseWrapTop = MaterialCubeMath.expressiveRadiusAt(100f, 0f, morphPhase = MaterialCubeMath.EXPRESSIVE_SHAPES.size.toFloat())
        val phase1Top = MaterialCubeMath.expressiveRadiusAt(100f, 0f, morphPhase = 1f)
        assertEquals(phase0Top, phaseWrapTop, 0.01f)
        assertTrue("4-corner clover amplitude exceeds 8-lobe cookie amplitude", phase1Top > phase0Top)
    }
}
