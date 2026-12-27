package com.example.ecodot.ui.screens

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import com.example.ecodot.data.remote.ChartCountry
import com.example.ecodot.data.remote.ChartCountryCatalog
import com.example.ecodot.domain.model.AdvancedUserProfile
import com.example.ecodot.domain.model.AuthValidation
import com.example.ecodot.ui.components.AdaptiveCenteredBox
import com.example.ecodot.ui.components.LocalBottomContentPadding
import com.example.ecodot.ui.theme.ArrowBackIos
import com.example.ecodot.ui.theme.ChevronRight
import com.example.ecodot.ui.theme.EcoDotAmbientBackdrop
import com.example.ecodot.ui.theme.InterFontFamily
import com.example.ecodot.ui.theme.LocalEcoDotThemeTokens
import com.example.ecodot.ui.theme.Lock
import com.example.ecodot.ui.theme.Search
import com.example.ecodot.ui.theme.SimpIcons
import com.example.ecodot.ui.theme.poppinsFamily
import com.example.ecodot.ui.viewmodel.MusicViewModel

/**
 * Private Advanced Profile page (reached by scrolling down in Profile).
 * Stores First Name, Last Name, Actual Country, City, and Pincode privately —
 * never shown on the public Profile header or to friends/Jam participants,
 * and completely independent of the Home content preference country.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdvancedProfileScreen(
    viewModel: MusicViewModel,
    navController: NavController,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val tokens = LocalEcoDotThemeTokens.current
    val bottomPad = LocalBottomContentPadding.current
    val authSession by viewModel.authSessionState.collectAsState()
    val savedProfile by viewModel.advancedUserProfile.collectAsState()

    var firstName by remember(savedProfile.firstName) { mutableStateOf(savedProfile.firstName) }
    var lastName by remember(savedProfile.lastName) { mutableStateOf(savedProfile.lastName) }
    var country by remember(savedProfile.country) { mutableStateOf(savedProfile.country) }
    var countryCode by remember(savedProfile.countryCode) { mutableStateOf(savedProfile.countryCode) }
    var city by remember(savedProfile.city) { mutableStateOf(savedProfile.city) }
    var pincode by remember(savedProfile.pincode) { mutableStateOf(savedProfile.pincode) }
    var showCountrySheet by remember { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        viewModel.loadAdvancedProfile()
    }

    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedBorderColor = tokens.accent,
        unfocusedBorderColor = tokens.borderSubtle,
        focusedTextColor = tokens.textPrimary,
        unfocusedTextColor = tokens.textPrimary,
        focusedLabelColor = tokens.accent,
        unfocusedLabelColor = tokens.textSecondary
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(tokens.background)
    ) {
        EcoDotAmbientBackdrop(
            isPlaying = tokens.isPlaying,
            drawBaseBackground = false,
            modifier = Modifier.fillMaxSize()
        )
        AdaptiveCenteredBox(
            maxWidth = 680.dp,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .displayCutoutPadding()
                .imePadding()
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(
                            imageVector = SimpIcons.ArrowBackIos,
                            contentDescription = "Back",
                            tint = tokens.textPrimary,
                            modifier = Modifier.size(19.dp)
                        )
                    }
                    Text(
                        text = "Advanced Profile",
                        fontFamily = poppinsFamily,
                        fontSize = 18.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = tokens.textPrimary
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp)
                        .padding(top = 8.dp, bottom = bottomPad + 24.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Privacy reassurance
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = tokens.surfaceElevated,
                        border = BorderStroke(0.7.dp, tokens.borderSubtle),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(tokens.accent.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = SimpIcons.Lock,
                                    contentDescription = null,
                                    tint = tokens.accent,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Private account details",
                                    fontFamily = poppinsFamily,
                                    fontSize = 13.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = tokens.textPrimary
                                )
                                Text(
                                    text = "Never shown on your Profile, friends list, or Jam rooms. Separate from your Home content region.",
                                    fontFamily = InterFontFamily,
                                    fontSize = 11.5.sp,
                                    color = tokens.textSecondary,
                                    lineHeight = 16.sp
                                )
                            }
                        }
                    }

                    if (!authSession.mode.isGoogleAccount) {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = tokens.surfaceElevated,
                            border = BorderStroke(0.75.dp, tokens.accent.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "Sign in required",
                                    fontFamily = poppinsFamily,
                                    fontSize = 14.5.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = tokens.textPrimary
                                )
                                Text(
                                    text = "Guest accounts cannot store private profile details. Sign in with Google or verified email to save.",
                                    fontFamily = InterFontFamily,
                                    fontSize = 12.sp,
                                    color = tokens.textSecondary
                                )
                                Button(
                                    onClick = { viewModel.openAuthGate() },
                                    colors = ButtonDefaults.buttonColors(containerColor = tokens.accent),
                                    shape = CircleShape
                                ) {
                                    Text("Sign in", color = Color.Black, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    } else {
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = tokens.surfaceElevated,
                            border = BorderStroke(0.7.dp, tokens.borderSubtle),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = "PERSONAL DETAILS",
                                    fontFamily = InterFontFamily,
                                    fontSize = 10.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.3.sp,
                                    color = tokens.textMuted
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    OutlinedTextField(
                                        value = firstName,
                                        onValueChange = { firstName = it.take(50); errorMessage = null },
                                        label = { Text("First name") },
                                        singleLine = true,
                                        shape = RoundedCornerShape(14.dp),
                                        colors = fieldColors,
                                        modifier = Modifier.weight(1f)
                                    )
                                    OutlinedTextField(
                                        value = lastName,
                                        onValueChange = { lastName = it.take(50); errorMessage = null },
                                        label = { Text("Last name") },
                                        singleLine = true,
                                        shape = RoundedCornerShape(14.dp),
                                        colors = fieldColors,
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                // Actual Country Selector
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = tokens.surface,
                                    border = BorderStroke(0.75.dp, tokens.borderSubtle),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { showCountrySheet = true }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 15.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = "Actual Country",
                                                fontFamily = InterFontFamily,
                                                fontSize = 11.sp,
                                                color = tokens.textMuted
                                            )
                                            Spacer(modifier = Modifier.height(2.dp))
                                            val flag = if (countryCode.length == 2) ChartCountry.flagForGlCode(countryCode) + " " else ""
                                            Text(
                                                text = if (country.isNotBlank()) "$flag$country" else "Select your country",
                                                fontFamily = poppinsFamily,
                                                fontSize = 14.sp,
                                                color = if (country.isNotBlank()) tokens.textPrimary else tokens.textSecondary
                                            )
                                        }
                                        Icon(
                                            imageVector = SimpIcons.ChevronRight,
                                            contentDescription = null,
                                            tint = tokens.textMuted,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }

                                OutlinedTextField(
                                    value = city,
                                    onValueChange = { city = it.take(60); errorMessage = null },
                                    label = { Text("City") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    colors = fieldColors,
                                    modifier = Modifier.fillMaxWidth()
                                )

                                OutlinedTextField(
                                    value = pincode,
                                    onValueChange = { pincode = it.take(16); errorMessage = null },
                                    label = { Text("Pincode / Postal code") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                                    shape = RoundedCornerShape(14.dp),
                                    colors = fieldColors,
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
                                    enabled = !isSaving,
                                    onClick = {
                                        if (!AuthValidation.isValidPincode(pincode)) {
                                            errorMessage = "Pincode may only include letters, numbers, spaces, or dashes."
                                            return@Button
                                        }
                                        isSaving = true
                                        errorMessage = null
                                        viewModel.saveAdvancedProfile(
                                            AdvancedUserProfile(
                                                firstName = firstName.trim(),
                                                lastName = lastName.trim(),
                                                country = country.trim(),
                                                countryCode = countryCode.trim().uppercase(),
                                                city = city.trim(),
                                                pincode = pincode.trim()
                                            )
                                        ) { res ->
                                            isSaving = false
                                            res.onSuccess {
                                                Toast.makeText(context, "Advanced profile saved privately", Toast.LENGTH_SHORT).show()
                                            }.onFailure { err ->
                                                errorMessage = err.localizedMessage ?: "Couldn't save right now."
                                            }
                                        }
                                    },
                                    shape = CircleShape,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = tokens.accent,
                                        contentColor = tokens.onAccent
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(48.dp)
                                ) {
                                    if (isSaving) {
                                        CircularProgressIndicator(
                                            color = tokens.onAccent,
                                            strokeWidth = 2.dp,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    } else {
                                        Text(
                                            text = "Save Details",
                                            fontFamily = poppinsFamily,
                                            fontSize = 14.5.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (showCountrySheet) {
            var search by remember { mutableStateOf("") }
            val filtered = remember(search) {
                val realCountries = ChartCountryCatalog.countries.filter { it.glCode != "ZZ" }
                if (search.isBlank()) realCountries
                else realCountries.filter {
                    it.name.contains(search.trim(), ignoreCase = true) ||
                        it.glCode.equals(search.trim(), ignoreCase = true)
                }
            }
            ModalBottomSheet(
                onDismissRequest = { showCountrySheet = false },
                sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                containerColor = tokens.surfaceElevated
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 520.dp)
                        .padding(horizontal = 18.dp)
                        .padding(bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Select actual country",
                        fontFamily = poppinsFamily,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = tokens.textPrimary
                    )
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        placeholder = { Text("Search country...") },
                        leadingIcon = { Icon(SimpIcons.Search, contentDescription = null, tint = tokens.textMuted) },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth()
                    )
                    LazyColumn(modifier = Modifier.weight(1f, fill = false)) {
                        items(filtered, key = { it.glCode }) { entry ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .clickable {
                                        country = entry.name
                                        countryCode = entry.glCode
                                        showCountrySheet = false
                                    }
                                    .padding(horizontal = 12.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(entry.flagEmoji, fontSize = 18.sp)
                                Text(
                                    text = entry.name,
                                    fontFamily = InterFontFamily,
                                    fontSize = 14.5.sp,
                                    color = tokens.textPrimary,
                                    fontWeight = if (entry.name == country) FontWeight.SemiBold else FontWeight.Normal
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
