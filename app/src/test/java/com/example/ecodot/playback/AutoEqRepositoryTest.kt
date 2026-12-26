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
            - [Moondrop Chu II](./crinacle/711%20in-ear/Moondrop%20Chu%20II) by crinacle on 711
            - [Apple AirPods Pro 2](./oratory1990/in-ear/Apple%20AirPods%20Pro%202) by oratory1990
            - [Samsung Galaxy Buds2 Pro](./crinacle/711%20in-ear/Samsung%20Galaxy%20Buds2%20Pro) by crinacle on 711
        """.trimIndent()

        val parsed = AutoEqRepository.parseIndexMarkdown(sampleIndex)
        assertEquals(4, parsed.size)
        assertEquals(AutoEqCategory.OVER_EAR, parsed[0].category)
        assertEquals("oratory1990", parsed[0].source)
        assertEquals(AutoEqCategory.IN_EAR, parsed[1].category)
        assertEquals("crinacle on 711", parsed[1].source)
        assertEquals(AutoEqCategory.TWS, parsed[2].category)
        assertEquals(AutoEqCategory.TWS, parsed[3].category)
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
