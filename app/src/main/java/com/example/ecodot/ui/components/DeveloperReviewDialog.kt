package com.example.ecodot.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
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
import com.example.ecodot.data.remote.EcoDotHttp
import com.example.ecodot.ui.theme.InterFontFamily
import com.example.ecodot.ui.theme.SimpIcons
import com.example.ecodot.ui.theme.Star
import com.example.ecodot.ui.theme.StarBorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject

private val ChampagneGold = Color(0xFFF5C451)
private val ChampagneGoldDeep = Color(0xFFE3A833)
private val CardSurfaceTop = Color(0xFF15161D)
private val CardSurfaceBottom = Color(0xFF0A0B0F)
private val ObsidianInk = Color(0xFF090A0E)

private const val DEFAULT_DEV_BIO =
    "Indie Android developer building EcoDot — crafted cleanly for pure, ad-free music."

@Immutable
private data class GitHubDevProfileSummary(
    val displayName: String = "Deep",
    val handle: String = UserPreferencesManager.DEFAULT_GITHUB_OWNER,
    val avatarUrl: String = "https://github.com/${UserPreferencesManager.DEFAULT_GITHUB_OWNER}.png?size=320",
    val shortBio: String = DEFAULT_DEV_BIO
)

/**
 * Minimal, luxury obsidian-and-gold developer profile & 5-star review card.
 * Displays the developer portrait, handle, concise bio, interactive 5-star selector,
 * single-line GitHub CTA, and 1-day "Later" deferral.
 */
@Composable
fun DeveloperReviewDialog(
    initialStars: Int = 5,
    onOpenGitHubProfile: () -> Unit,
    onOpenSupport: (() -> Unit)? = null,
    onSubmitRating: (Int) -> Unit,
    onLater: () -> Unit
) {
    val context = LocalContext.current
    var selectedStars by remember { mutableIntStateOf(initialStars.coerceIn(0, 5)) }
    var avatarFailed by remember { mutableStateOf(false) }
    var devProfile by remember { mutableStateOf(GitHubDevProfileSummary()) }

    // Non-blocking refresh of GitHub name, avatar, and short bio if set
    LaunchedEffect(Unit) {
        val fetched = withContext(Dispatchers.IO) {
            runCatching {
                val client = EcoDotHttp.getApiClient(context.applicationContext)
                var name = "Deep"
                var handle = UserPreferencesManager.DEFAULT_GITHUB_OWNER
                var avatar = "https://github.com/${UserPreferencesManager.DEFAULT_GITHUB_OWNER}.png?size=320"
                var bio = DEFAULT_DEV_BIO

                val userReq = Request.Builder()
                    .url("https://api.github.com/users/${UserPreferencesManager.DEFAULT_GITHUB_OWNER}")
                    .header("Accept", "application/vnd.github+json")
                    .header("User-Agent", "EcoDot-Android")
                    .build()
                client.newCall(userReq).execute().use { res ->
                    if (res.isSuccessful) {
                        val json = JSONObject(res.body?.string().orEmpty())
                        name = json.optString("name").takeIf { it.isNotBlank() } ?: name
                        handle = json.optString("login").takeIf { it.isNotBlank() } ?: handle
                        avatar = json.optString("avatar_url").takeIf { it.isNotBlank() } ?: avatar
                        bio = json.optString("bio")
                            .trim()
                            .takeIf { it.isNotBlank() && it != "null" }
                            ?: bio
                    }
                }

                GitHubDevProfileSummary(
                    displayName = name,
                    handle = handle,
                    avatarUrl = avatar,
                    shortBio = bio
                )
            }.getOrNull()
        }
        if (fetched != null) {
            devProfile = fetched
        }
    }

    val ratingCaption = when (selectedStars) {
        1 -> "1 / 5 · Noted!"
        2 -> "2 / 5 · Will improve"
        3 -> "3 / 5 · Pretty solid"
        4 -> "4 / 5 · Love it!"
        5 -> "5 / 5 · Pure vibe ★"
        else -> "Tap a star to rate"
    }

    val cardShape = RoundedCornerShape(28.dp)

    Dialog(
        onDismissRequest = onLater,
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
                .background(
                    Brush.verticalGradient(
                        listOf(CardSurfaceTop, CardSurfaceBottom)
                    )
                )
                .border(
                    width = 0.9.dp,
                    brush = Brush.verticalGradient(
                        listOf(
                            Color.White.copy(alpha = 0.22f),
                            ChampagneGold.copy(alpha = 0.24f),
                            Color.White.copy(alpha = 0.06f)
                        )
                    ),
                    shape = cardShape
                )
        ) {
            // Soft warm ambient glow behind profile photo
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(140.dp)
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                ChampagneGold.copy(alpha = 0.11f),
                                Color.Transparent
                            )
                        )
                    )
            )

            if (onOpenSupport != null) {
                Box(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(top = 14.dp, end = 14.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color.White.copy(alpha = 0.06f))
                        .border(0.8.dp, ChampagneGold.copy(alpha = 0.36f), RoundedCornerShape(50))
                        .clickable { onOpenSupport() }
                        .padding(horizontal = 10.dp, vertical = 5.dp)
                ) {
                    Text(
                        text = "☕ Support",
                        fontFamily = InterFontFamily,
                        fontWeight = FontWeight.Medium,
                        fontSize = 11.sp,
                        color = ChampagneGold,
                        maxLines = 1
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp, vertical = 24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // ── Profile Photo ──────────────────────────────────────────────
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(84.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                listOf(
                                    ChampagneGold.copy(alpha = 0.24f),
                                    Color.Transparent
                                )
                            )
                        )
                        .clickable { onOpenGitHubProfile() }
                ) {
                    Box(
                        modifier = Modifier
                            .size(76.dp)
                            .clip(CircleShape)
                            .background(CardSurfaceBottom)
                            .border(
                                width = 1.6.dp,
                                brush = Brush.linearGradient(
                                    listOf(
                                        ChampagneGold,
                                        Color.White.copy(alpha = 0.70f)
                                    )
                                ),
                                shape = CircleShape
                            )
                    ) {
                        if (!avatarFailed) {
                            AsyncImage(
                                model = ImageRequest.Builder(context)
                                    .data(devProfile.avatarUrl)
                                    .crossfade(true)
                                    .build(),
                                contentDescription = devProfile.displayName,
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

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = devProfile.displayName,
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 18.5.sp,
                    letterSpacing = (-0.3).sp,
                    color = Color(0xFFF6F7FA),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.height(2.dp))

                Text(
                    text = "@${devProfile.handle}",
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 12.5.sp,
                    color = ChampagneGold.copy(alpha = 0.88f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onOpenGitHubProfile() }
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )

                Spacer(modifier = Modifier.height(10.dp))

                // Concise developer description
                Text(
                    text = devProfile.shortBio,
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.Normal,
                    fontSize = 13.sp,
                    lineHeight = 19.sp,
                    color = Color.White.copy(alpha = 0.68f),
                    textAlign = TextAlign.Center,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 4.dp)
                )

                Spacer(modifier = Modifier.height(18.dp))
                HorizontalDivider(
                    thickness = 0.7.dp,
                    color = Color.White.copy(alpha = 0.08f)
                )
                Spacer(modifier = Modifier.height(16.dp))

                // ── Star Rating Tray ──────────────────────────────────────────
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(18.dp))
                        .background(Color.White.copy(alpha = 0.04f))
                        .border(0.8.dp, Color.White.copy(alpha = 0.09f), RoundedCornerShape(18.dp))
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    for (star in 1..5) {
                        val active = star <= selectedStars
                        val scale by animateFloatAsState(
                            targetValue = if (active) 1.14f else 1.0f,
                            animationSpec = spring(
                                dampingRatio = 0.55f,
                                stiffness = Spring.StiffnessMedium
                            ),
                            label = "devReviewStarScale_$star"
                        )
                        val tint by animateColorAsState(
                            targetValue = if (active) ChampagneGold else Color.White.copy(alpha = 0.25f),
                            label = "devReviewStarTint_$star"
                        )
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(44.dp)
                                .clip(CircleShape)
                                .clickable { selectedStars = star }
                        ) {
                            Icon(
                                imageVector = if (active) SimpIcons.Star else SimpIcons.StarBorder,
                                contentDescription = "$star star",
                                tint = tint,
                                modifier = Modifier
                                    .size(29.dp)
                                    .graphicsLayer {
                                        scaleX = scale
                                        scaleY = scale
                                    }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(9.dp))

                Text(
                    text = ratingCaption,
                    fontFamily = InterFontFamily,
                    fontWeight = FontWeight.Medium,
                    fontSize = 12.sp,
                    letterSpacing = 0.2.sp,
                    color = if (selectedStars > 0) ChampagneGold.copy(alpha = 0.92f) else Color.White.copy(alpha = 0.50f)
                )

                Spacer(modifier = Modifier.height(18.dp))

                // ── Primary Champagne-Gold CTA + Subtle Later ─────────────────
                val ctaEnabled = selectedStars > 0
                Button(
                    onClick = { if (ctaEnabled) onSubmitRating(selectedStars) },
                    enabled = ctaEnabled,
                    shape = RoundedCornerShape(16.dp),
                    contentPadding = PaddingValues(0.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color.Transparent,
                        contentColor = ObsidianInk,
                        disabledContainerColor = Color.White.copy(alpha = 0.10f),
                        disabledContentColor = Color.White.copy(alpha = 0.38f)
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
                                if (ctaEnabled) {
                                    Brush.horizontalGradient(
                                        listOf(ChampagneGold, ChampagneGoldDeep)
                                    )
                                } else {
                                    Brush.horizontalGradient(
                                        listOf(
                                            Color.White.copy(alpha = 0.10f),
                                            Color.White.copy(alpha = 0.10f)
                                        )
                                    )
                                }
                            )
                            .padding(horizontal = 16.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                imageVector = SimpIcons.Star,
                                contentDescription = null,
                                tint = if (ctaEnabled) ObsidianInk else Color.White.copy(alpha = 0.42f),
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Rate & Star on GitHub",
                                fontFamily = InterFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp,
                                letterSpacing = (-0.1).sp,
                                color = if (ctaEnabled) ObsidianInk else Color.White.copy(alpha = 0.42f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                TextButton(
                    onClick = onLater,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(38.dp)
                ) {
                    Text(
                        text = "Later",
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
