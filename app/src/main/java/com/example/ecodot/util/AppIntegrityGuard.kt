package com.example.ecodot.util

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Debug
import java.security.MessageDigest

/**
 * Lightweight anti-tamper & anti-reverse-engineering guard for release builds.
 * Verifies the APK signing certificate matches the official EcoDot release keystore
 * and detects active debuggers attached to non-debuggable release installs.
 */
object AppIntegrityGuard {
    // Official EcoDot release signing certificate SHA-256 (lowercase hex, no colons)
    private const val OFFICIAL_RELEASE_SHA256 =
        "0b8af14963a1717ef0502accb16a9e8050f65d11110b3363e59e6a5b03d49d9e"

    fun isDebugBuild(context: Context): Boolean =
        (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0

    fun isDebuggerAttached(): Boolean =
        runCatching { Debug.isDebuggerConnected() || Debug.waitingForDebugger() }.getOrDefault(false)

    fun isOfficialReleaseOrDebug(context: Context): Boolean {
        if (isDebugBuild(context)) return true
        if (isDebuggerAttached()) return false
        return verifyReleaseSignature(context)
    }

    @Suppress("DEPRECATION")
    private fun verifyReleaseSignature(context: Context): Boolean = runCatching {
        val pm = context.packageManager
        val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val info = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNING_CERTIFICATES)
            val signingInfo = info.signingInfo ?: return@runCatching false
            if (signingInfo.hasMultipleSigners()) signingInfo.apkContentsSigners
            else signingInfo.signingCertificateHistory
        } else {
            pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES).signatures
        } ?: return@runCatching false

        val md = MessageDigest.getInstance("SHA-256")
        signatures.any { sig ->
            val digestHex = md.digest(sig.toByteArray()).joinToString("") { "%02x".format(it) }
            digestHex.equals(OFFICIAL_RELEASE_SHA256, ignoreCase = true)
        }
    }.getOrDefault(false)
}
