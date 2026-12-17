package com.example.ecodot.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WinterSnowEffectsTest {

    @Test
    fun snowflake_field_includes_rotating_crystals_and_all_depth_layers() {
        val particles = WinterSnowMath.buildSnowflakeField(count = 60)
        assertEquals(60, particles.size)
        assertTrue(particles.any { it.depthLayer == SnowDepthLayer.FAR })
        assertTrue(particles.any { it.depthLayer == SnowDepthLayer.MID })
        assertTrue(particles.any { it.depthLayer == SnowDepthLayer.NEAR })
        assertTrue(particles.any { it.isCrystal })
        assertTrue(particles.any { !it.isCrystal })

        particles.forEach { p ->
            assertTrue(p.xFrac in 0f..1f)
            assertTrue(p.yOffsetFrac in 0f..1f)
            assertTrue(p.radiusDp > 0.5f)
            assertTrue(p.fallSpeedFracPerSec > 0f)
            assertTrue(p.baseAlpha in 0.1f..0.9f)
        }
    }

    @Test
    fun snowflake_position_rotates_and_stays_inside_viewport() {
        val crystal = WinterSnowMath.buildSnowflakeField(count = 60).first { it.isCrystal }
        val width = 1080f
        val height = 2400f

        val e0 = WinterSnowMath.evaluateSnowflake(crystal, 0f, width, height, 2.75f)
        val e1 = WinterSnowMath.evaluateSnowflake(crystal, 2.5f, width, height, 2.75f)
        assertTrue(e0.xPx in 0f..width && e0.yPx in 0f..height)
        assertTrue(e1.xPx in 0f..width && e1.yPx in 0f..height)
        assertTrue(e1.rotationRad != e0.rotationRad)
        assertTrue(e0.alpha in 0f..1f)
    }

    @Test
    fun capsule_drift_profile_supports_compact_and_full_bars_with_distinct_peaks() {
        val fullBar = WinterSnowMath.computeDriftProfile(sampleCount = 40, variant = 1, compact = false)
        val navBar = WinterSnowMath.computeDriftProfile(sampleCount = 40, variant = 2, compact = false)
        val compactBar = WinterSnowMath.computeDriftProfile(sampleCount = 40, variant = 3, compact = true)

        assertEquals(40, fullBar.size)
        assertEquals(0f, fullBar.first().crestRiseDp, 0.01f)
        assertEquals(0f, fullBar.last().crestRiseDp, 0.01f)
        assertTrue(fullBar.maxOf { it.crestRiseDp } > compactBar.maxOf { it.crestRiseDp })
        assertTrue(fullBar[12].crestRiseDp != navBar[12].crestRiseDp)
    }
}
