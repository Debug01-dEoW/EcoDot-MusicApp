package com.example.ecodot.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ecodot.ui.theme.LocalEcoDotThemeTokens
import java.util.Locale

val LocalLiquidGlassEnabled = staticCompositionLocalOf { true }

const val DEFAULT_LIQUID_GLASS_TINT = 0.45f

/**
 * Global Liquid Glass look factor (0f = Clear crystal optical glass, 1f = Tinted frosted glass).
 * Strictly ignored when [LocalLiquidGlassEnabled] is false (Matte styles).
 */
val LocalLiquidGlassTint = compositionLocalOf { DEFAULT_LIQUID_GLASS_TINT }

fun liquidGlassAlpha(baseAlpha: Float, tint: Float): Float {
    val t = tint.coerceIn(0f, 1f)
    val factor = if (t <= DEFAULT_LIQUID_GLASS_TINT) {
        // Clear (0f) = ultra-transparent optical glass; Balanced (0.45f) = crisp SimpMusic refraction.
        0.06f + (t / DEFAULT_LIQUID_GLASS_TINT) * 0.72f
    } else {
        0.78f + ((t - DEFAULT_LIQUID_GLASS_TINT) / (1f - DEFAULT_LIQUID_GLASS_TINT)) * 1.47f
    }
    return (baseAlpha * factor).coerceIn(0.01f, 0.78f)
}

fun liquidGlassBlurScale(tint: Float): Float {
    val t = tint.coerceIn(0f, 1f)
    return if (t <= DEFAULT_LIQUID_GLASS_TINT) {
        0.22f + (t / DEFAULT_LIQUID_GLASS_TINT) * 0.56f
    } else {
        0.78f + ((t - DEFAULT_LIQUID_GLASS_TINT) / (1f - DEFAULT_LIQUID_GLASS_TINT)) * 0.90f
    }
}

fun liquidGlassSheenScale(tint: Float): Float {
    val t = tint.coerceIn(0f, 1f)
    return (1.10f - (t * 0.30f)).coerceIn(0.75f, 1.15f)
}

fun liquidGlassTintLabel(tint: Float): String = when {
    tint < 0.22f -> "Clear"
    tint < 0.40f -> "Crystal"
    tint < 0.60f -> "Balanced"
    tint < 0.82f -> "Frosted"
    else -> "Tinted"
}

private val SettingGroupShape = RoundedCornerShape(18.dp)
private val SettingRowPaddingHorizontal = 16.dp
private val SettingDividerThickness = 0.5.dp
val AmbientGlowHeight = 320.dp

/**
 * Clean SimpMusic-style grouped matte settings container:
 * muted uppercase section header above a solid matte rounded card with inset row hairlines
 * and zero glossy glass borders or background blur.
 */
@Composable
fun SettingGroup(
    title: String,
    modifier: Modifier = Modifier,
    footer: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val tokens = LocalEcoDotThemeTokens.current
    val cardColor = tokens.surface

    Column(
        modifier
            .fillMaxWidth()
            .padding(top = 20.dp)
    ) {
        Text(
            text = title.uppercase(Locale.getDefault()),
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = FontWeight.Medium,
                fontSize = 11.sp,
                letterSpacing = 0.9.sp
            ),
            color = tokens.textMuted,
            modifier = Modifier.padding(
                start = SettingRowPaddingHorizontal,
                end = SettingRowPaddingHorizontal,
                bottom = 8.dp
            )
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(SettingGroupShape)
                .background(cardColor)
                .border(0.75.dp, tokens.borderSubtle, SettingGroupShape)
                .drawWithContent {
                    // Clip off the first row's top hairline cleanly.
                    clipRect(top = SettingDividerThickness.toPx()) {
                        this@drawWithContent.drawContent()
                    }
                },
            content = content
        )
        if (footer != null) {
            Box(
                Modifier.padding(
                    start = SettingRowPaddingHorizontal,
                    end = SettingRowPaddingHorizontal,
                    top = 8.dp
                )
            ) {
                footer()
            }
        }
    }
}

/**
 * Clean SimpMusic-style Settings row supporting clickable pickers, switches,
 * muted subtitles, inset top divider, and optional embedded content.
 */
@Composable
fun SettingItem(
    title: String,
    subtitle: String,
    smallSubtitle: Boolean = false,
    isEnable: Boolean = true,
    onClick: (() -> Unit)? = null,
    switch: Pair<Boolean, (Boolean) -> Unit>? = null,
    otherView: (@Composable () -> Unit)? = null
) {
    val dividerColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)
    val primaryColor = MaterialTheme.colorScheme.primary
    val disabledColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)

    Box(
        Modifier
            .drawBehind {
                val y = SettingDividerThickness.toPx() / 2
                val inset = SettingRowPaddingHorizontal.toPx()
                val rtl = layoutDirection == LayoutDirection.Rtl
                drawLine(
                    color = dividerColor,
                    start = Offset(if (rtl) 0f else inset, y),
                    end = Offset(if (rtl) size.width - inset else size.width, y),
                    strokeWidth = SettingDividerThickness.toPx()
                )
            }
            .then(
                when {
                    onClick != null && isEnable -> Modifier.clickable { onClick() }
                    switch != null && isEnable -> Modifier.clickable { switch.second(!switch.first) }
                    else -> Modifier
                }
            )
            .alpha(if (isEnable) 1f else 0.52f)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    vertical = 12.5.dp,
                    horizontal = SettingRowPaddingHorizontal
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.Start
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.Medium,
                        fontSize = 14.5.sp
                    ),
                    color = if (isEnable) MaterialTheme.colorScheme.onSurface else disabledColor
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = if (smallSubtitle) {
                        MaterialTheme.typography.bodySmall.copy(
                            fontWeight = FontWeight.Normal,
                            fontSize = 12.sp,
                            lineHeight = 16.sp
                        )
                    } else {
                        MaterialTheme.typography.bodyMedium.copy(
                            fontWeight = FontWeight.Normal,
                            fontSize = 13.sp,
                            lineHeight = 17.5.sp
                        )
                    },
                    color = if (isEnable) MaterialTheme.colorScheme.onSurfaceVariant else disabledColor
                )

                otherView?.let {
                    Spacer(Modifier.height(12.dp))
                    it.invoke()
                }
            }
            if (switch != null) {
                Spacer(Modifier.width(12.dp))
                Switch(
                    modifier = Modifier.wrapContentWidth(),
                    checked = switch.first,
                    onCheckedChange = switch.second,
                    enabled = isEnable,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                        checkedTrackColor = primaryColor,
                        uncheckedThumbColor = Color.White.copy(alpha = 0.65f),
                        uncheckedTrackColor = Color.Transparent,
                        uncheckedBorderColor = Color.White.copy(alpha = 0.34f)
                    )
                )
            }
        }
    }
}

/**
 * Smooth SimpMusic top ambient wash behind Settings: fades seamlessly from the
 * active theme wash into the solid dark page background without hard circular edges.
 */
@Composable
fun AmbientThemeGlow(
    tint: Color,
    pageBackground: Color = MaterialTheme.colorScheme.background,
    modifier: Modifier = Modifier
) {
    val tokens = LocalEcoDotThemeTokens.current
    val coolGlow by animateColorAsState(
        targetValue = tokens.coolGradient.copy(alpha = 0.24f),
        animationSpec = tween(550),
        label = "ambientThemeGlowCool"
    )
    val warmGlow by animateColorAsState(
        targetValue = tokens.warmGradient.copy(alpha = 0.16f),
        animationSpec = tween(550),
        label = "ambientThemeGlowWarm"
    )
    val topGlow by animateColorAsState(
        targetValue = Color(
            red = tint.red * 0.26f + pageBackground.red * 0.74f,
            green = tint.green * 0.26f + pageBackground.green * 0.74f,
            blue = tint.blue * 0.26f + pageBackground.blue * 0.74f
        ),
        animationSpec = tween(550),
        label = "ambientThemeGlowTop"
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(AmbientGlowHeight)
            .drawBehind {
                drawRect(
                    Brush.verticalGradient(
                        colorStops = arrayOf(
                            0.0f to topGlow,
                            0.55f to topGlow.copy(alpha = 0.28f),
                            1.0f to Color.Transparent
                        )
                    )
                )
                drawRect(
                    Brush.radialGradient(
                        colors = listOf(coolGlow, Color.Transparent),
                        center = Offset(size.width * 0.22f, size.height * 0.16f),
                        radius = size.width * 0.72f
                    )
                )
                drawRect(
                    Brush.radialGradient(
                        colors = listOf(warmGlow, Color.Transparent),
                        center = Offset(size.width * 0.85f, size.height * 0.26f),
                        radius = size.width * 0.62f
                    )
                )
            }
    )
}
