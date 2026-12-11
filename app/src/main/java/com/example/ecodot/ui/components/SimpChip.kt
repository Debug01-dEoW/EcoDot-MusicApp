package com.example.ecodot.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ecodot.ui.theme.LocalEcoDotThemeTokens
import com.kyant.backdrop.Backdrop

/**
 * Filter capsule pill adapting cleanly to the active [EcoDotThemeTokens] accent
 * and supporting optional Liquid Glass refraction over a sibling [backdrop].
 */
@Composable
fun SimpChip(
    isAnimated: Boolean = false,
    isSelected: Boolean = false,
    text: String,
    backdrop: Backdrop? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val tokens = LocalEcoDotThemeTokens.current
    val glassEnabled = LocalLiquidGlassEnabled.current

    val scale by animateFloatAsState(
        targetValue = if (isPressed) 0.94f else 1.0f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 560f),
        label = "chip_scale"
    )

    val chipShape = CircleShape

    val bgColor by animateColorAsState(
        targetValue = when {
            isSelected -> tokens.accent
            !glassEnabled -> Color(0xFF1A1C22)
            else -> tokens.surfaceElevated.copy(alpha = 0.84f)
        },
        animationSpec = tween(180),
        label = "chip_bg"
    )
    val textColor by animateColorAsState(
        targetValue = if (isSelected) tokens.onAccent else tokens.textPrimary.copy(alpha = 0.90f),
        animationSpec = tween(180),
        label = "chip_text"
    )

    val glassSurfaceModifier = if (!isSelected && glassEnabled && backdrop != null) {
        Modifier.homeLiquidGlass(
            backdrop = backdrop,
            shape = chipShape,
            surfaceTint = tokens.surface,
            surfaceAlpha = 0.22f,
            specularAlpha = 0.85f,
            frostSheenAlpha = 0.12f,
            blurDp = 5.5.dp,
            pressedScaleTarget = 0.94f,
            isPressed = isPressed
        )
    } else {
        Modifier
            .scale(scale)
            .then(
                if (isSelected && glassEnabled) {
                    Modifier.shadow(
                        elevation = 6.dp,
                        shape = chipShape,
                        clip = false,
                        ambientColor = tokens.accent.copy(alpha = 0.28f),
                        spotColor = Color.Black.copy(alpha = 0.45f)
                    )
                } else Modifier
            )
            .clip(chipShape)
            .background(bgColor, chipShape)
            .border(
                width = 0.85.dp,
                color = if (isSelected) {
                    if (glassEnabled) Color.White.copy(alpha = 0.45f) else tokens.accent.copy(alpha = 0.65f)
                } else {
                    tokens.borderSubtle
                },
                shape = chipShape
            )
    }

    Box(
        modifier = modifier
            .homeLoadingRing(enabled = isAnimated && isSelected, shape = chipShape)
            .then(glassSurfaceModifier)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick
            )
            .padding(horizontal = 15.dp, vertical = 6.5.dp),
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = text,
                color = textColor,
                fontSize = 13.sp,
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                maxLines = 1
            )
        }
    }
}
