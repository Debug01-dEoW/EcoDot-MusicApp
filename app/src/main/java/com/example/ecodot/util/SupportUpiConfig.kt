package com.example.ecodot.util

import java.net.URLEncoder

data class SupportTipTier(
    val id: String,
    val emoji: String,
    val title: String,
    val amountInr: Int
) {
    val note: String
        get() = "$title ₹$amountInr - EcoDot"
}

/**
 * Developer UPI tipping configuration and deep-link URI builder for FamPay (`8799114016@fam`).
 */
object SupportUpiConfig {
    const val UPI_ID = "8799114016@fam"
    const val PAYEE_NAME = "Deep"
    const val CURRENCY = "INR"
    const val GITHUB_SUPPORT_PAGE_URL = "https://debug01-deow.github.io/EcoDot-MusicApp/"

    val tipTiers: List<SupportTipTier> = listOf(
        SupportTipTier(id = "chai", emoji = "🍵", title = "Buy me Chai", amountInr = 13),
        SupportTipTier(id = "coffee", emoji = "☕", title = "Buy me Coffee", amountInr = 29),
        SupportTipTier(id = "latte", emoji = "🥛", title = "Buy me Latte", amountInr = 49),
        SupportTipTier(id = "lunch", emoji = "🍱", title = "Buy me Lunch", amountInr = 99)
    )

    fun buildUpiPaymentUri(tier: SupportTipTier): String {
        return buildUpiPaymentUri(amountInr = tier.amountInr, note = tier.note)
    }

    fun buildUpiPaymentUri(
        amountInr: Int,
        note: String = "Support EcoDot"
    ): String {
        val safeAmount = amountInr.coerceAtLeast(1)
        val encodedName = encodeQueryParam(PAYEE_NAME)
        val encodedNote = encodeQueryParam(note)
        // Keep `@` unencoded in `pa` for maximum compatibility across Indian UPI apps.
        return "upi://pay?pa=$UPI_ID&pn=$encodedName&am=$safeAmount&cu=$CURRENCY&tn=$encodedNote"
    }

    private fun encodeQueryParam(value: String): String {
        return URLEncoder.encode(value, "UTF-8").replace("+", "%20")
    }
}
