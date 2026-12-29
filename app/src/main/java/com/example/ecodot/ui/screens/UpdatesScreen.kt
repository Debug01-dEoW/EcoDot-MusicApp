package com.example.ecodot.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ecodot.R
import com.example.ecodot.ui.components.AdaptiveCenteredBox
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
        AdaptiveCenteredBox(maxWidth = 640.dp, modifier = Modifier.fillMaxSize()) {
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
                        .padding(horizontal = 24.dp)
                        .padding(bottom = bottomPad + 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(92.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .background(tokens.surfaceElevated)
                            .border(1.dp, tokens.borderSubtle, RoundedCornerShape(24.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_logo_preview_prism),
                            contentDescription = "EcoDot Logo",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.size(64.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    Surface(
                        shape = CircleShape,
                        color = tokens.surfaceElevated
                    ) {
                        Text(
                            text = "EcoDot $currentVersionName · Build $currentVersionCode",
                            color = tokens.textSecondary,
                            fontFamily = InterFontFamily,
                            fontWeight = FontWeight.Medium,
                            fontSize = 12.5.sp,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(24.dp))

                    when (val status = updateStatus) {
                        is UpdateStatus.Checking -> {
                            CircularProgressIndicator(
                                color = tokens.accent,
                                strokeWidth = 2.5.dp,
                                modifier = Modifier.size(30.dp)
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = "Checking for updates…",
                                color = tokens.textPrimary,
                                fontFamily = poppinsFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 20.sp
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "Hang tight while we check for the latest EcoDot release.",
                                color = tokens.textSecondary,
                                fontFamily = InterFontFamily,
                                fontSize = 14.sp,
                                textAlign = TextAlign.Center
                            )
                        }
                        is UpdateStatus.Available -> {
                            Icon(
                                imageVector = SimpIcons.SystemUpdate,
                                contentDescription = null,
                                tint = tokens.accent,
                                modifier = Modifier.size(36.dp)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "EcoDot ${status.info.versionName} is ready",
                                color = tokens.textPrimary,
                                fontFamily = poppinsFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 22.sp,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = status.info.changelog.ifBlank {
                                    "A new version with improvements and fixes is available."
                                },
                                color = tokens.textSecondary,
                                fontFamily = InterFontFamily,
                                fontSize = 14.sp,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(24.dp))
                            Button(
                                onClick = { viewModel.downloadUpdate(status.info) },
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(containerColor = tokens.accent, contentColor = tokens.onAccent),
                                modifier = Modifier.fillMaxWidth(0.8f).height(48.dp)
                            ) {
                                Text("Download & Update", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                            }
                        }
                        is UpdateStatus.Downloading -> {
                            Text(
                                text = "Downloading ${status.info?.versionName ?: "update"}…",
                                color = tokens.textPrimary,
                                fontFamily = poppinsFamily,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 20.sp
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            LinearProgressIndicator(
                                progress = { status.progress.coerceIn(0f, 1f) },
                                color = tokens.accent,
                                trackColor = tokens.surfaceHighest,
                                modifier = Modifier.fillMaxWidth(0.82f).height(6.dp).clip(CircleShape)
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                text = "${(status.progress * 100f).toInt().coerceIn(0, 100)}%",
                                color = tokens.textSecondary,
                                fontFamily = InterFontFamily,
                                fontSize = 13.sp
                            )
                        }
                        is UpdateStatus.ReadyToInstall -> {
                            Icon(
                                imageVector = SimpIcons.SystemUpdate,
                                contentDescription = null,
                                tint = tokens.accent,
                                modifier = Modifier.size(36.dp)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = "Ready to install ${status.info.versionName}",
                                color = tokens.textPrimary,
                                fontFamily = poppinsFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 21.sp,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(20.dp))
                            Button(
                                onClick = { viewModel.installUpdate(status.apkFile) },
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(containerColor = tokens.accent, contentColor = tokens.onAccent),
                                modifier = Modifier.fillMaxWidth(0.8f).height(48.dp)
                            ) {
                                Text("Install Now", fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
                            }
                        }
                        else -> {
                            Icon(
                                imageVector = SimpIcons.CheckCircle,
                                contentDescription = null,
                                tint = tokens.accent,
                                modifier = Modifier.size(40.dp)
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = "You're all caught up",
                                color = tokens.textPrimary,
                                fontFamily = poppinsFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 23.sp,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = "You're running the latest version of EcoDot. We'll notify you as soon as a new update drops.",
                                color = tokens.textSecondary,
                                fontFamily = InterFontFamily,
                                fontSize = 14.5.sp,
                                lineHeight = 21.sp,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(26.dp))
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
                                    text = "Check again",
                                    color = tokens.textPrimary,
                                    fontFamily = InterFontFamily,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
