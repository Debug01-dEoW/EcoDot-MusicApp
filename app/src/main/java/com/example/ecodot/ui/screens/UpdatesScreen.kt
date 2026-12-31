package com.example.ecodot.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ecodot.R
import com.example.ecodot.ui.components.AdaptiveCenteredBox
import com.example.ecodot.ui.components.EcoDotLoadingIndicator
import com.example.ecodot.ui.components.LocalBottomContentPadding
import com.example.ecodot.ui.theme.ArrowBack
import com.example.ecodot.ui.theme.CheckCircle
import com.example.ecodot.ui.theme.EcoDotAmbientBackdrop
import com.example.ecodot.ui.theme.InterFontFamily
import com.example.ecodot.ui.theme.LocalEcoDotThemeTokens
import com.example.ecodot.ui.theme.Refresh
import com.example.ecodot.ui.theme.SimpIcons
import com.example.ecodot.ui.theme.SystemUpdate
import com.example.ecodot.ui.theme.poppinsFamily
import com.example.ecodot.ui.viewmodel.MusicViewModel
import com.example.ecodot.util.UpdateStatus

@Composable
fun UpdatesScreen(
    viewModel: MusicViewModel,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val updateStatus by viewModel.updateStatus.collectAsState()
    val tokens = LocalEcoDotThemeTokens.current
    val bottomPad = LocalBottomContentPadding.current
    val currentVersionName = viewModel.appUpdateManager.currentVersionName
    val currentVersionCode = viewModel.appUpdateManager.currentVersionCode

    LaunchedEffect(Unit) {
        if (updateStatus is UpdateStatus.Idle) {
            viewModel.checkForUpdates(force = false)
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(tokens.background)
    ) {
        EcoDotAmbientBackdrop(isPlaying = tokens.isPlaying, drawBaseBackground = false)
        AdaptiveCenteredBox(maxWidth = 600.dp, modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .displayCutoutPadding()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = SimpIcons.ArrowBack,
                            contentDescription = "Back",
                            tint = tokens.textPrimary
                        )
                    }
                    Text(
                        text = "Updates",
                        color = tokens.textPrimary,
                        fontFamily = poppinsFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 21.sp
                    )
                }

                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 28.dp)
                        .padding(bottom = bottomPad + 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    // Frameless transparent Prism logo over a soft ambient glow (zero box/border mismatch)
                    Box(
                        modifier = Modifier.size(132.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Box(
                            modifier = Modifier
                                .size(120.dp)
                                .background(
                                    Brush.radialGradient(
                                        listOf(
                                            tokens.accent.copy(alpha = 0.22f),
                                            Color.Transparent
                                        )
                                    ),
                                    CircleShape
                                )
                        )
                        Image(
                            painter = painterResource(id = R.drawable.ic_logo_prism_fg),
                            contentDescription = "EcoDot Logo",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.size(116.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    when (val status = updateStatus) {
                        is UpdateStatus.Checking -> {
                            EcoDotLoadingIndicator(
                                color = tokens.accent,
                                modifier = Modifier.size(36.dp)
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = "Checking for updates",
                                color = tokens.textPrimary,
                                fontFamily = poppinsFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 23.sp,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Connecting to EcoDot servers for the latest release.",
                                color = tokens.textSecondary,
                                fontFamily = InterFontFamily,
                                fontSize = 14.sp,
                                lineHeight = 20.sp,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.widthIn(max = 320.dp)
                            )
                        }
                        is UpdateStatus.Available -> {
                            Text(
                                text = "Update Available",
                                color = tokens.accent,
                                fontFamily = InterFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp,
                                letterSpacing = 0.8.sp
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "EcoDot ${status.info.versionName}",
                                color = tokens.textPrimary,
                                fontFamily = poppinsFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 25.sp,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = status.info.changelog.ifBlank {
                                    "A new version with improvements and fixes is ready to install."
                                },
                                color = tokens.textSecondary,
                                fontFamily = InterFontFamily,
                                fontSize = 14.sp,
                                lineHeight = 21.sp,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.widthIn(max = 340.dp)
                            )
                            Spacer(modifier = Modifier.height(26.dp))
                            Button(
                                onClick = { viewModel.downloadUpdate(status.info) },
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = tokens.accent,
                                    contentColor = tokens.onAccent
                                ),
                                modifier = Modifier.fillMaxWidth(0.76f).height(48.dp)
                            ) {
                                Icon(SimpIcons.SystemUpdate, null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Download & Update", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                            }
                        }
                        is UpdateStatus.Downloading -> {
                            Text(
                                text = "Downloading ${status.info?.versionName ?: "update"}",
                                color = tokens.textPrimary,
                                fontFamily = poppinsFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 22.sp,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            LinearProgressIndicator(
                                progress = { status.progress.coerceIn(0f, 1f) },
                                color = tokens.accent,
                                trackColor = tokens.surfaceHighest,
                                modifier = Modifier
                                    .fillMaxWidth(0.8f)
                                    .height(6.dp)
                                    .clip(CircleShape)
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "${(status.progress * 100f).toInt().coerceIn(0, 100)}% complete",
                                color = tokens.textSecondary,
                                fontFamily = InterFontFamily,
                                fontSize = 13.5.sp
                            )
                        }
                        is UpdateStatus.ReadyToInstall -> {
                            Text(
                                text = "Ready to install",
                                color = tokens.accent,
                                fontFamily = InterFontFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp,
                                letterSpacing = 0.8.sp
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "EcoDot ${status.info.versionName}",
                                color = tokens.textPrimary,
                                fontFamily = poppinsFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 24.sp,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(22.dp))
                            Button(
                                onClick = { viewModel.installUpdate(status.apkFile) },
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = tokens.accent,
                                    contentColor = tokens.onAccent
                                ),
                                modifier = Modifier.fillMaxWidth(0.76f).height(48.dp)
                            ) {
                                Text("Install Now", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                            }
                        }
                        else -> {
                            Text(
                                text = "You're all caught up",
                                color = tokens.textPrimary,
                                fontFamily = poppinsFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 25.sp,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "You're on the latest version of EcoDot. We'll notify you as soon as a new update drops.",
                                color = tokens.textSecondary,
                                fontFamily = InterFontFamily,
                                fontSize = 14.sp,
                                lineHeight = 21.sp,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.widthIn(max = 320.dp)
                            )

                            Spacer(modifier = Modifier.height(28.dp))

                            // Clean aligned flat info rows (zero boxed containers)
                            Column(modifier = Modifier.fillMaxWidth().widthIn(max = 340.dp)) {
                                HorizontalDivider(color = tokens.borderSubtle, thickness = 0.6.dp)
                                UpdateMetaRow(label = "Version", value = currentVersionName)
                                HorizontalDivider(color = tokens.borderSubtle, thickness = 0.6.dp)
                                UpdateMetaRow(label = "Build", value = currentVersionCode.toString())
                                HorizontalDivider(color = tokens.borderSubtle, thickness = 0.6.dp)
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 13.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "Status",
                                        color = tokens.textSecondary,
                                        fontFamily = InterFontFamily,
                                        fontSize = 13.5.sp
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = SimpIcons.CheckCircle,
                                            contentDescription = null,
                                            tint = tokens.accent,
                                            modifier = Modifier.size(15.dp)
                                        )
                                        Text(
                                            text = "Up to date",
                                            color = tokens.textPrimary,
                                            fontFamily = InterFontFamily,
                                            fontWeight = FontWeight.Medium,
                                            fontSize = 13.5.sp
                                        )
                                    }
                                }
                                HorizontalDivider(color = tokens.borderSubtle, thickness = 0.6.dp)
                            }

                            Spacer(modifier = Modifier.height(28.dp))

                            OutlinedButton(
                                onClick = { viewModel.checkForUpdates(force = true) },
                                shape = CircleShape,
                                modifier = Modifier.height(46.dp)
                            ) {
                                Icon(
                                    imageVector = SimpIcons.Refresh,
                                    contentDescription = null,
                                    tint = tokens.textPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Check for updates",
                                    color = tokens.textPrimary,
                                    fontFamily = InterFontFamily,
                                    fontWeight = FontWeight.Medium,
                                    fontSize = 14.sp
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun UpdateMetaRow(label: String, value: String) {
    val tokens = LocalEcoDotThemeTokens.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            color = tokens.textSecondary,
            fontFamily = InterFontFamily,
            fontSize = 13.5.sp
        )
        Text(
            text = value,
            color = tokens.textPrimary,
            fontFamily = InterFontFamily,
            fontWeight = FontWeight.Medium,
            fontSize = 13.5.sp
        )
    }
}
