package com.example.ecodot.ui.components.player
import com.example.ecodot.ui.theme.SimpIcons
import com.example.ecodot.ui.theme.Album
import com.example.ecodot.ui.theme.CheckCircle
import com.example.ecodot.ui.theme.GraphicEq
import com.example.ecodot.ui.theme.MusicNote
import com.example.ecodot.ui.theme.Radio

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ecodot.data.local.prefs.PlayerStyle
import com.example.ecodot.ui.theme.InterFontFamily
import com.example.ecodot.ui.theme.LocalEcoDotThemeTokens
import com.example.ecodot.ui.theme.poppinsFamily

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlayerStyleBottomSheet(
    currentStyle: PlayerStyle,
    accentColor: Color,
    onStyleSelected: (PlayerStyle) -> Unit,
    onDismiss: () -> Unit
) {
    val tokens = LocalEcoDotThemeTokens.current
    val resolvedAccent = tokens.accent
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = tokens.surfaceElevated,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(vertical = 12.dp)
                    .width(36.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(tokens.borderStrong)
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 36.dp)
        ) {
            Text(
                text = "Now Playing Style",
                fontFamily = poppinsFamily,
                fontSize = 20.sp,
                fontWeight = FontWeight.SemiBold,
                color = tokens.textPrimary
            )
            Text(
                text = "Switch layouts seamlessly — all styles support HD Song & Responsive Video modes",
                fontFamily = InterFontFamily,
                fontSize = 12.5.sp,
                color = tokens.textSecondary,
                modifier = Modifier.padding(top = 4.dp, bottom = 18.dp)
            )

            StyleOptionCard(
                style = PlayerStyle.APPLE_MUSIC,
                title = "Apple Music",
                description = "Artwork mesh backdrop, frosted blur, expanding pill scrubber & dock tabs",
                isSelected = currentStyle == PlayerStyle.APPLE_MUSIC,
                accentColor = Color(0xFFFF6B8A),
                onClick = {
                    onStyleSelected(PlayerStyle.APPLE_MUSIC)
                    onDismiss()
                }
            )

            Spacer(modifier = Modifier.height(6.dp))

            StyleOptionCard(
                style = PlayerStyle.SPOTIFY,
                title = "Spotify",
                description = "Obsidian gradient backdrop, swipeable art & vibrant cards",
                isSelected = currentStyle == PlayerStyle.SPOTIFY,
                accentColor = Color(0xFF4ADE80),
                onClick = {
                    onStyleSelected(PlayerStyle.SPOTIFY)
                    onDismiss()
                }
            )

            Spacer(modifier = Modifier.height(6.dp))

            StyleOptionCard(
                style = PlayerStyle.MATERIAL_CUBE,
                title = "Material Cube",
                description = "Morphing M3 cookie, blur canvas, wavy video & borderless Pixel UI",
                isSelected = currentStyle == PlayerStyle.MATERIAL_CUBE,
                accentColor = tokens.textPrimary,
                onClick = {
                    onStyleSelected(PlayerStyle.MATERIAL_CUBE)
                    onDismiss()
                }
            )

            Spacer(modifier = Modifier.height(6.dp))

            StyleOptionCard(
                style = PlayerStyle.ECODOT,
                title = "EcoDot Classic",
                description = "Liquid Glass aesthetics, inline synced lyrics & ambient video aurora",
                isSelected = currentStyle == PlayerStyle.ECODOT,
                accentColor = resolvedAccent,
                onClick = {
                    onStyleSelected(PlayerStyle.ECODOT)
                    onDismiss()
                }
            )
        }
    }
}

@Composable
private fun StyleOptionCard(
    style: PlayerStyle,
    title: String,
    description: String,
    isSelected: Boolean,
    accentColor: Color,
    onClick: () -> Unit
) {
    val tokens = LocalEcoDotThemeTokens.current
    val bgColor = if (isSelected) tokens.surfaceHighest.copy(alpha = 0.72f) else Color.Transparent

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(bgColor)
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 14.dp)
    ) {
        Box(
            modifier = Modifier.size(40.dp),
            contentAlignment = Alignment.Center
        ) {
            PlayerStylePixelGlyph(style = style, size = 30.dp)
        }

        Spacer(modifier = Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontFamily = poppinsFamily,
                fontSize = 16.sp,
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                color = tokens.textPrimary
            )
            Text(
                text = description,
                fontFamily = InterFontFamily,
                fontSize = 12.sp,
                color = tokens.textSecondary,
                lineHeight = 16.sp,
                modifier = Modifier.padding(top = 2.dp)
            )
        }

        Spacer(modifier = Modifier.width(8.dp))

        if (isSelected) {
            Icon(
                imageVector = SimpIcons.CheckCircle,
                contentDescription = "Selected",
                tint = accentColor,
                modifier = Modifier.size(22.dp)
            )
        }
    }
}
