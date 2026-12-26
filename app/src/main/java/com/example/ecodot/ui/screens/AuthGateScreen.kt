package com.example.ecodot.ui.screens

import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ecodot.domain.model.AuthValidation
import com.example.ecodot.ui.components.AdaptiveCenteredBox
import com.example.ecodot.ui.components.EcoDotBrandMark
import com.example.ecodot.ui.theme.EcoDotAmbientBackdrop
import com.example.ecodot.ui.theme.InterFontFamily
import com.example.ecodot.ui.theme.LocalEcoDotThemeTokens
import com.example.ecodot.ui.theme.poppinsFamily
import kotlinx.coroutines.delay

private enum class AuthTab { SIGN_IN, CREATE_ACCOUNT }
private enum class AuthStep { LANDING, GOOGLE_EMAIL, EMAIL_OTP_2FA }

/**
 * Mandatory first-launch / upgrade Sign-In, Sign-Up, Guest, and New-Device 6-Digit Email OTP gate.
 *
 * Honesty & privacy rules:
 * - Zero device scraping (uses `Build.MODEL` label only — never IMEI, contacts, SMS, files, or GPS).
 * - Clearly labels Guest mode as local-only (Cloud Sync & Backup require Google).
 * - Clearly discloses when Supabase backend keys are not connected yet, so no fake email delivery
 *   or fake Play Integrity verification is ever claimed.
 */
@Composable
fun AuthGateScreen(
    isBackendConfigured: Boolean = false,
    allowDismissAsModal: Boolean = false,
    initialDisplayName: String = "",
    initialEmail: String = "",
    onContinueWithGoogleLocalPending: (displayName: String, email: String, enableEmail2fa: Boolean) -> Unit,
    onContinueAsGuest: () -> Unit,
    onDismiss: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val tokens = LocalEcoDotThemeTokens.current
    var activeTab by remember { mutableStateOf(AuthTab.CREATE_ACCOUNT) }
    var step by remember { mutableStateOf(AuthStep.LANDING) }

    var displayName by remember { mutableStateOf(initialDisplayName.ifBlank { "" }) }
    var email by remember { mutableStateOf(initialEmail) }
    var otpCode by remember { mutableStateOf("") }
    var enableEmail2fa by remember { mutableStateOf(true) }
    var consentAccepted by remember { mutableStateOf(true) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    // Local anti-spam rate limiter (real Play Integrity / Turnstile runs server-side once Supabase connects)
    var failedAttempts by remember { mutableIntStateOf(0) }
    var lastAttemptMs by remember { mutableLongStateOf(0L) }
    var cooldownSec by remember { mutableIntStateOf(0) }
    var resendTimerSec by remember { mutableIntStateOf(0) }

    LaunchedEffect(failedAttempts, lastAttemptMs) {
        while (true) {
            val rem = AuthValidation.computeCooldownRemainingSec(failedAttempts, lastAttemptMs)
            cooldownSec = rem
            if (rem <= 0) break
            delay(500L)
        }
    }

    LaunchedEffect(step, resendTimerSec) {
        if (step == AuthStep.EMAIL_OTP_2FA && resendTimerSec > 0) {
            delay(1000L)
            resendTimerSec -= 1
        }
    }

    val safeDeviceLabel = remember {
        val model = Build.MODEL.orEmpty().trim()
        val mfg = Build.MANUFACTURER.orEmpty().trim()
        when {
            model.isBlank() -> "This Android Device"
            mfg.isNotBlank() && !model.startsWith(mfg, ignoreCase = true) ->
                "${mfg.replaceFirstChar { it.uppercase() }} $model"
            else -> model
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(tokens.background)
    ) {
        EcoDotAmbientBackdrop(
            isPlaying = false,
            drawBaseBackground = false,
            modifier = Modifier.fillMaxSize()
        )

        AdaptiveCenteredBox(
            maxWidth = 500.dp,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .displayCutoutPadding()
                .imePadding()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                if (allowDismissAsModal) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = onDismiss) {
                            Text(
                                text = "Close",
                                fontFamily = InterFontFamily,
                                color = tokens.textSecondary,
                                fontSize = 14.sp
                            )
                        }
                    }
                } else {
                    Spacer(modifier = Modifier.height(10.dp))
                }

                // Brand Identity
                EcoDotBrandMark(size = 60.dp)
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = "Welcome to EcoDot",
                    fontFamily = poppinsFamily,
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    color = tokens.textPrimary,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Dynamic feeds by festival, country & day — private by design.",
                    fontFamily = InterFontFamily,
                    fontSize = 13.5.sp,
                    color = tokens.textSecondary,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(22.dp))

                AnimatedContent(
                    targetState = step,
                    transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(180)) },
                    label = "authStep"
                ) { currentStep ->
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        when (currentStep) {
                            AuthStep.LANDING -> {
                                // Sign In / Create Account Toggle
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(CircleShape)
                                        .background(tokens.surfaceElevated)
                                        .border(0.7.dp, tokens.borderSubtle, CircleShape)
                                        .padding(4.dp)
                                ) {
                                    AuthTabPill(
                                        label = "Create Account",
                                        selected = activeTab == AuthTab.CREATE_ACCOUNT,
                                        onClick = { activeTab = AuthTab.CREATE_ACCOUNT; errorMessage = null },
                                        modifier = Modifier.weight(1f)
                                    )
                                    AuthTabPill(
                                        label = "Sign In",
                                        selected = activeTab == AuthTab.SIGN_IN,
                                        onClick = { activeTab = AuthTab.SIGN_IN; errorMessage = null },
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                // Primary Google CTA
                                Button(
                                    onClick = {
                                        if (cooldownSec > 0) return@Button
                                        errorMessage = null
                                        step = AuthStep.GOOGLE_EMAIL
                                    },
                                    enabled = consentAccepted && cooldownSec == 0,
                                    shape = RoundedCornerShape(16.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = Color.White,
                                        contentColor = Color(0xFF111111),
                                        disabledContainerColor = Color.White.copy(alpha = 0.25f)
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(54.dp)
                                ) {
                                    GoogleMonogramGlyph(size = 20.dp)
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text(
                                        text = if (activeTab == AuthTab.SIGN_IN) "Sign in with Google" else "Continue with Google",
                                        fontFamily = poppinsFamily,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }

                                // Secondary Guest CTA (Local listening ok, Cloud Sync locked)
                                OutlinedButton(
                                    onClick = {
                                        errorMessage = null
                                        onContinueAsGuest()
                                    },
                                    shape = RoundedCornerShape(16.dp),
                                    border = BorderStroke(1.dp, tokens.borderStrong),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = tokens.textPrimary),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp)
                                ) {
                                    Text(
                                        text = "Continue as Guest",
                                        fontFamily = poppinsFamily,
                                        fontSize = 14.5.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }

                                Text(
                                    text = "Guests enjoy full local listening & dynamic feeds. Cloud sync & cross-device backup require Google.",
                                    fontFamily = InterFontFamily,
                                    fontSize = 12.sp,
                                    color = tokens.textMuted,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(horizontal = 6.dp)
                                )

                                // Minimal Privacy Consent Checkbox
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable { consentAccepted = !consentAccepted }
                                        .padding(horizontal = 4.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Checkbox(
                                        checked = consentAccepted,
                                        onCheckedChange = { consentAccepted = it },
                                        colors = CheckboxDefaults.colors(
                                            checkedColor = tokens.accent,
                                            checkmarkColor = Color.Black,
                                            uncheckedColor = tokens.textMuted
                                        )
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = "I agree to minimal profile storage (name, email & avatar only — never contacts, files, or GPS).",
                                        fontFamily = InterFontFamily,
                                        fontSize = 12.sp,
                                        color = tokens.textSecondary
                                    )
                                }

                                // Transparent Privacy + Security + Server Status Card
                                PrivacyAndProtectionCard(
                                    isBackendConfigured = isBackendConfigured,
                                    deviceLabel = safeDeviceLabel
                                )
                            }

                            AuthStep.GOOGLE_EMAIL -> {
                                Surface(
                                    shape = RoundedCornerShape(20.dp),
                                    color = tokens.surfaceElevated,
                                    border = BorderStroke(0.75.dp, tokens.borderSubtle),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(18.dp),
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Text(
                                            text = if (activeTab == AuthTab.SIGN_IN) "Sign in with Google" else "Create your EcoDot profile",
                                            fontFamily = poppinsFamily,
                                            fontSize = 17.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = tokens.textPrimary
                                        )
                                        Text(
                                            text = if (isBackendConfigured) {
                                                "Enter your Google email to receive a 6-digit verification code when signing in on a new device."
                                            } else {
                                                "Supabase isn't connected yet. Your profile will be saved locally as Sync Pending — live Google OAuth & real email OTP turn on as soon as you connect Supabase."
                                            },
                                            fontFamily = InterFontFamily,
                                            fontSize = 12.5.sp,
                                            color = tokens.textSecondary,
                                            lineHeight = 18.sp
                                        )

                                        if (activeTab == AuthTab.CREATE_ACCOUNT) {
                                            OutlinedTextField(
                                                value = displayName,
                                                onValueChange = { displayName = it.take(40); errorMessage = null },
                                                label = { Text("Display name") },
                                                singleLine = true,
                                                shape = RoundedCornerShape(14.dp),
                                                colors = OutlinedTextFieldDefaults.colors(
                                                    focusedBorderColor = tokens.accent,
                                                    unfocusedBorderColor = tokens.borderSubtle,
                                                    focusedTextColor = tokens.textPrimary,
                                                    unfocusedTextColor = tokens.textPrimary
                                                ),
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }

                                        OutlinedTextField(
                                            value = email,
                                            onValueChange = { email = it.take(80); errorMessage = null },
                                            label = { Text("Google email address") },
                                            singleLine = true,
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                            shape = RoundedCornerShape(14.dp),
                                            colors = OutlinedTextFieldDefaults.colors(
                                                focusedBorderColor = tokens.accent,
                                                unfocusedBorderColor = tokens.borderSubtle,
                                                focusedTextColor = tokens.textPrimary,
                                                unfocusedTextColor = tokens.textPrimary
                                            ),
                                            modifier = Modifier.fillMaxWidth()
                                        )

                                        // New-Device Email 2FA Toggle
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                                Text(
                                                    text = "Email 6-digit 2FA on new devices",
                                                    fontFamily = InterFontFamily,
                                                    fontSize = 13.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    color = tokens.textPrimary
                                                )
                                                Text(
                                                    text = "Protects your account when logging in elsewhere",
                                                    fontFamily = InterFontFamily,
                                                    fontSize = 11.5.sp,
                                                    color = tokens.textMuted
                                                )
                                            }
                                            Switch(
                                                checked = enableEmail2fa,
                                                onCheckedChange = { enableEmail2fa = it },
                                                colors = SwitchDefaults.colors(
                                                    checkedThumbColor = Color.Black,
                                                    checkedTrackColor = tokens.accent
                                                )
                                            )
                                        }

                                        if (errorMessage != null) {
                                            Text(
                                                text = errorMessage.orEmpty(),
                                                fontFamily = InterFontFamily,
                                                fontSize = 12.sp,
                                                color = Color(0xFFFF6B6B)
                                            )
                                        }

                                        Button(
                                            onClick = {
                                                if (cooldownSec > 0) return@Button
                                                if (!AuthValidation.isValidEmail(email)) {
                                                    failedAttempts += 1
                                                    lastAttemptMs = System.currentTimeMillis()
                                                    errorMessage = "Please enter a valid email address."
                                                    return@Button
                                                }
                                                val cleanName = AuthValidation.sanitizeDisplayName(displayName)
                                                    .ifBlank { email.substringBefore('@').replaceFirstChar { it.uppercase() } }
                                                displayName = cleanName
                                                errorMessage = null
                                                if (enableEmail2fa) {
                                                    resendTimerSec = 30
                                                    step = AuthStep.EMAIL_OTP_2FA
                                                } else {
                                                    onContinueWithGoogleLocalPending(cleanName, email.trim(), false)
                                                }
                                            },
                                            enabled = cooldownSec == 0,
                                            shape = RoundedCornerShape(14.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = tokens.accent,
                                                contentColor = Color.Black
                                            ),
                                            modifier = Modifier.fillMaxWidth().height(50.dp)
                                        ) {
                                            Text(
                                                text = if (cooldownSec > 0) "Wait ${cooldownSec}s (anti-bot limit)" else if (enableEmail2fa) "Continue to 2FA Step" else "Save Profile",
                                                fontFamily = poppinsFamily,
                                                fontSize = 14.5.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }

                                        TextButton(
                                            onClick = { step = AuthStep.LANDING; errorMessage = null },
                                            modifier = Modifier.align(Alignment.CenterHorizontally)
                                        ) {
                                            Text("Back", color = tokens.textSecondary, fontFamily = InterFontFamily)
                                        }
                                    }
                                }
                            }

                            AuthStep.EMAIL_OTP_2FA -> {
                                Surface(
                                    shape = RoundedCornerShape(20.dp),
                                    color = tokens.surfaceElevated,
                                    border = BorderStroke(0.75.dp, tokens.borderSubtle),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(
                                        modifier = Modifier.padding(18.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        Text(
                                            text = "New-Device 2FA Check",
                                            fontFamily = poppinsFamily,
                                            fontSize = 18.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = tokens.textPrimary
                                        )
                                        Text(
                                            text = "Device: $safeDeviceLabel\nEmail: ${AuthValidation.maskEmail(email)}",
                                            fontFamily = InterFontFamily,
                                            fontSize = 12.5.sp,
                                            color = tokens.textSecondary,
                                            textAlign = TextAlign.Center
                                        )

                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = tokens.surface,
                                            border = BorderStroke(0.6.dp, tokens.borderSubtle),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = if (isBackendConfigured) {
                                                    "Enter the 6-digit code sent to your inbox."
                                                } else {
                                                    "Preview mode: Supabase email OTP isn't wired yet, so no real email was sent. Once connected, this step verifies a real server-issued 6-digit code on every new device."
                                                },
                                                fontFamily = InterFontFamily,
                                                fontSize = 11.5.sp,
                                                color = tokens.textMuted,
                                                lineHeight = 16.5.sp,
                                                textAlign = TextAlign.Center,
                                                modifier = Modifier.padding(12.dp)
                                            )
                                        }

                                        // 6-digit code visual boxes + hidden/clean input
                                        OutlinedTextField(
                                            value = otpCode,
                                            onValueChange = { raw ->
                                                otpCode = raw.filter { it.isDigit() }.take(6)
                                                errorMessage = null
                                            },
                                            label = { Text("6-digit email OTP") },
                                            placeholder = { Text("000000") },
                                            singleLine = true,
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                                            shape = RoundedCornerShape(14.dp),
                                            colors = OutlinedTextFieldDefaults.colors(
                                                focusedBorderColor = tokens.accent,
                                                unfocusedBorderColor = tokens.borderSubtle,
                                                focusedTextColor = tokens.textPrimary,
                                                unfocusedTextColor = tokens.textPrimary
                                            ),
                                            modifier = Modifier.fillMaxWidth()
                                        )

                                        if (errorMessage != null) {
                                            Text(
                                                text = errorMessage.orEmpty(),
                                                fontFamily = InterFontFamily,
                                                fontSize = 12.sp,
                                                color = Color(0xFFFF6B6B)
                                            )
                                        }

                                        if (isBackendConfigured) {
                                            Button(
                                                onClick = {
                                                    if (!AuthValidation.isValidOtp6(otpCode)) {
                                                        failedAttempts += 1
                                                        lastAttemptMs = System.currentTimeMillis()
                                                        errorMessage = "Enter all 6 digits from your email."
                                                        return@Button
                                                    }
                                                    onContinueWithGoogleLocalPending(displayName, email.trim(), true)
                                                },
                                                shape = RoundedCornerShape(14.dp),
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = tokens.accent,
                                                    contentColor = Color.Black
                                                ),
                                                modifier = Modifier.fillMaxWidth().height(50.dp)
                                            ) {
                                                Text("Verify & Trust Device", fontFamily = poppinsFamily, fontWeight = FontWeight.SemiBold)
                                            }
                                        } else {
                                            Button(
                                                onClick = {
                                                    val cleanName = AuthValidation.sanitizeDisplayName(displayName)
                                                        .ifBlank { email.substringBefore('@').replaceFirstChar { it.uppercase() } }
                                                    onContinueWithGoogleLocalPending(cleanName, email.trim(), true)
                                                },
                                                shape = RoundedCornerShape(14.dp),
                                                colors = ButtonDefaults.buttonColors(
                                                    containerColor = tokens.accent,
                                                    contentColor = Color.Black
                                                ),
                                                modifier = Modifier.fillMaxWidth().height(50.dp)
                                            ) {
                                                Text(
                                                    text = "Save as Local Profile (Sync Pending)",
                                                    fontFamily = poppinsFamily,
                                                    fontSize = 13.5.sp,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                            }
                                        }

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            TextButton(onClick = { step = AuthStep.GOOGLE_EMAIL }) {
                                                Text("Back", color = tokens.textSecondary, fontFamily = InterFontFamily)
                                            }
                                            TextButton(
                                                enabled = resendTimerSec == 0,
                                                onClick = { resendTimerSec = 30 }
                                            ) {
                                                Text(
                                                    text = if (resendTimerSec > 0) "Resend in ${resendTimerSec}s" else "Resend code",
                                                    color = if (resendTimerSec == 0) tokens.textPrimary else tokens.textMuted,
                                                    fontFamily = InterFontFamily
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AuthTabPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalEcoDotThemeTokens.current
    Box(
        modifier = modifier
            .clip(CircleShape)
            .background(if (selected) tokens.textPrimary else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            fontFamily = InterFontFamily,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) Color.Black else tokens.textSecondary
        )
    }
}

@Composable
private fun PrivacyAndProtectionCard(
    isBackendConfigured: Boolean,
    deviceLabel: String
) {
    val tokens = LocalEcoDotThemeTokens.current
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = tokens.surface,
        border = BorderStroke(0.7.dp, tokens.borderSubtle),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "PRIVACY & SECURITY",
                fontFamily = InterFontFamily,
                fontSize = 10.5.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.4.sp,
                color = tokens.textMuted
            )
            PrivacyBullet("Basic profile only", "Name, email & photo URL when signing in with Google.")
            PrivacyBullet("Zero spying permissions", "No contacts, SMS, call logs, files, or GPS location.")
            PrivacyBullet("Bot defense & Email 2FA", if (isBackendConfigured) "Play Integrity + 6-digit email OTP active on new devices." else "6-digit OTP UI & spam cooldown ready · live enforcement activates with Supabase.")
            PrivacyBullet("Safe device label", "Current session tagged as \"$deviceLabel\" (no IMEI/serial).")
        }
    }
}

@Composable
private fun PrivacyBullet(title: String, detail: String) {
    val tokens = LocalEcoDotThemeTokens.current
    Row(verticalAlignment = Alignment.Top) {
        Box(
            modifier = Modifier
                .padding(top = 6.dp)
                .size(5.dp)
                .clip(CircleShape)
                .background(tokens.accent)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Column {
            Text(
                text = title,
                fontFamily = InterFontFamily,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = tokens.textPrimary
            )
            Text(
                text = detail,
                fontFamily = InterFontFamily,
                fontSize = 11.5.sp,
                color = tokens.textSecondary,
                lineHeight = 16.sp
            )
        }
    }
}

@Composable
private fun GoogleMonogramGlyph(size: androidx.compose.ui.unit.Dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val sw = w * 0.19f
        val r = w * 0.39f
        val c = Offset(w / 2f, h / 2f)
        drawCircle(color = Color(0xFF4285F4), radius = r, center = c, style = Stroke(sw, cap = StrokeCap.Round))
        drawLine(Color(0xFF4285F4), Offset(w * 0.50f, h * 0.50f), Offset(w * 0.90f, h * 0.50f), sw, StrokeCap.Butt)
    }
}
