package com.example.ecodot.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.graphics.drawable.toBitmap
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.ecodot.R
import com.example.ecodot.data.local.prefs.UserPreferencesManager
import com.example.ecodot.ui.theme.Favorite
import com.example.ecodot.ui.theme.InterFontFamily
import com.example.ecodot.ui.theme.SimpIcons
import com.example.ecodot.util.QrMatrix
import com.example.ecodot.util.SupportTipTier
import com.example.ecodot.util.SupportUpiConfig
import kotlinx.coroutines.delay

private val SupportChampagneGold = Color(0xFFF5C451)
private val SupportChampagneGoldDeep = Color(0xFFE3A833)
private val SupportCardTop = Color(0xFF15161D)
private val SupportCardBottom = Color(0xFF0A0B0F)
private val SupportObsidianInk = Color(0xFF090A0E)

private data class InstalledUpiApp(
    val packageName: String,
    val label: String,
    val icon: ImageBitmap
)

private fun queryInstalledUpiApps(context: Context, sampleUri: Uri): List<InstalledUpiApp> {
    return runCatching {
        val pm = context.packageManager
        val intent = Intent(Intent.ACTION_VIEW, sampleUri)
        val matches = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
        }
        matches
            .mapNotNull { info ->
                val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                val rawLabel = info.loadLabel(pm)?.toString()?.trim().orEmpty().ifBlank { pkg }
                val shortLabel = when {
                    rawLabel.contains("Google Pay", ignoreCase = true) -> "GPay"
                    rawLabel.contains("PhonePe", ignoreCase = true) -> "PhonePe"
                    rawLabel.contains("Paytm", ignoreCase = true) -> "Paytm"
                    rawLabel.contains("Fam", ignoreCase = true) -> "FamApp"
                    rawLabel.contains("BHIM", ignoreCase = true) -> "BHIM"
                    rawLabel.contains("Amazon", ignoreCase = true) -> "Amazon"
                    else -> rawLabel.substringBefore(' ').take(10)
                }
                val bmp = info.loadIcon(pm).toBitmap(width = 72, height = 72).asImageBitmap()
                InstalledUpiApp(packageName = pkg, label = shortLabel, icon = bmp)
            }
            .distinctBy { it.packageName }
            .take(6)
    }.getOrDefault(emptyList())
}

/**
 * In-app Buy me Chai / UPI payment sheet that pays directly via installed phone UPI apps
 * or displays an offline scannable UPI QR code — zero browser or external website required.
 */
@Composable
fun DeveloperSupportDialog(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val tiers = remember { SupportUpiConfig.tipTiers }
    var selectedTier by remember { mutableStateOf(tiers.first()) }
    var showQrMode by remember { mutableStateOf(false) }
    var avatarFailed by remember { mutableStateOf(false) }
    var copiedJustNow by remember { mutableStateOf(false) }

    val installedUpiApps = remember(context) {
        queryInstalledUpiApps(
            context = context,
            sampleUri = Uri.parse(SupportUpiConfig.buildUpiPaymentUri(tiers.first()))
        )
    }
    val upiUriString = remember(selectedTier) { SupportUpiConfig.buildUpiPaymentUri(selectedTier) }
    val qrMatrix = remember(upiUriString) { SupportUpiConfig.generateQrMatrix(upiUriString) }

    LaunchedEffect(copiedJustNow) {
        if (copiedJustNow) {
            delay(2000L)
            copiedJustNow = false
        }
    }

    fun copyUpiId(feedbackMessage: String = "Copied UPI ID: ${SupportUpiConfig.UPI_ID}") {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(ClipData.newPlainText("EcoDot FamPay UPI", SupportUpiConfig.UPI_ID))
        copiedJustNow = true
        Toast.makeText(context, feedbackMessage, Toast.LENGTH_SHORT).show()
    }

    fun launchUpiPayment(targetPackage: String? = null) {
        val uri = Uri.parse(upiUriString)
        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
            if (!targetPackage.isNullOrBlank()) {
                setPackage(targetPackage)
            }
        }
        val launched = runCatching {
            if (targetPackage.isNullOrBlank()) {
                context.startActivity(
                    Intent.createChooser(intent, "${selectedTier.title} · ₹${selectedTier.amountInr}")
                )
            } else {
                context.startActivity(intent)
            }
        }.isSuccess
        if (!launched) {
            copyUpiId("No UPI app handled link — copied ${SupportUpiConfig.UPI_ID}")
            showQrMode = true
        }
    }

    val cardShape = RoundedCornerShape(28.dp)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            dismissOnBackPress = true,
            dismissOnClickOutside = true,
            usePlatformDefaultWidth = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 22.dp)
                .widthIn(max = 380.dp)
                .clip(cardShape)
                .background(Brush.verticalGradient(listOf(SupportCardTop, SupportCardBottom)))
                .border(
                    width = 0.9.dp,
                    brush = Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = 0.22f),
                            SupportChampagneGold.copy(alpha = 0.24f),
                            Color.White.copy(alpha = 0.06f)
                        )
                    ),
                    shape = cardShape
                )
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp)
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                SupportChampagneGold.copy(alpha = 0.11f),
                                Color.Transparent
                            )
                        )
                    )
            )

            // Offline QR / UPI Apps mode toggle pill (never opens any website)
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 14.dp, end = 14.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.06f))
                    .border(0.8.dp, SupportChampagneGold.copy(alpha = 0.36f), RoundedCornerShape(50))
                    .clickable { showQrMode = !showQrMode }
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Text(
                    text = if (showQrMode) "UPI Apps" else "Show QR",
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 11.sp,
                    color = SupportChampagneGold,
                    maxLines = 1
                )
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                listOf(
                                    SupportChampagneGold.copy(alpha = 0.24f),
                                    Color.Transparent
                                )
                            )
                        )
                ) {
                    Box(
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .background(SupportCardBottom)
                            .border(
                                width = 1.6.dp,
                                brush = Brush.linearGradient(
                                    listOf(
                                        SupportChampagneGold,
                                        Color.White.copy(alpha = 0.70f)
                                    )
                                ),
                                shape = CircleShape
                            )
                    ) {
                        if (!avatarFailed) {
                            AsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data("https://github.com/${UserPreferencesManager.DEFAULT_GITHUB_OWNER}.png?size=320")
                                    .crossfade(true)
                                    .build(),
                                contentDescription = SupportUpiConfig.PAYEE_NAME,
                                contentScale = ContentScale.Crop,
                                error = painterResource(id = R.drawable.ic_logo_preview_prism),
                                placeholder = painterResource(id = R.drawable.ic_logo_preview_prism),
                                onError = { avatarFailed = true },
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            AsyncImage(
                                model = R.drawable.ic_logo_preview_prism,
                                contentDescription = "EcoDot",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "Buy me Chai",
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 18.sp,
                    letterSpacing = (-0.3).sp,
                    color = Color(0xFFF6F7FA),
                    maxLines = 1
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Pay directly via your phone UPI",
                    fontFamily = InterFontFamily,
                    fontSize = 12.sp,
                    color = Color.White.copy(alpha = 0.64f),
                    textAlign = TextAlign.Center,
                    maxLines = 1
                )

                Spacer(modifier = Modifier.height(14.dp))
                HorizontalDivider(thickness = 0.7.dp, color = Color.White.copy(alpha = 0.08f))
                Spacer(modifier = Modifier.height(14.dp))

                // 2x2 grid for exact 4 tiers: ₹13 Chai, ₹29 Coffee, ₹49 Latte, ₹99 Lunch
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    tiers.chunked(2).forEach { rowTiers ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            rowTiers.forEach { tier ->
                                SupportTierOptionCard(
                                    tier = tier,
                                    selected = tier.id == selectedTier.id,
                                    onClick = { selectedTier = tier },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                if (showQrMode && qrMatrix != null) {
                    OfflineUpiQrCard(
                        matrix = qrMatrix,
                        tier = selectedTier
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                } else if (installedUpiApps.isNotEmpty()) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.Start
                    ) {
                        Text(
                            text = "Tap an app to pay ₹${selectedTier.amountInr}",
                            fontFamily = InterFontFamily,
                            fontSize = 11.sp,
                            color = Color.White.copy(alpha = 0.56f),
                            modifier = Modifier.padding(bottom = 6.dp)
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            installedUpiApps.forEach { app ->
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Color.White.copy(alpha = 0.045f))
                                        .border(0.8.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(14.dp))
                                        .clickable { launchUpiPayment(app.packageName) }
                                        .padding(horizontal = 11.dp, vertical = 8.dp)
                                ) {
                                    Image(
                                        bitmap = app.icon,
                                        contentDescription = app.label,
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = app.label,
                                        fontFamily = InterFontFamily,
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 10.5.sp,
                                        color = Color.White.copy(alpha = 0.88f),
                                        maxLines = 1
                                    )
                                }
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                }

                // FamPay UPI copy pill
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White.copy(alpha = 0.04f))
                        .border(0.8.dp, Color.White.copy(alpha = 0.09f), RoundedCornerShape(14.dp))
                        .clickable { copyUpiId() }
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "FamPay UPI ID",
                            fontFamily = InterFontFamily,
                            fontSize = 10.5.sp,
                            color = Color.White.copy(alpha = 0.52f),
                            maxLines = 1
                        )
                        Text(
                            text = SupportUpiConfig.UPI_ID,
                            fontFamily = InterFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 13.sp,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(
                                if (copiedJustNow) SupportChampagneGold.copy(alpha = 0.22f)
                                else Color.White.copy(alpha = 0.08f)
                            )
                            .border(
                                width = 0.8.dp,
                                color = if (copiedJustNow) SupportChampagneGold.copy(alpha = 0.65f)
                                else Color.White.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(50)
                            )
                            .padding(horizontal = 10.dp, vertical = 5.dp)
                    ) {
                        Text(
                            text = if (copiedJustNow) "Copied ✓" else "Copy",
                            fontFamily = InterFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 11.sp,
                            color = if (copiedJustNow) SupportChampagneGold else Color.White,
                            maxLines = 1
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Button(
                    onClick = { launchUpiPayment() },
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(0.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.Transparent,
                        contentColor = SupportObsidianInk
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .fillMaxSize()
                            .background(
                                Brush.horizontalGradient(
                                    listOf(SupportChampagneGold, SupportChampagneGoldDeep)
                                )
                            )
                            .padding(horizontal = 16.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = SimpIcons.Favorite,
                                contentDescription = null,
                                tint = SupportObsidianInk,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Pay ₹${selectedTier.amountInr} via UPI App",
                                fontFamily = InterFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp,
                                letterSpacing = (-0.1).sp,
                                color = SupportObsidianInk,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                TextButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(36.dp)
                ) {
                    Text(
                        text = "Close",
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 13.sp,
                        color = Color.White.copy(alpha = 0.56f),
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun OfflineUpiQrCard(
    matrix: QrMatrix,
    tier: SupportTipTier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(Color.White.copy(alpha = 0.04f))
            .border(0.8.dp, Color.White.copy(alpha = 0.09f), RoundedCornerShape(18.dp))
            .padding(vertical = 12.dp, horizontal = 14.dp)
    ) {
        Box(
            modifier = Modifier
                .size(152.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(Color.White)
                .padding(10.dp)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cellSize = size.width / matrix.size.toFloat()
                for (y in 0 until matrix.size) {
                    for (x in 0 until matrix.size) {
                        if (matrix.isDark(x, y)) {
                            drawRect(
                                color = Color.Black,
                                topLeft = Offset(x * cellSize, y * cellSize),
                                size = Size(cellSize + 0.4f, cellSize + 0.4f)
                            )
                        }
                    }
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Scan in any UPI app · ${tier.title} ₹${tier.amountInr}",
            fontFamily = InterFontFamily,
            fontSize = 11.sp,
            color = Color.White.copy(alpha = 0.66f),
            textAlign = TextAlign.Center,
            maxLines = 1
        )
    }
}

@Composable
private fun SupportTierOptionCard(
    tier: SupportTipTier,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val bgColor by animateColorAsState(
        targetValue = if (selected) SupportChampagneGold.copy(alpha = 0.14f) else Color.White.copy(alpha = 0.04f),
        label = "supportTierBg_${tier.id}"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) SupportChampagneGold.copy(alpha = 0.78f) else Color.White.copy(alpha = 0.09f),
        label = "supportTierBorder_${tier.id}"
    )

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(bgColor)
            .border(if (selected) 1.3.dp else 0.8.dp, borderColor, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        horizontalAlignment = Alignment.Start
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = tier.emoji,
                fontSize = 16.sp
            )
            Text(
                text = "₹${tier.amountInr}",
                fontFamily = InterFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 14.5.sp,
                color = if (selected) SupportChampagneGold else Color.White,
                maxLines = 1
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = tier.title,
            fontFamily = InterFontFamily,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            fontSize = 12.sp,
            color = Color.White.copy(alpha = if (selected) 0.96f else 0.76f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
