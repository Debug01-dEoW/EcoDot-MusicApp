package com.example.ecodot.util

import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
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

class QrMatrix(
    val size: Int,
    val darkModules: BooleanArray
) {
    fun isDark(x: Int, y: Int): Boolean {
        if (x !in 0 until size || y !in 0 until size) return false
        return darkModules[y * size + x]
    }
}

/**
 * Developer UPI tipping configuration, deep-link URI builder, and offline QR encoder for FamPay.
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

    fun generateQrMatrix(content: String): QrMatrix? {
        return runCatching {
            val hints = mapOf(
                EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
                EncodeHintType.MARGIN to 0
            )
            val matrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, 0, 0, hints)
            val dimension = maxOf(matrix.width, matrix.height)
            val bits = BooleanArray(dimension * dimension)
            for (y in 0 until dimension) {
                for (x in 0 until dimension) {
                    bits[y * dimension + x] = matrix.get(x, y)
                }
            }
            QrMatrix(size = dimension, darkModules = bits)
        }.getOrNull()
    }

    private fun encodeQueryParam(value: String): String {
        return URLEncoder.encode(value, "UTF-8").replace("+", "%20")
    }
}
