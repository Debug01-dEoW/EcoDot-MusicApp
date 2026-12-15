package com.example.ecodot.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.ecodot.R
import com.example.ecodot.data.local.prefs.UserPreferencesManager
import com.example.ecodot.ui.theme.Favorite
import com.example.ecodot.ui.theme.InterFontFamily
import com.example.ecodot.ui.theme.SimpIcons
import com.example.ecodot.util.SupportTipTier
import com.example.ecodot.util.SupportUpiConfig
import kotlinx.coroutines.delay

private val SupportChampagneGold = Color(0xFFF5C451)
private val SupportChampagneGoldDeep = Color(0xFFE3A833)
private val SupportCardTop = Color(0xFF15161D)
private val SupportCardBottom = Color(0xFF0A0B0F)
private val SupportObsidianInk = Color(0xFF090A0E)

/**
 * In-app FamPay UPI tip dialog matching the obsidian-and-gold DeveloperReviewDialog style.
 * Offers: Buy me Chai ₹13, Buy me Coffee ₹29, Buy me Latte ₹49, and Buy me Lunch ₹99.
 */
@Composable
fun DeveloperSupportDialog(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val tiers = remember { SupportUpiConfig.tipTiers }
    var selectedTier by remember { mutableStateOf(tiers.firstOrNull { it.id == "coffee" } ?: tiers.first()) }
    var avatarFailed by remember { mutableStateOf(false) }
    var copiedJustNow by remember { mutableStateOf(false) }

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

            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 14.dp, end = 14.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.06f))
                    .border(0.8.dp, Color.White.copy(alpha = 0.14f), RoundedCornerShape(50))
                    .clickable {
                        runCatching {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse(SupportUpiConfig.GITHUB_SUPPORT_PAGE_URL))
                            )
                        }
                    }
                    .padding(horizontal = 10.dp, vertical = 5.dp)
            ) {
                Text(
                    text = "Web ↗",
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
                    .padding(horizontal = 22.dp, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(76.dp)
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
                            .size(68.dp)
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

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = "Support Deep",
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 18.sp,
                    letterSpacing = (-0.3).sp,
                    color = Color(0xFFF6F7FA),
                    maxLines = 1
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Keep EcoDot free & updated",
                    fontFamily = InterFontFamily,
                    fontSize = 12.5.sp,
                    color = Color.White.copy(alpha = 0.64f),
                    textAlign = TextAlign.Center,
                    maxLines = 1
                )

                Spacer(modifier = Modifier.height(16.dp))
                HorizontalDivider(thickness = 0.7.dp, color = Color.White.copy(alpha = 0.08f))
                Spacer(modifier = Modifier.height(14.dp))

                // 2x2 grid for exact 4 tiers: ₹13 Chai, ₹29 Coffee, ₹49 Latte, ₹99 Lunch
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    tiers.chunked(2).forEach { rowTiers ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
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

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White.copy(alpha = 0.04f))
                        .border(0.8.dp, Color.White.copy(alpha = 0.09f), RoundedCornerShape(14.dp))
                        .clickable { copyUpiId() }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "FamPay UPI",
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

                Spacer(modifier = Modifier.height(16.dp))

                Button(
                    onClick = {
                        val upiUri = Uri.parse(SupportUpiConfig.buildUpiPaymentUri(selectedTier))
                        val upiIntent = Intent(Intent.ACTION_VIEW, upiUri)
                        val launched = runCatching {
                            context.startActivity(
                                Intent.createChooser(upiIntent, "${selectedTier.title} · ₹${selectedTier.amountInr}")
                            )
                        }.isSuccess
                        if (!launched) {
                            copyUpiId("No UPI app available — copied ${SupportUpiConfig.UPI_ID}")
                        }
                    },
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
                                text = "${selectedTier.title} · ₹${selectedTier.amountInr}",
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

                Spacer(modifier = Modifier.height(6.dp))

                TextButton(
                    onClick = onDismiss,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(38.dp)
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
            .padding(horizontal = 12.dp, vertical = 10.dp),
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
