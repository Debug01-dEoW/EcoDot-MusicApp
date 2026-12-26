package com.example.ecodot.ui.screens

import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ecodot.R
import com.example.ecodot.data.local.prefs.AppLogoStyle
import com.example.ecodot.domain.model.AuthValidation
import com.example.ecodot.ui.components.AdaptiveCenteredBox
import com.example.ecodot.ui.components.EcoDotBrandMark
import com.example.ecodot.ui.theme.EcoDotAmbientBackdrop
import com.example.ecodot.ui.theme.InterFontFamily
import com.example.ecodot.ui.theme.LocalEcoDotThemeTokens
import com.example.ecodot.ui.theme.poppinsFamily
import kotlinx.coroutines.delay

private enum class AuthTab { SIGN_IN, CREATE_ACCOUNT }
private enum class AuthStep { LANDING, EMAIL_AUTH }

/**
 * Mandatory first-launch / upgrade Sign-In, Sign-Up, and Guest gate powered by live Firebase Auth:
 * - **Continue with Google**: Real Android Credential Manager account picker → Firebase Auth + Firestore.
 * - **Email & Password**: Real Firebase Auth + FREE instant verification email sent to inbox.
 * - **Continue as Guest**: Real Anonymous Firebase Auth UID (local library only; cloud backups blocked).
 *
 * Also notes honestly that custom 6-digit Email OTP on new devices (`sendNewDeviceOtp` Cloud Function)
 * activates once Firebase Blaze + `RESEND_API_KEY` secret are enabled.
 */
@Composable
fun AuthGateScreen(
    isBackendConfigured: Boolean = false,
    allowDismissAsModal: Boolean = false,
    initialDisplayName: String = "",
    initialEmail: String = "",
    onGoogleSignInFirebase: (onResult: (Result<Unit>) -> Unit) -> Unit = {},
    onEmailAuthFirebase: (
        displayName: String,
        email: String,
        password: String,
        isSignUp: Boolean,
        enableEmail2fa: Boolean,
        onResult: (Result<String>) -> Unit
    ) -> Unit = { _, _, _, _, _, _ -> },
    @Suppress("UNUSED_PARAMETER")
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
    var password by remember { mutableStateOf("") }
    var enableEmail2fa by remember { mutableStateOf(true) }
    var consentAccepted by remember { mutableStateOf(true) }
    var isBusy by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    var failedAttempts by remember { mutableIntStateOf(0) }
    var lastAttemptMs by remember { mutableLongStateOf(0L) }
    var cooldownSec by remember { mutableIntStateOf(0) }

    LaunchedEffect(failedAttempts, lastAttemptMs) {
        while (true) {
            val rem = AuthValidation.computeCooldownRemainingSec(failedAttempts, lastAttemptMs)
            cooldownSec = rem
            if (rem <= 0) break
            delay(500L)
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
                            Text("Close", fontFamily = InterFontFamily, color = tokens.textSecondary, fontSize = 14.sp)
                        }
                    }
                } else {
                    Spacer(modifier = Modifier.height(10.dp))
                }

                // Prism (Chromatic Glass) Logo
                EcoDotBrandMark(
                    style = AppLogoStyle.CHROMATIC_GLASS,
                    size = 64.dp
                )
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
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        when (currentStep) {
                            AuthStep.LANDING -> {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(CircleShape)
                                        .background(tokens.surfaceElevated)
                                        .clickable(enabled = !isBusy) {}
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

                                // Real Google Sign-In via Credential Manager + Firebase Auth
                                Button(
                                    onClick = {
                                        if (cooldownSec > 0 || isBusy) return@Button
                                        errorMessage = null
                                        isBusy = true
                                        onGoogleSignInFirebase { res ->
                                            isBusy = false
                                            res.onFailure { err ->
                                                failedAttempts += 1
                                                lastAttemptMs = System.currentTimeMillis()
                                                errorMessage = err.localizedMessage
                                                    ?.takeIf { it.isNotBlank() }
                                                    ?: "Google sign-in failed. Try Email or Guest."
                                            }
                                        }
                                    },
                                    enabled = consentAccepted && cooldownSec == 0 && !isBusy,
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
                                    if (isBusy) {
                                        CircularProgressIndicator(
                                            color = Color(0xFF111111),
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    } else {
                                        Image(
                                            painter = painterResource(id = R.drawable.ic_google_g),
                                            contentDescription = null,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Text(
                                        text = when {
                                            cooldownSec > 0 -> "Wait ${cooldownSec}s..."
                                            isBusy -> "Connecting to Google..."
                                            activeTab == AuthTab.SIGN_IN -> "Sign in with Google"
                                            else -> "Continue with Google"
                                        },
                                        fontFamily = poppinsFamily,
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }

                                // Real Email + Free Firebase Verification Email option
                                OutlinedButton(
                                    onClick = {
                                        errorMessage = null
                                        step = AuthStep.EMAIL_AUTH
                                    },
                                    enabled = consentAccepted && !isBusy,
                                    shape = RoundedCornerShape(16.dp),
                                    border = BorderStroke(0.9.dp, tokens.borderStrong),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = tokens.textPrimary),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp)
                                ) {
                                    Text(
                                        text = if (activeTab == AuthTab.SIGN_IN) "Sign in with Email" else "Sign up with Email (sends verification)",
                                        fontFamily = poppinsFamily,
                                        fontSize = 13.5.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }

                                TextButton(
                                    enabled = !isBusy,
                                    onClick = {
                                        errorMessage = null
                                        onContinueAsGuest()
                                    }
                                ) {
                                    Text(
                                        text = "Continue as Guest",
                                        fontFamily = poppinsFamily,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = tokens.textSecondary
                                    )
                                }

                                if (errorMessage != null) {
                                    Text(
                                        text = errorMessage.orEmpty(),
                                        fontFamily = InterFontFamily,
                                        fontSize = 12.sp,
                                        color = Color(0xFFFF6B6B),
                                        textAlign = TextAlign.Center,
                                        modifier = Modifier.padding(horizontal = 8.dp)
                                    )
                                }

                                Text(
                                    text = "Guests get full local listening & dynamic feeds. Cloud sync & cross-device backup require Google or verified Email.",
                                    fontFamily = InterFontFamily,
                                    fontSize = 11.5.sp,
                                    color = tokens.textMuted,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(horizontal = 6.dp)
                                )

                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(14.dp))
                                        .clickable { consentAccepted = !consentAccepted }
                                        .padding(horizontal = 4.dp, vertical = 2.dp),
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
                                        text = "Minimal profile storage only (name, email & photo URL — never contacts, files, or GPS).",
                                        fontFamily = InterFontFamily,
                                        fontSize = 11.5.sp,
                                        color = tokens.textSecondary
                                    )
                                }

                                PrivacyAndProtectionCard(
                                    isBackendConfigured = isBackendConfigured,
                                    deviceLabel = safeDeviceLabel
                                )
                            }

                            AuthStep.EMAIL_AUTH -> {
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
                                            text = if (activeTab == AuthTab.SIGN_IN) "Sign in with Email" else "Create Account with Email",
                                            fontFamily = poppinsFamily,
                                            fontSize = 17.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = tokens.textPrimary
                                        )
                                        Text(
                                            text = if (activeTab == AuthTab.CREATE_ACCOUNT) {
                                                "Firebase sends a real verification email to your inbox right away."
                                            } else {
                                                "Sign in with your verified EcoDot email & password."
                                            },
                                            fontFamily = InterFontFamily,
                                            fontSize = 12.sp,
                                            color = tokens.textSecondary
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
                                            onValueChange = { email = it.take(100); errorMessage = null },
                                            label = { Text("Email address") },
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

                                        OutlinedTextField(
                                            value = password,
                                            onValueChange = { password = it.take(128); errorMessage = null },
                                            label = { Text("Password (min 6 characters)") },
                                            singleLine = true,
                                            visualTransformation = PasswordVisualTransformation(),
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                            shape = RoundedCornerShape(14.dp),
                                            colors = OutlinedTextFieldDefaults.colors(
                                                focusedBorderColor = tokens.accent,
                                                unfocusedBorderColor = tokens.borderSubtle,
                                                focusedTextColor = tokens.textPrimary,
                                                unfocusedTextColor = tokens.textPrimary
                                            ),
                                            modifier = Modifier.fillMaxWidth()
                                        )

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                                Text(
                                                    text = "Email 2FA on new devices",
                                                    fontFamily = InterFontFamily,
                                                    fontSize = 12.5.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    color = tokens.textPrimary
                                                )
                                                Text(
                                                    text = "6-digit OTP activates after Blaze + RESEND_API_KEY",
                                                    fontFamily = InterFontFamily,
                                                    fontSize = 11.sp,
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
                                                if (cooldownSec > 0 || isBusy) return@Button
                                                if (!AuthValidation.isValidEmail(email)) {
                                                    errorMessage = "Enter a valid email address."
                                                    return@Button
                                                }
                                                if (password.length < 6) {
                                                    errorMessage = "Password must be at least 6 characters."
                                                    return@Button
                                                }
                                                isBusy = true
                                                errorMessage = null
                                                val isSignUp = activeTab == AuthTab.CREATE_ACCOUNT
                                                onEmailAuthFirebase(
                                                    displayName,
                                                    email.trim(),
                                                    password,
                                                    isSignUp,
                                                    enableEmail2fa
                                                ) { res ->
                                                    isBusy = false
                                                    res.onFailure { err ->
                                                        failedAttempts += 1
                                                        lastAttemptMs = System.currentTimeMillis()
                                                        errorMessage = err.localizedMessage ?: "Authentication failed."
                                                    }
                                                }
                                            },
                                            enabled = cooldownSec == 0 && !isBusy,
                                            shape = RoundedCornerShape(14.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = tokens.accent,
                                                contentColor = Color.Black
                                            ),
                                            modifier = Modifier.fillMaxWidth().height(50.dp)
                                        ) {
                                            Text(
                                                text = when {
                                                    isBusy -> "Please wait..."
                                                    cooldownSec > 0 -> "Wait ${cooldownSec}s"
                                                    activeTab == AuthTab.CREATE_ACCOUNT -> "Create Account & Verify Email"
                                                    else -> "Sign In"
                                                },
                                                fontFamily = poppinsFamily,
                                                fontSize = 14.sp,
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
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = if (isBackendConfigured) "FIREBASE CONNECTED · PRIVACY & SECURITY" else "PRIVACY & SECURITY",
            fontFamily = InterFontFamily,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.3.sp,
            color = tokens.textMuted
        )
        PrivacyBullet("Basic profile only", "Name, email & photo URL — never contacts, SMS, files, or GPS.")
        PrivacyBullet("Email verification live", "Firebase sends real verification emails immediately on Email Sign-Up.")
        PrivacyBullet("Safe device label", "Tagged as \"$deviceLabel\" (no IMEI/serial).")
    }
}

@Composable
private fun PrivacyBullet(title: String, detail: String) {
    val tokens = LocalEcoDotThemeTokens.current
    Row(verticalAlignment = Alignment.Top) {
        Box(
            modifier = Modifier
                .padding(top = 6.dp)
                .size(4.5.dp)
                .clip(CircleShape)
                .background(tokens.accent)
        )
        Spacer(modifier = Modifier.width(9.dp))
        Column {
            Text(
                text = title,
                fontFamily = InterFontFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = tokens.textPrimary
            )
            Text(
                text = detail,
                fontFamily = InterFontFamily,
                fontSize = 11.sp,
                color = tokens.textSecondary,
                lineHeight = 15.sp
            )
        }
    }
}
