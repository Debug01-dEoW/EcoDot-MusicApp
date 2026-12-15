package com.example.ecodot.util

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SupportUpiConfigTest {

    @Test
    fun configured_famPay_upi_id_and_four_exact_tip_tiers_present() {
        assertEquals("8799114016@fam", SupportUpiConfig.UPI_ID)
        assertEquals(4, SupportUpiConfig.tipTiers.size)

        val expected = listOf(
            "Buy me Chai" to 13,
            "Buy me Coffee" to 29,
            "Buy me Latte" to 49,
            "Buy me Lunch" to 99
        )
        assertEquals(expected, SupportUpiConfig.tipTiers.map { it.title to it.amountInr })
    }

    @Test
    fun upi_uri_contains_payee_currency_and_exact_tier_amount() {
        SupportUpiConfig.tipTiers.forEach { tier ->
            val uri = SupportUpiConfig.buildUpiPaymentUri(tier)
            assertTrue(uri.startsWith("upi://pay?"))
            assertTrue(uri.contains("pa=8799114016@fam"))
            assertTrue(uri.contains("am=${tier.amountInr}"))
            assertTrue(uri.contains("cu=INR"))
            assertTrue(!uri.contains(" "))
        }
    }

    @Test
    fun offline_qr_matrix_generates_valid_finder_modules_for_every_tier() {
        SupportUpiConfig.tipTiers.forEach { tier ->
            val uri = SupportUpiConfig.buildUpiPaymentUri(tier)
            val qr = SupportUpiConfig.generateQrMatrix(uri)
            assertNotNull(qr)
            val matrix = qr!!
            assertTrue(matrix.size >= 21)
            // Top-left 7x7 finder pattern center and corners are always dark
            assertTrue(matrix.isDark(0, 0))
            assertTrue(matrix.isDark(3, 3))
            assertTrue(matrix.isDark(matrix.size - 1, 0))
        }
    }
}
