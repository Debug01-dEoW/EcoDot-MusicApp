package com.example.ecodot.ui.components

import com.example.ecodot.data.local.prefs.AppLogoStyle
import com.example.ecodot.data.local.prefs.UserPreferencesManager
import com.example.ecodot.ui.theme.AutoAwesome
import com.example.ecodot.ui.theme.Build
import com.example.ecodot.ui.theme.Campaign
import com.example.ecodot.ui.theme.Download
import com.example.ecodot.ui.theme.EcoDotThemeTokens
import com.example.ecodot.ui.theme.Favorite
import com.example.ecodot.ui.theme.History
import com.example.ecodot.ui.theme.InterFontFamily
import com.example.ecodot.ui.theme.LocalEcoDotThemeTokens
import com.example.ecodot.ui.theme.NewReleases
import com.example.ecodot.ui.theme.SimpIcons
import com.example.ecodot.ui.theme.TrendingUp
import com.example.ecodot.ui.theme.poppinsFamily
import com.example.ecodot.util.AppUpdateInfo
import com.example.ecodot.util.UpdateStatus
import com.example.ecodot.util.updateInfoOrNull
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.ClickableText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.io.File

/**
 * Material 3 Expressive In-App Update screen featuring Prism branding,
 * version transition badges, auto-backup safety assurance, categorized
 * highlights, smooth rounded progress bar, and clean Install/Download actions.
 */
@Composable
fun UpdateDialog(
    status: UpdateStatus,
    currentVersion: String,
    onDownloadClick: (AppUpdateInfo) -> Unit,
    onInstallClick: (File) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val info = status.updateInfoOrNull()

    val downloadingState = status as? UpdateStatus.Downloading
    val readyState = status as? UpdateStatus.ReadyToInstall
    val errorState = status as? UpdateStatus.Error
    val windowInfo = LocalWindowInfo.current

    val isMandatory = info?.isMandatory == true
    val targetVersion = info?.versionName ?: currentVersion
    val displayTargetVersion = if (targetVersion.startsWith("v", ignoreCase = true)) targetVersion else "v$targetVersion"
    val displayCurrentVersion = if (currentVersion.startsWith("v", ignoreCase = true)) currentVersion else "v$currentVersion"
    val releaseDate = info?.releaseDate ?: info?.publishedAt
    val apkSizeBytes = info?.apkSize ?: 0L
    val description = info?.description
    val uriHandler = LocalUriHandler.current
    val tokens = LocalEcoDotThemeTokens.current

    if (isMandatory) {
        BackHandler(enabled = true) { /* Mandatory update cannot be dismissed */ }
    }

    Dialog(
        onDismissRequest = {
            if (!isMandatory && downloadingState == null) {
                onDismiss()
            }
        },
        properties = DialogProperties(
            dismissOnBackPress = !isMandatory && downloadingState == null,
            dismissOnClickOutside = !isMandatory && downloadingState == null,
            usePlatformDefaultWidth = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(if (isMandatory) tokens.background else Color.Transparent)
                .displayCutoutPadding()
                .padding(
                    horizontal = if (windowInfo.isWideScreen) 32.dp else 16.dp,
                    vertical = if (windowInfo.isCompactHeight) 10.dp else 24.dp
                ),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = modifier
                    .fillMaxWidth()
                    .widthIn(max = if (windowInfo.isWideScreen) 580.dp else 460.dp)
                    .fillMaxHeight(if (windowInfo.isCompactHeight) 0.94f else 0.88f),
                shape = RoundedCornerShape(28.dp),
                color = tokens.surface,
                border = BorderStroke(0.8.dp, tokens.borderSubtle),
                shadowElevation = 24.dp
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // ── M3 Expressive Hero Header ────────────────────────────────
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        tokens.accent.copy(alpha = 0.14f),
                                        tokens.surface
                                    )
                                )
                            )
                            .padding(horizontal = 22.dp, vertical = 20.dp)
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                EcoDotBrandMark(
                                    style = AppLogoStyle.CHROMATIC_GLASS,
                                    size = 50.dp
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = when {
                                            readyState != null -> "Ready to install"
                                            downloadingState != null -> "Downloading update…"
                                            else -> "EcoDot $displayTargetVersion is here"
                                        },
                                        color = tokens.textPrimary,
                                        fontFamily = poppinsFamily,
                                        fontSize = 20.sp,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = (-0.3).sp
                                    )
                                    if (!releaseDate.isNullOrBlank()) {
                                        Text(
                                            text = "Released $releaseDate",
                                            color = tokens.textSecondary,
                                            fontFamily = InterFontFamily,
                                            fontSize = 12.sp
                                        )
                                    }
                                }
                            }

                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = tokens.accent.copy(alpha = 0.15f),
                                    border = BorderStroke(0.7.dp, tokens.accent.copy(alpha = 0.4f))
                                ) {
                                    Text(
                                        text = "$displayCurrentVersion → $displayTargetVersion",
                                        color = tokens.accent,
                                        fontFamily = InterFontFamily,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                    )
                                }
                                if (apkSizeBytes > 0L) {
                                    val mbSize = apkSizeBytes / (1024f * 1024f)
                                    Surface(
                                        shape = CircleShape,
                                        color = tokens.surfaceElevated,
                                        border = BorderStroke(0.6.dp, tokens.borderSubtle)
                                    ) {
                                        Text(
                                            text = String.format("%.1f MB", mbSize),
                                            color = tokens.textPrimary,
                                            fontFamily = InterFontFamily,
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.Medium,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                                if (isMandatory) {
                                    Surface(
                                        shape = CircleShape,
                                        color = Color(0xFFFF6B6B).copy(alpha = 0.16f),
                                        border = BorderStroke(0.6.dp, Color(0xFFFF6B6B).copy(alpha = 0.45f))
                                    ) {
                                        Text(
                                            text = "Mandatory",
                                            color = Color(0xFFFF6B6B),
                                            fontFamily = InterFontFamily,
                                            fontSize = 11.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                            }

                            // Auto-backup safety assurance banner
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = tokens.surfaceElevated,
                                border = BorderStroke(0.6.dp, tokens.borderSubtle),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = if (isMandatory) {
                                        "Update required to continue using EcoDot. Auto-backup saves your songs, playlists & history before updating; legacy local profiles are retired for security."
                                    } else {
                                        "Auto-backup saves your songs, playlists & history before updating. Legacy local profiles are retired for security."
                                    },
                                    color = tokens.textSecondary,
                                    fontFamily = InterFontFamily,
                                    fontSize = 11.5.sp,
                                    lineHeight = 16.sp,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)
                                )
                            }
                        }
                    }

                    // ── Scrollable Release Notes ─────────────────────────────────
                    val targetVersionKey = "${info?.versionName ?: readyState?.info?.versionName}_${info?.source}"
                    val scrollState = key(targetVersionKey) { rememberScrollState(initial = 0) }
                    LaunchedEffect(targetVersionKey) {
                        scrollState.scrollTo(0)
                        withFrameNanos { }
                        scrollState.scrollTo(0)
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(scrollState)
                            .padding(horizontal = 18.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (!description.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = tokens.surfaceElevated,
                                border = BorderStroke(0.7.dp, tokens.borderSubtle),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(28.dp)
                                                .clip(CircleShape)
                                                .background(tokens.warmGradient.copy(alpha = 0.16f)),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = SimpIcons.AutoAwesome,
                                                contentDescription = null,
                                                tint = tokens.warmGradient,
                                                modifier = Modifier.size(16.dp)
                                            )
                                        }
                                        Text(
                                            text = "Release Overview",
                                            color = tokens.textPrimary,
                                            fontFamily = poppinsFamily,
                                            fontSize = 14.5.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    Text(
                                        text = description,
                                        color = tokens.textSecondary,
                                        fontFamily = InterFontFamily,
                                        fontSize = 13.sp,
                                        lineHeight = 19.sp
                                    )
                                }
                            }
                        }

                        val sections = info?.sections ?: readyState?.info?.sections ?: emptyList()
                        if (sections.isNotEmpty()) {
                            sections.forEach { section ->
                                UpdateSectionCard(
                                    title = section.title,
                                    items = section.items
                                )
                            }
                        } else {
                            val rawChangelog = info?.changelog ?: readyState?.info?.changelog
                            if (!rawChangelog.isNullOrBlank()) {
                                val fallbackItems = rawChangelog.lines()
                                    .map { it.trim().trimStart('•', '*', '-', '+', ' ').trim() }
                                    .filter { it.isNotEmpty() }
                                if (fallbackItems.isNotEmpty()) {
                                    UpdateSectionCard(
                                        title = "What's Changed",
                                        items = fallbackItems
                                    )
                                }
                            }
                        }

                        val changelogUrl = info?.changelogUrl ?: readyState?.info?.changelogUrl
                        val guideUrl = info?.guideUrl ?: readyState?.info?.guideUrl
                        if (!changelogUrl.isNullOrBlank() || !guideUrl.isNullOrBlank()) {
                            Surface(
                                shape = RoundedCornerShape(20.dp),
                                color = tokens.surfaceElevated,
                                border = BorderStroke(0.7.dp, tokens.borderSubtle),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    if (!changelogUrl.isNullOrBlank()) {
                                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(
                                                text = "GitHub Releases",
                                                color = tokens.textPrimary,
                                                fontFamily = InterFontFamily,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Medium
                                            )
                                            ClickableUrlText(url = changelogUrl)
                                        }
                                    }
                                    if (!guideUrl.isNullOrBlank()) {
                                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text(
                                                text = "User Guide",
                                                color = tokens.textPrimary,
                                                fontFamily = InterFontFamily,
                                                fontSize = 13.sp,
                                                fontWeight = FontWeight.Medium
                                            )
                                            ClickableUrlText(url = guideUrl)
                                        }
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))
                    }

                    // ── Progress / Error Slot ────────────────────────────────────
                    if (downloadingState != null) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            LinearProgressIndicator(
                                progress = { downloadingState.progress },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(CircleShape),
                                color = tokens.accent,
                                trackColor = tokens.surfaceHighest
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                val mbDownloaded = downloadingState.downloadedBytes / (1024f * 1024f)
                                val mbTotal = downloadingState.totalBytes / (1024f * 1024f)
                                val sizeText = if (downloadingState.totalBytes > 0) {
                                    String.format("%.1f MB / %.1f MB", mbDownloaded, mbTotal)
                                } else {
                                    "Downloading package…"
                                }
                                Text(
                                    text = sizeText,
                                    color = tokens.textSecondary,
                                    fontFamily = InterFontFamily,
                                    fontSize = 12.sp
                                )
                                Text(
                                    text = "${(downloadingState.progress * 100).toInt()}%",
                                    color = tokens.accent,
                                    fontFamily = InterFontFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    if (errorState != null) {
                        Text(
                            text = errorState.message,
                            color = Color(0xFFFF6B6B),
                            fontFamily = InterFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 6.dp)
                        )
                    }

                    HorizontalDivider(color = tokens.borderSubtle, thickness = 0.7.dp)

                    // ── M3 Bottom Action Bar ─────────────────────────────────────
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (!isMandatory && downloadingState == null) {
                            FilledTonalButton(
                                onClick = onDismiss,
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = tokens.surfaceElevated,
                                    contentColor = tokens.textSecondary
                                ),
                                shape = CircleShape,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(50.dp)
                            ) {
                                Text(
                                    text = "Later",
                                    fontFamily = InterFontFamily,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 14.sp
                                )
                            }
                        }

                        when {
                            readyState != null -> {
                                Button(
                                    onClick = { onInstallClick(readyState.apkFile) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = tokens.accent,
                                        contentColor = tokens.onAccent
                                    ),
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .weight(1.6f)
                                        .height(50.dp)
                                ) {
                                    Text(
                                        text = "Install Now",
                                        fontFamily = poppinsFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 14.5.sp
                                    )
                                }
                            }
                            downloadingState != null -> {
                                Button(
                                    onClick = {},
                                    enabled = false,
                                    colors = ButtonDefaults.buttonColors(
                                        disabledContainerColor = tokens.surfaceElevated,
                                        disabledContentColor = tokens.textSecondary
                                    ),
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(50.dp)
                                ) {
                                    Text(
                                        text = "Downloading ${(downloadingState.progress * 100).toInt()}%…",
                                        fontFamily = poppinsFamily,
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 14.sp
                                    )
                                }
                            }
                            errorState != null && info != null -> {
                                if (isMandatory) {
                                    FilledTonalButton(
                                        onClick = {
                                            runCatching { uriHandler.openUri(info.downloadUrl) }
                                        },
                                        colors = ButtonDefaults.filledTonalButtonColors(
                                            containerColor = tokens.surfaceElevated,
                                            contentColor = tokens.textPrimary
                                        ),
                                        shape = CircleShape,
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(50.dp)
                                    ) {
                                        Text(
                                            text = "Browser",
                                            fontFamily = InterFontFamily,
                                            fontWeight = FontWeight.Medium,
                                            fontSize = 14.sp
                                        )
                                    }
                                }
                                Button(
                                    onClick = { onDownloadClick(info) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = tokens.accent,
                                        contentColor = tokens.onAccent
                                    ),
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .weight(1.5f)
                                        .height(50.dp)
                                ) {
                                    Icon(
                                        imageVector = SimpIcons.Download,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = "Retry Download",
                                        fontFamily = poppinsFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 14.5.sp
                                    )
                                }
                            }
                            info != null -> {
                                Button(
                                    onClick = { onDownloadClick(info) },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = tokens.accent,
                                        contentColor = tokens.onAccent
                                    ),
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .weight(1.6f)
                                        .height(50.dp)
                                ) {
                                    Icon(
                                        imageVector = SimpIcons.Download,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = if (isMandatory) "Update Now" else "Download & Update",
                                        fontFamily = poppinsFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 14.5.sp
                                    )
                                }
                            }
                        }
                    }

                    Text(
                        text = "By Debug01-dEoW aka Deep",
                        color = tokens.textMuted,
                        fontFamily = InterFontFamily,
                        fontSize = 11.sp,
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .padding(bottom = 12.dp)
                            .clickable {
                                runCatching { uriHandler.openUri(UserPreferencesManager.DEFAULT_GITHUB_PROFILE_URL) }
                            }
                    )
                }
            }
        }
    }
}

@Composable
private fun UpdateSectionCard(
    title: String,
    items: List<String>
) {
    val tokens = LocalEcoDotThemeTokens.current
    val (icon, tint) = sectionStyle(title, tokens)
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = tokens.surfaceElevated,
        border = BorderStroke(0.7.dp, tokens.borderSubtle),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(tint.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Text(
                    text = title,
                    color = tokens.textPrimary,
                    fontFamily = poppinsFamily,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }

            items.forEach { item ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.Top
                ) {
                    Box(
                        modifier = Modifier
                            .padding(top = 7.dp, end = 10.dp)
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(tint)
                    )
                    FormattedChangelogItem(
                        text = item,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}

private fun sectionStyle(title: String, tokens: EcoDotThemeTokens): Pair<ImageVector, Color> {
    val normalized = title.lowercase()
    return when {
        normalized.contains("news") || normalized.contains("highlight") ->
            SimpIcons.Campaign to tokens.secondaryAccent
        normalized == "new" || normalized.contains("feature") ->
            SimpIcons.NewReleases to tokens.accent
        normalized.contains("improv") ->
            SimpIcons.TrendingUp to tokens.coolGradient
        normalized.contains("fix") || normalized.contains("bug") || normalized.contains("security") ->
            SimpIcons.Build to tokens.warmGradient
        normalized.contains("contributor") ->
            SimpIcons.Favorite to tokens.warmGradient
        else ->
            SimpIcons.History to tokens.secondaryAccent
    }
}

/**
 * Clickable URL component with underline styling and safe external browser launching.
 */
@Composable
fun ClickableUrlText(
    url: String,
    modifier: Modifier = Modifier
) {
    val uriHandler = LocalUriHandler.current
    val tokens = LocalEcoDotThemeTokens.current
    Text(
        text = url,
        style = MaterialTheme.typography.bodyMedium.copy(
            fontFamily = InterFontFamily,
            color = tokens.secondaryAccent,
            textDecoration = TextDecoration.Underline,
            fontSize = 12.5.sp,
            lineHeight = 18.sp
        ),
        modifier = modifier
            .fillMaxWidth()
            .focusProperties { canFocus = false }
            .clickable {
                try {
                    uriHandler.openUri(url)
                } catch (_: Exception) {
                }
            }
    )
}

private val markdownTokenRegex = Regex(
    """\[([^\]]+)\]\((https?://[^\s)]+)\)|(https?://[^\s)\]]+)|\*\*([^*]+)\*\*|`([^`]+)`"""
)

/**
 * Formatted item text with inline clickable links, **bold** emphasis spans, and `code` spans.
 */
@Composable
fun FormattedChangelogItem(
    text: String,
    modifier: Modifier = Modifier
) {
    val uriHandler = LocalUriHandler.current
    val tokens = LocalEcoDotThemeTokens.current
    val matches = markdownTokenRegex.findAll(text).toList()

    if (matches.isEmpty()) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium.copy(
                fontFamily = InterFontFamily,
                color = tokens.textSecondary,
                fontSize = 13.sp,
                lineHeight = 19.sp
            ),
            modifier = modifier
        )
        return
    }

    var hasUrl = false
    val annotatedString = buildAnnotatedString {
        var currentIndex = 0
        for (match in matches) {
            val start = match.range.first
            val end = match.range.last + 1
            if (start > currentIndex) {
                withStyle(SpanStyle(color = tokens.textSecondary, fontSize = 13.sp)) {
                    append(text.substring(currentIndex, start))
                }
            }

            val mdLabel = match.groupValues[1]
            val mdUrl = match.groupValues[2]
            val bareUrl = match.groupValues[3]
            val boldText = match.groupValues[4]
            val codeText = match.groupValues[5]

            when {
                mdUrl.isNotEmpty() -> {
                    hasUrl = true
                    pushStringAnnotation(tag = "URL", annotation = mdUrl)
                    withStyle(
                        SpanStyle(
                            color = tokens.secondaryAccent,
                            textDecoration = TextDecoration.Underline,
                            fontSize = 13.sp
                        )
                    ) { append(mdLabel) }
                    pop()
                }
                bareUrl.isNotEmpty() -> {
                    hasUrl = true
                    val cleanUrl = bareUrl.trimEnd('.', ',', ';')
                    val trailingPunct = bareUrl.substring(cleanUrl.length)
                    pushStringAnnotation(tag = "URL", annotation = cleanUrl)
                    withStyle(
                        SpanStyle(
                            color = tokens.secondaryAccent,
                            textDecoration = TextDecoration.Underline,
                            fontSize = 13.sp
                        )
                    ) { append(cleanUrl) }
                    pop()
                    if (trailingPunct.isNotEmpty()) {
                        withStyle(SpanStyle(color = tokens.textSecondary, fontSize = 13.sp)) {
                            append(trailingPunct)
                        }
                    }
                }
                boldText.isNotEmpty() -> {
                    withStyle(
                        SpanStyle(
                            color = tokens.textPrimary,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 13.sp
                        )
                    ) { append(boldText) }
                }
                codeText.isNotEmpty() -> {
                    withStyle(
                        SpanStyle(
                            color = tokens.accent,
                            fontWeight = FontWeight.Medium,
                            fontSize = 12.5.sp
                        )
                    ) { append(codeText) }
                }
            }
            currentIndex = end
        }
        if (currentIndex < text.length) {
            withStyle(SpanStyle(color = tokens.textSecondary, fontSize = 13.sp)) {
                append(text.substring(currentIndex))
            }
        }
    }

    if (!hasUrl) {
        Text(
            text = annotatedString,
            style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 19.sp),
            modifier = modifier
        )
    } else {
        @Suppress("DEPRECATION")
        ClickableText(
            text = annotatedString,
            style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 19.sp),
            modifier = modifier.focusProperties { canFocus = false },
            onClick = { offset ->
                annotatedString.getStringAnnotations(tag = "URL", start = offset, end = offset)
                    .firstOrNull()?.let { annotation ->
                        try {
                            uriHandler.openUri(annotation.item)
                        } catch (_: Exception) {
                        }
                    }
            }
        )
    }
}
