package com.example.ecodot.ui.components

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ElevatedFilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.LocalMinimumInteractiveComponentSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ecodot.ui.theme.LocalEcoDotThemeTokens
import com.example.ecodot.ui.theme.RobotoFontFamily
import com.kyant.backdrop.Backdrop

/**
 * Material 3 FilterChip capsule matching SimpMusic's ChipGroup:
 * - Selected: crisp solid M3 [MaterialTheme.colorScheme.primary] fill with [onPrimary] label.
 * - Unselected over a sibling [backdrop] with Liquid Glass enabled: crystal-clear optical glass
 *   with live lens refraction and uniform 1dp specular rim.
 * - Matte / flat surface fallback: clean M3 outlined pill.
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
    val tokens = LocalEcoDotThemeTokens.current
    val glassEnabled = LocalLiquidGlassEnabled.current
    val useGlass = !isSelected && glassEnabled && backdrop != null
    val chipShape = CircleShape

    val borderColor = when {
        isSelected -> Color.Transparent
        useGlass -> Color.Transparent
        else -> MaterialTheme.colorScheme.outlineVariant
    }

    val glassModifier = if (useGlass) {
        Modifier.homeLiquidGlass(
            backdrop = backdrop,
            shape = chipShape,
            surfaceTint = Color.Black,
            surfaceAlpha = 0.14f,
            specularAlpha = 0.88f,
            frostSheenAlpha = 0.0f,
            blurDp = 5.dp,
            pressedScaleTarget = 0.96f
        )
    } else {
        Modifier
    }

    CompositionLocalProvider(LocalMinimumInteractiveComponentSize provides Dp.Unspecified) {
        ElevatedFilterChip(
            selected = isSelected,
            onClick = onClick,
            modifier = modifier
                .height(34.dp)
                .homeLoadingRing(enabled = isAnimated && isSelected, shape = chipShape)
                .then(glassModifier),
            shape = chipShape,
            elevation = FilterChipDefaults.elevatedFilterChipElevation(elevation = 0.dp),
            colors = FilterChipDefaults.elevatedFilterChipColors(
                containerColor = when {
                    useGlass -> Color.Transparent
                    !glassEnabled -> Color(0xFF1A1C22)
                    else -> Color.Transparent
                },
                selectedContainerColor = MaterialTheme.colorScheme.primary,
                labelColor = if (useGlass) {
                    Color.White.copy(alpha = 0.94f)
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                selectedLabelColor = MaterialTheme.colorScheme.onPrimary
            ),
            border = FilterChipDefaults.filterChipBorder(
                enabled = true,
                selected = isSelected,
                borderColor = borderColor,
                selectedBorderColor = Color.Transparent,
                borderWidth = 1.dp
            ),
            label = {
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelLarge.copy(
                        fontFamily = RobotoFontFamily,
                        fontSize = 13.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium
                    ),
                    color = if (isSelected) tokens.onAccent else if (useGlass) Color.White.copy(alpha = 0.94f) else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        )
    }
}
