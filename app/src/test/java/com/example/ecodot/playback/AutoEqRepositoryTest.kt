package com.example.ecodot.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoEqRepositoryTest {

    @Test
    fun parseIndexMarkdown_extractsHeadphonesIemsAndTwsCategories() {
        val sampleIndex = """
            # Index
            - [Sennheiser HD 650](./oratory1990/over-ear/Sennheiser%20HD%20650) by oratory1990
            - [Moondrop Chu](./crinacle/711%20in-ear/Moondrop%20Chu) by crinacle on 711
            - [Apple Airpods Pro 2](./HypetheSonics/GRAS%20RA0045%20in-ear/Apple%20Airpods%20Pro%202) by HypetheSonics on GRAS RA0045
            - [Samsung Galaxy Buds2 Pro](./crinacle/711%20in-ear/Samsung%20Galaxy%20Buds2%20Pro) by crinacle on 711
            - [1MORE Aero (ANC Off)](./HypetheSonics/GRAS%20RA0045%20in-ear/1MORE%20Aero%20(ANC%20Off)) by HypetheSonics on GRAS RA0045
            - [64 Audio A12t (m15 Apex module)](./oratory1990/in-ear/64%20Audio%20A12t%20(m15%20Apex%20module)) by oratory1990
        """.trimIndent()

        val parsed = AutoEqRepository.parseIndexMarkdown(sampleIndex)
        assertEquals(6, parsed.size)
        assertEquals(AutoEqCategory.OVER_EAR, parsed[0].category)
        assertEquals("oratory1990", parsed[0].source)
        assertEquals(AutoEqCategory.IN_EAR, parsed[1].category)
        assertEquals("crinacle on 711", parsed[1].source)
        assertEquals(AutoEqCategory.TWS, parsed[2].category)
        assertEquals(AutoEqCategory.TWS, parsed[3].category)
        assertEquals("1MORE Aero (ANC Off)", parsed[4].name)
        assertEquals("HypetheSonics/GRAS%20RA0045%20in-ear/1MORE%20Aero%20(ANC%20Off)", parsed[4].relativePath)
        assertEquals("64 Audio A12t (m15 Apex module)", parsed[5].name)
        assertEquals(AutoEqCategory.IN_EAR, parsed[5].category)
        assertTrue(AutoEqRepository.matchesSearch(parsed[5], "a12t m15"))
        assertTrue(AutoEqRepository.matchesSearch(parsed[0], "hd650"))
    }

    @Test
    fun parseGraphicEq_samplesTenOctaveBandsAndSetsSafePreamp() {
        val sample = "GraphicEQ: 20 -0.5; 31 4.2; 63 3.0; 125 1.0; 250 -1.5; 500 0.0; 1000 0.5; 2000 1.2; 4000 2.0; 8000 -2.5; 16000 0.4"
        val curve = AutoEqRepository.parseGraphicEq(sample, "Test IEM", "crinacle")
        assertNotNull(curve)
        assertEquals(10, curve!!.bandsMb.size)
        assertEquals(420, curve.bandsMb[0])
        assertEquals(-150, curve.bandsMb[3])
        assertEquals(-4.2f, curve.preampDb, 0.05f)
    }

    @Test
    fun parseFixedBandEq_parsesRealHd650AutoEqFile() {
        val sampleEq = """
            Preamp: -7.4 dB
            Filter 1: ON PK Fc 31 Hz Gain 7.0 dB Q 1.41
            Filter 2: ON PK Fc 62 Hz Gain 2.6 dB Q 1.41
            Filter 3: ON PK Fc 125 Hz Gain -1.2 dB Q 1.41
            Filter 4: ON PK Fc 250 Hz Gain -2.2 dB Q 1.41
            Filter 5: ON PK Fc 500 Hz Gain 0.5 dB Q 1.41
            Filter 6: ON PK Fc 1000 Hz Gain -1.0 dB Q 1.41
            Filter 7: ON PK Fc 2000 Hz Gain 0.7 dB Q 1.41
            Filter 8: ON PK Fc 4000 Hz Gain -1.2 dB Q 1.41
            Filter 9: ON PK Fc 8000 Hz Gain 5.1 dB Q 1.41
            Filter 10: ON PK Fc 16000 Hz Gain -3.6 dB Q 1.41
        """.trimIndent()

        val curve = AutoEqRepository.parseFixedBandEq(sampleEq, "Sennheiser HD 650", "oratory1990")
        assertNotNull(curve)
        assertEquals(-7.4f, curve!!.preampDb, 0.01f)
        assertEquals(10, curve.bandsMb.size)
        assertEquals(700, curve.bandsMb[0])
        assertEquals(260, curve.bandsMb[1])
        assertEquals(-120, curve.bandsMb[2])
        assertEquals(510, curve.bandsMb[8])
        assertEquals(-360, curve.bandsMb[9])
        assertTrue(curve.bandQs.all { it == 1.41 })
    }
}
