package com.example.ecodot.ui.components

import androidx.compose.foundation.MarqueeAnimationMode
import androidx.compose.foundation.MarqueeSpacing
import androidx.compose.foundation.basicMarquee
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * Smooth continuous horizontal marquee for long song, album, artist, and playlist names.
 * Only animates when the rendered text actually overflows its available width; short names stay static.
 */
fun Modifier.ecoMarquee(
    initialDelayMillis: Int = 1200,
    repeatDelayMillis: Int = 1500
): Modifier = this.basicMarquee(
    iterations = Int.MAX_VALUE,
    animationMode = MarqueeAnimationMode.Immediately,
    repeatDelayMillis = repeatDelayMillis,
    initialDelayMillis = initialDelayMillis,
    spacing = MarqueeSpacing(28.dp),
    velocity = 28.dp
)
