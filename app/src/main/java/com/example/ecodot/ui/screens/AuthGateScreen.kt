package com.example.ecodot.ui.screens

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
import androidx.compose.ui.text.input.VisualTransformation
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
private enum class AuthStep { LANDING, EMAIL_AUTH, FORGOT_PASSWORD, NEW_DEVICE_OTP, CHOOSE_USERNAME }

/**
 * Privacy-first Sign-In, Create Account (with Username, Password policy reminders + Show/Hide),
 * Forgot Password reset flow, Google Sign-In, Username setup, and Guest access.
 * Never exposes internal server names, API keys, secret names, admin keys, or device model strings.
 */
@Composable
fun AuthGateScreen(
    @Suppress("UNUSED_PARAMETER") isBackendConfigured: Boolean = false,
    allowDismissAsModal: Boolean = false,
    initialDisplayName: String = "",
    initialUsername: String = "",
    initialEmail: String = "",
    onGoogleSignInFirebase: (onResult: (Result<Unit>) -> Unit) -> Unit = {},
    onEmailAuthFirebase: (
        displayName: String,
        username: String,
        email: String,
        password: String,
        isSignUp: Boolean,
        enableEmail2fa: Boolean,
        onResult: (Result<String>) -> Unit
    ) -> Unit = { _, _, _, _, _, _, _ -> },
    onForgotPassword: (email: String, onResult: (Result<String>) -> Unit) -> Unit = { _, _ -> },
    pendingNewDeviceOtp: Boolean = false,
    onVerifyNewDeviceOtp: (code: String, onResult: (Result<Unit>) -> Unit) -> Unit = { _, _ -> },
    onResendNewDeviceOtp: (onResult: (Result<Unit>) -> Unit) -> Unit = {},
    pendingUsernameSetup: Boolean = false,
    onSaveUsername: (username: String, onResult: (Result<String>) -> Unit) -> Unit = { _, _ -> },
    onSkipUsernameSetup: () -> Unit = {},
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
    var username by remember { mutableStateOf(initialUsername.ifBlank { "" }) }
    var email by remember { mutableStateOf(initialEmail) }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var otpCode by remember { mutableStateOf("") }
    var resendTimerSec by remember { mutableIntStateOf(0) }
    var showPassword by remember { mutableStateOf(false) }
    var showConfirmPassword by remember { mutableStateOf(false) }
    var enableEmail2fa by remember { mutableStateOf(true) }
    var consentAccepted by remember { mutableStateOf(true) }
    var isBusy by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var infoMessage by remember { mutableStateOf<String?>(null) }

    var failedAttempts by remember { mutableIntStateOf(0) }
    var lastAttemptMs by remember { mutableLongStateOf(0L) }
    var cooldownSec by remember { mutableIntStateOf(0) }

    LaunchedEffect(pendingNewDeviceOtp, pendingUsernameSetup) {
        when {
            pendingNewDeviceOtp -> {
                otpCode = ""
                resendTimerSec = 30
                step = AuthStep.NEW_DEVICE_OTP
            }
            pendingUsernameSetup -> {
                if (username.isBlank() && initialUsername.isNotBlank() && !initialUsername.startsWith("listener_")) {
                    username = initialUsername
                }
                errorMessage = null
                infoMessage = null
                step = AuthStep.CHOOSE_USERNAME
            }
        }
    }

    LaunchedEffect(step, resendTimerSec) {
        if (step == AuthStep.NEW_DEVICE_OTP && resendTimerSec > 0) {
            delay(1000L)
            resendTimerSec -= 1
        }
    }

    LaunchedEffect(failedAttempts, lastAttemptMs) {
        while (true) {
            val rem = AuthValidation.computeCooldownRemainingSec(failedAttempts, lastAttemptMs)
            cooldownSec = rem
            if (rem <= 0) break
            delay(500L)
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
                                        .padding(4.dp)
                                ) {
                                    AuthTabPill(
                                        label = "Create Account",
                                        selected = activeTab == AuthTab.CREATE_ACCOUNT,
                                        onClick = {
                                            activeTab = AuthTab.CREATE_ACCOUNT
                                            errorMessage = null
                                            infoMessage = null
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                    AuthTabPill(
                                        label = "Sign In",
                                        selected = activeTab == AuthTab.SIGN_IN,
                                        onClick = {
                                            activeTab = AuthTab.SIGN_IN
                                            errorMessage = null
                                            infoMessage = null
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                Button(
                                    onClick = {
                                        if (cooldownSec > 0 || isBusy) return@Button
                                        errorMessage = null
                                        infoMessage = null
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

                                OutlinedButton(
                                    onClick = {
                                        errorMessage = null
                                        infoMessage = null
                                        password = ""
                                        confirmPassword = ""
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
                                        text = if (activeTab == AuthTab.SIGN_IN) "Sign in with Email" else "Create Account with Email",
                                        fontFamily = poppinsFamily,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                }

                                if (activeTab == AuthTab.SIGN_IN) {
                                    TextButton(
                                        enabled = !isBusy,
                                        onClick = {
                                            errorMessage = null
                                            infoMessage = null
                                            step = AuthStep.FORGOT_PASSWORD
                                        }
                                    ) {
                                        Text(
                                            text = "Forgot password?",
                                            fontFamily = InterFontFamily,
                                            fontSize = 12.5.sp,
                                            color = tokens.accent
                                        )
                                    }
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
                                    text = "Guests enjoy full local listening & dynamic feeds. Cloud sync & cross-device backup require an account.",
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

                                PrivacyAndProtectionFooter()
                            }

                            AuthStep.EMAIL_AUTH -> {
                                val isSignUp = activeTab == AuthTab.CREATE_ACCOUNT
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
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = if (isSignUp) "Create Account" else "Sign In",
                                                fontFamily = poppinsFamily,
                                                fontSize = 18.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = tokens.textPrimary
                                            )
                                            TextButton(
                                                onClick = {
                                                    activeTab = if (isSignUp) AuthTab.SIGN_IN else AuthTab.CREATE_ACCOUNT
                                                    confirmPassword = ""
                                                    errorMessage = null
                                                    infoMessage = null
                                                }
                                            ) {
                                                Text(
                                                    text = if (isSignUp) "Have an account?" else "New user?",
                                                    fontFamily = InterFontFamily,
                                                    fontSize = 12.sp,
                                                    color = tokens.accent
                                                )
                                            }
                                        }

                                        Text(
                                            text = if (isSignUp) {
                                                "We'll send a verification link to confirm your email."
                                            } else {
                                                "Enter your email and password to sign in."
                                            },
                                            fontFamily = InterFontFamily,
                                            fontSize = 12.sp,
                                            color = tokens.textSecondary
                                        )

                                        if (isSignUp) {
                                            OutlinedTextField(
                                                value = username,
                                                onValueChange = {
                                                    username = it.replace(" ", "").take(AuthValidation.USERNAME_MAX_LENGTH)
                                                    errorMessage = null
                                                },
                                                label = { Text("Username") },
                                                prefix = { Text("@", color = tokens.textSecondary) },
                                                supportingText = {
                                                    Text(
                                                        text = "Shown on your profile (3–24 chars: letters, numbers, ., _, -)",
                                                        fontFamily = InterFontFamily,
                                                        fontSize = 10.5.sp,
                                                        color = if (username.isNotBlank() && !AuthValidation.isValidUsername(username)) {
                                                            Color(0xFFFF6B6B)
                                                        } else {
                                                            tokens.textMuted
                                                        }
                                                    )
                                                },
                                                singleLine = true,
                                                shape = RoundedCornerShape(14.dp),
                                                colors = authFieldColors(tokens),
                                                modifier = Modifier.fillMaxWidth()
                                            )

                                            OutlinedTextField(
                                                value = displayName,
                                                onValueChange = { displayName = it.take(40); errorMessage = null },
                                                label = { Text("Full name (private)") },
                                                supportingText = {
                                                    Text(
                                                        text = "Kept private for account verification — never shown on your profile.",
                                                        fontFamily = InterFontFamily,
                                                        fontSize = 10.5.sp,
                                                        color = tokens.textMuted
                                                    )
                                                },
                                                singleLine = true,
                                                shape = RoundedCornerShape(14.dp),
                                                colors = authFieldColors(tokens),
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }

                                        OutlinedTextField(
                                            value = email,
                                            onValueChange = { email = it.take(100); errorMessage = null; infoMessage = null },
                                            label = { Text("Email address") },
                                            singleLine = true,
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                            shape = RoundedCornerShape(14.dp),
                                            colors = authFieldColors(tokens),
                                            modifier = Modifier.fillMaxWidth()
                                        )

                                        OutlinedTextField(
                                            value = password,
                                            onValueChange = { password = it.take(128); errorMessage = null },
                                            label = {
                                                Text(if (isSignUp) "Create password" else "Password")
                                            },
                                            singleLine = true,
                                            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                            trailingIcon = {
                                                Text(
                                                    text = if (showPassword) "Hide" else "Show",
                                                    fontFamily = InterFontFamily,
                                                    fontSize = 11.5.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    color = tokens.textSecondary,
                                                    modifier = Modifier
                                                        .clickable { showPassword = !showPassword }
                                                        .padding(horizontal = 12.dp, vertical = 6.dp)
                                                )
                                            },
                                            shape = RoundedCornerShape(14.dp),
                                            colors = authFieldColors(tokens),
                                            modifier = Modifier.fillMaxWidth()
                                        )

                                        val pwStatus = remember(password) { AuthValidation.evaluatePassword(password) }
                                        PasswordRequirementsReminder(
                                            status = pwStatus,
                                            isSignUp = isSignUp,
                                            hasTyped = password.isNotEmpty()
                                        )

                                        if (isSignUp) {
                                            OutlinedTextField(
                                                value = confirmPassword,
                                                onValueChange = { confirmPassword = it.take(128); errorMessage = null },
                                                label = { Text("Confirm password") },
                                                singleLine = true,
                                                visualTransformation = if (showConfirmPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                                                trailingIcon = {
                                                    Text(
                                                        text = if (showConfirmPassword) "Hide" else "Show",
                                                        fontFamily = InterFontFamily,
                                                        fontSize = 11.5.sp,
                                                        fontWeight = FontWeight.Medium,
                                                        color = tokens.textSecondary,
                                                        modifier = Modifier
                                                            .clickable { showConfirmPassword = !showConfirmPassword }
                                                            .padding(horizontal = 12.dp, vertical = 6.dp)
                                                    )
                                                },
                                                shape = RoundedCornerShape(14.dp),
                                                colors = authFieldColors(tokens),
                                                modifier = Modifier.fillMaxWidth()
                                            )

                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                                    Text(
                                                        text = "New-device verification",
                                                        fontFamily = InterFontFamily,
                                                        fontSize = 12.5.sp,
                                                        fontWeight = FontWeight.Medium,
                                                        color = tokens.textPrimary
                                                    )
                                                    Text(
                                                        text = "Extra check when signing in on a new device",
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
                                        } else {
                                            Box(
                                                modifier = Modifier.fillMaxWidth(),
                                                contentAlignment = Alignment.CenterEnd
                                            ) {
                                                Text(
                                                    text = "Forgot password?",
                                                    fontFamily = InterFontFamily,
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.Medium,
                                                    color = tokens.accent,
                                                    modifier = Modifier
                                                        .clickable {
                                                            errorMessage = null
                                                            infoMessage = null
                                                            step = AuthStep.FORGOT_PASSWORD
                                                        }
                                                        .padding(vertical = 2.dp)
                                                )
                                            }
                                        }

                                        if (errorMessage != null) {
                                            Text(
                                                text = errorMessage.orEmpty(),
                                                fontFamily = InterFontFamily,
                                                fontSize = 12.sp,
                                                color = Color(0xFFFF6B6B)
                                            )
                                        }

                                        if (infoMessage != null) {
                                            Text(
                                                text = infoMessage.orEmpty(),
                                                fontFamily = InterFontFamily,
                                                fontSize = 12.sp,
                                                color = Color(0xFF66BB6A)
                                            )
                                        }

                                        Button(
                                            onClick = {
                                                if (cooldownSec > 0 || isBusy) return@Button
                                                if (!AuthValidation.isValidEmail(email)) {
                                                    errorMessage = "Please enter a valid email address."
                                                    return@Button
                                                }
                                                if (isSignUp) {
                                                    if (!AuthValidation.isValidUsername(username)) {
                                                        errorMessage = "Username must be 3–24 characters (letters, numbers, ., _, -)."
                                                        return@Button
                                                    }
                                                    if (!AuthValidation.isStrongPassword(password)) {
                                                        errorMessage = "Password needs 10+ characters, 1 uppercase, 1 lowercase & 1 special character."
                                                        return@Button
                                                    }
                                                    if (password != confirmPassword) {
                                                        errorMessage = "Passwords do not match."
                                                        return@Button
                                                    }
                                                } else if (password.isBlank()) {
                                                    errorMessage = "Enter your password."
                                                    return@Button
                                                }
                                                isBusy = true
                                                errorMessage = null
                                                infoMessage = null
                                                onEmailAuthFirebase(
                                                    displayName,
                                                    AuthValidation.normalizeUsername(username),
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
                                                    isSignUp -> "Create Account"
                                                    else -> "Sign In"
                                                },
                                                fontFamily = poppinsFamily,
                                                fontSize = 14.5.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }

                                        TextButton(
                                            onClick = { step = AuthStep.LANDING; errorMessage = null; infoMessage = null },
                                            modifier = Modifier.align(Alignment.CenterHorizontally)
                                        ) {
                                            Text("Back", color = tokens.textSecondary, fontFamily = InterFontFamily)
                                        }
                                    }
                                }
                            }

                            AuthStep.FORGOT_PASSWORD -> {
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
                                            text = "Reset Password",
                                            fontFamily = poppinsFamily,
                                            fontSize = 18.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = tokens.textPrimary
                                        )
                                        Text(
                                            text = "Enter your account email and we'll send you a secure password reset link.",
                                            fontFamily = InterFontFamily,
                                            fontSize = 12.sp,
                                            color = tokens.textSecondary
                                        )

                                        OutlinedTextField(
                                            value = email,
                                            onValueChange = { email = it.take(100); errorMessage = null; infoMessage = null },
                                            label = { Text("Email address") },
                                            singleLine = true,
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                                            shape = RoundedCornerShape(14.dp),
                                            colors = authFieldColors(tokens),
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
                                        if (infoMessage != null) {
                                            Text(
                                                text = infoMessage.orEmpty(),
                                                fontFamily = InterFontFamily,
                                                fontSize = 12.sp,
                                                color = Color(0xFF66BB6A)
                                            )
                                        }

                                        Button(
                                            onClick = {
                                                if (cooldownSec > 0 || isBusy) return@Button
                                                if (!AuthValidation.isValidEmail(email)) {
                                                    errorMessage = "Please enter a valid email address."
                                                    return@Button
                                                }
                                                isBusy = true
                                                errorMessage = null
                                                infoMessage = null
                                                onForgotPassword(email.trim()) { res ->
                                                    isBusy = false
                                                    res.onSuccess { msg ->
                                                        infoMessage = msg
                                                    }.onFailure { err ->
                                                        errorMessage = err.localizedMessage ?: "Couldn't send reset link right now."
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
                                                text = if (isBusy) "Sending..." else "Send Reset Link",
                                                fontFamily = poppinsFamily,
                                                fontSize = 14.5.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }

                                        TextButton(
                                            onClick = {
                                                activeTab = AuthTab.SIGN_IN
                                                step = AuthStep.EMAIL_AUTH
                                                errorMessage = null
                                                infoMessage = null
                                            },
                                            modifier = Modifier.align(Alignment.CenterHorizontally)
                                        ) {
                                            Text("Back to Sign In", color = tokens.textSecondary, fontFamily = InterFontFamily)
                                        }
                                    }
                                }
                            }

                            AuthStep.NEW_DEVICE_OTP -> {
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
                                            text = "Verify This New Device",
                                            fontFamily = poppinsFamily,
                                            fontSize = 18.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = tokens.textPrimary
                                        )
                                        Text(
                                            text = "We sent a 6-digit security code to ${AuthValidation.maskEmail(email).ifBlank { "your email" }}. Enter it below to approve this sign-in.",
                                            fontFamily = InterFontFamily,
                                            fontSize = 12.sp,
                                            color = tokens.textSecondary
                                        )

                                        OutlinedTextField(
                                            value = otpCode,
                                            onValueChange = { raw ->
                                                otpCode = raw.filter { it.isDigit() }.take(6)
                                                errorMessage = null
                                                infoMessage = null
                                            },
                                            label = { Text("6-digit verification code") },
                                            singleLine = true,
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                                            shape = RoundedCornerShape(14.dp),
                                            colors = authFieldColors(tokens),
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
                                        if (infoMessage != null) {
                                            Text(
                                                text = infoMessage.orEmpty(),
                                                fontFamily = InterFontFamily,
                                                fontSize = 12.sp,
                                                color = Color(0xFF66BB6A)
                                            )
                                        }

                                        Button(
                                            onClick = {
                                                if (cooldownSec > 0 || isBusy) return@Button
                                                if (!AuthValidation.isValidOtp6(otpCode)) {
                                                    errorMessage = "Enter all 6 digits from your email."
                                                    return@Button
                                                }
                                                isBusy = true
                                                errorMessage = null
                                                onVerifyNewDeviceOtp(otpCode) { res ->
                                                    isBusy = false
                                                    res.onFailure { err ->
                                                        failedAttempts += 1
                                                        lastAttemptMs = System.currentTimeMillis()
                                                        errorMessage = err.localizedMessage ?: "Incorrect code."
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
                                                text = if (isBusy) "Verifying..." else "Approve Device",
                                                fontFamily = poppinsFamily,
                                                fontSize = 14.5.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            TextButton(
                                                onClick = {
                                                    step = AuthStep.LANDING
                                                    errorMessage = null
                                                    infoMessage = null
                                                }
                                            ) {
                                                Text("Cancel", color = tokens.textSecondary, fontFamily = InterFontFamily)
                                            }
                                            TextButton(
                                                enabled = resendTimerSec == 0 && !isBusy,
                                                onClick = {
                                                    isBusy = true
                                                    onResendNewDeviceOtp { res ->
                                                        isBusy = false
                                                        res.onSuccess {
                                                            resendTimerSec = 30
                                                            infoMessage = "New code sent. Check Inbox & Spam."
                                                        }.onFailure { err ->
                                                            errorMessage = err.localizedMessage ?: "Couldn't resend right now."
                                                        }
                                                    }
                                                }
                                            ) {
                                                Text(
                                                    text = if (resendTimerSec > 0) "Resend in ${resendTimerSec}s" else "Resend code",
                                                    color = if (resendTimerSec == 0) tokens.accent else tokens.textMuted,
                                                    fontFamily = InterFontFamily
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            AuthStep.CHOOSE_USERNAME -> {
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
                                            text = "Choose Your Username",
                                            fontFamily = poppinsFamily,
                                            fontSize = 18.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = tokens.textPrimary
                                        )
                                        Text(
                                            text = "Only your username is shown on your profile. Your real name stays private for account verification.",
                                            fontFamily = InterFontFamily,
                                            fontSize = 12.sp,
                                            color = tokens.textSecondary
                                        )

                                        OutlinedTextField(
                                            value = username,
                                            onValueChange = {
                                                username = it.replace(" ", "").take(AuthValidation.USERNAME_MAX_LENGTH)
                                                errorMessage = null
                                            },
                                            label = { Text("Username") },
                                            prefix = { Text("@", color = tokens.textSecondary) },
                                            supportingText = {
                                                Text(
                                                    text = "3–24 chars: letters, numbers, '.', '_' or '-'",
                                                    fontFamily = InterFontFamily,
                                                    fontSize = 10.5.sp,
                                                    color = tokens.textMuted
                                                )
                                            },
                                            singleLine = true,
                                            shape = RoundedCornerShape(14.dp),
                                            colors = authFieldColors(tokens),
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

                                        Button(
                                            onClick = {
                                                if (isBusy) return@Button
                                                if (!AuthValidation.isValidUsername(username)) {
                                                    errorMessage = "Enter a valid username (3–24 letters, numbers, ., _, -)."
                                                    return@Button
                                                }
                                                isBusy = true
                                                errorMessage = null
                                                onSaveUsername(AuthValidation.normalizeUsername(username)) { res ->
                                                    isBusy = false
                                                    res.onFailure { err ->
                                                        errorMessage = err.localizedMessage ?: "Couldn't save username."
                                                    }
                                                }
                                            },
                                            enabled = !isBusy,
                                            shape = RoundedCornerShape(14.dp),
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = tokens.accent,
                                                contentColor = Color.Black
                                            ),
                                            modifier = Modifier.fillMaxWidth().height(50.dp)
                                        ) {
                                            Text(
                                                text = if (isBusy) "Saving..." else "Save & Continue",
                                                fontFamily = poppinsFamily,
                                                fontSize = 14.5.sp,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }

                                        TextButton(
                                            enabled = !isBusy,
                                            onClick = {
                                                errorMessage = null
                                                onSkipUsernameSetup()
                                            },
                                            modifier = Modifier.align(Alignment.CenterHorizontally)
                                        ) {
                                            Text("Skip for now", color = tokens.textSecondary, fontFamily = InterFontFamily)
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
private fun authFieldColors(tokens: com.example.ecodot.ui.theme.EcoDotThemeTokens) =
    OutlinedTextFieldDefaults.colors(
        focusedBorderColor = tokens.accent,
        unfocusedBorderColor = tokens.borderSubtle,
        focusedTextColor = tokens.textPrimary,
        unfocusedTextColor = tokens.textPrimary,
        focusedLabelColor = tokens.accent,
        unfocusedLabelColor = tokens.textSecondary
    )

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
private fun PasswordRequirementsReminder(
    status: com.example.ecodot.domain.model.PasswordRuleStatus,
    isSignUp: Boolean,
    hasTyped: Boolean
) {
    val tokens = LocalEcoDotThemeTokens.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 2.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(
            text = if (isSignUp) "Password requirements:" else "Password reminder:",
            fontFamily = InterFontFamily,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = tokens.textSecondary
        )
        PasswordRuleLine("At least 10 characters long", status.hasMinLength, hasTyped)
        PasswordRuleLine("At least 1 uppercase letter (A–Z)", status.hasUppercase, hasTyped)
        PasswordRuleLine("At least 1 lowercase letter (a–z)", status.hasLowercase, hasTyped)
        PasswordRuleLine("At least 1 unique/special character (!@#\$…)", status.hasSpecialChar, hasTyped)
    }
}

@Composable
private fun PasswordRuleLine(
    label: String,
    passed: Boolean,
    hasTyped: Boolean
) {
    val tokens = LocalEcoDotThemeTokens.current
    val color = when {
        passed -> Color(0xFF66BB6A)
        hasTyped -> Color(0xFFFFB74D)
        else -> tokens.textMuted
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(modifier = Modifier.width(7.dp))
        Text(
            text = if (passed) "✓ $label" else label,
            fontFamily = InterFontFamily,
            fontSize = 10.8.sp,
            color = color
        )
    }
}

@Composable
private fun PrivacyAndProtectionFooter() {
    val tokens = LocalEcoDotThemeTokens.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "PRIVACY & SECURITY",
            fontFamily = InterFontFamily,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.3.sp,
            color = tokens.textMuted
        )
        PrivacyBullet("Encrypted sign-in", "HTTPS-only traffic with strict account isolation.")
        PrivacyBullet("Username-only profile", "Your real name stays private for verification and is never shown.")
        PrivacyBullet("Protected sessions", "Auth preferences are excluded from unencrypted device backups.")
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
