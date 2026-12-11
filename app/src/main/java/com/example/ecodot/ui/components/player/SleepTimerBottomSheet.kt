package com.example.ecodot.ui.components.player
import com.example.ecodot.ui.theme.SimpIcons
import com.example.ecodot.ui.theme.QueueMusic
import com.example.ecodot.ui.theme.Timer

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ecodot.ui.theme.InterFontFamily
import com.example.ecodot.ui.theme.LocalEcoDotThemeTokens
import com.example.ecodot.ui.theme.poppinsFamily

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SleepTimerBottomSheet(
    sleepTimerRemaining: Long?,
    onDismiss: () -> Unit,
    onSetSleepTimer: (Int) -> Unit,
    onSetSleepTimerAtEndOfTrack: () -> Unit,
    onCancelSleepTimer: () -> Unit
) {
    val tokens = LocalEcoDotThemeTokens.current
    val resolvedAccent = tokens.accent
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = tokens.surface,
        contentColor = tokens.textPrimary,
        dragHandle = { BottomSheetDefaults.DragHandle(color = tokens.borderStrong) }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .padding(bottom = 40.dp, top = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Header: Icon + Title
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .background(resolvedAccent.copy(alpha = 0.12f), CircleShape)
                        .border(1.dp, resolvedAccent.copy(alpha = 0.25f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = SimpIcons.Timer,
                        contentDescription = null,
                        tint = resolvedAccent,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(16.dp))
                Column {
                    Text(
                        text = "Sleep Timer",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontFamily = poppinsFamily,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 21.sp
                        ),
                        color = tokens.textPrimary
                    )
                    Text(
                        text = "Select when to pause playback",
                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = InterFontFamily),
                        color = tokens.textSecondary
                    )
                }
            }

            // Active Timer Status Card
            if (sleepTimerRemaining != null) {
                val timerText = if (sleepTimerRemaining == 0L) {
                    "End of Track"
                } else {
                    val m = sleepTimerRemaining / 60
                    val s = sleepTimerRemaining % 60
                    String.format("%02d:%02d remaining", m, s)
                }
                
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 24.dp)
                        .background(resolvedAccent.copy(alpha = 0.08f), RoundedCornerShape(16.dp))
                        .border(1.dp, resolvedAccent.copy(alpha = 0.25f), RoundedCornerShape(16.dp))
                        .padding(16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Active Timer",
                                style = MaterialTheme.typography.bodySmall.copy(
                                    fontFamily = InterFontFamily,
                                    fontWeight = FontWeight.Medium
                                ),
                                color = resolvedAccent
                            )
                            Text(
                                text = timerText,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontFamily = InterFontFamily,
                                    fontWeight = FontWeight.SemiBold
                                ),
                                color = tokens.textPrimary
                            )
                        }
                        
                        TextButton(
                            onClick = {
                                onCancelSleepTimer()
                                onDismiss()
                            },
                            colors = ButtonDefaults.textButtonColors(contentColor = resolvedAccent)
                        ) {
                            Text("Turn Off", fontFamily = InterFontFamily, fontWeight = FontWeight.Medium)
                        }
                    }
                }
            }

            // Durations Grid (2-column layout)
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                val durationRows = listOf(
                    listOf(5, 15),
                    listOf(30, 45),
                    listOf(60, 90)
                )

                durationRows.forEach { rowItems ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        rowItems.forEach { minutes ->
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(54.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(tokens.surfaceElevated)
                                    .border(1.dp, tokens.borderSubtle, RoundedCornerShape(14.dp))
                                    .clickable {
                                        onSetSleepTimer(minutes)
                                        onDismiss()
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "$minutes min",
                                    style = MaterialTheme.typography.bodyLarge.copy(
                                        fontFamily = InterFontFamily,
                                        fontWeight = FontWeight.Medium,
                                        fontSize = 15.5.sp
                                    ),
                                    color = tokens.textPrimary
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                // End of Track Option
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(tokens.surfaceElevated)
                        .border(1.dp, tokens.borderSubtle, RoundedCornerShape(14.dp))
                        .clickable {
                            onSetSleepTimerAtEndOfTrack()
                            onDismiss()
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = SimpIcons.QueueMusic,
                            contentDescription = null,
                            tint = tokens.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "End of Track",
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontFamily = InterFontFamily,
                                fontWeight = FontWeight.Medium,
                                fontSize = 15.5.sp
                            ),
                            color = tokens.textPrimary
                        )
                    }
                }
            }
        }
    }
}
