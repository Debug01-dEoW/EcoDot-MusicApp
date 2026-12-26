package com.example.ecodot.ui.screens

import android.content.Intent
import android.media.audiofx.AudioEffect
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ecodot.domain.model.DEFAULT_EQ_PRESETS
import com.example.ecodot.domain.model.EQ_10_BAND_FREQS_HZ
import com.example.ecodot.domain.model.EqPreset
import com.example.ecodot.domain.model.formatEqFrequencyCompact
import com.example.ecodot.playback.AudioEffectManager
import com.example.ecodot.playback.AutoEqCategory
import com.example.ecodot.playback.AutoEqProfileEntry
import com.example.ecodot.playback.AutoEqRepository
import com.example.ecodot.ui.components.AdaptiveCenteredBox
import com.example.ecodot.ui.components.LocalBottomContentPadding
import com.example.ecodot.ui.theme.Add
import com.example.ecodot.ui.theme.ArrowBack
import com.example.ecodot.ui.theme.Check
import com.example.ecodot.ui.theme.ChevronRight
import com.example.ecodot.ui.theme.Close
import com.example.ecodot.ui.theme.DeleteOutline
import com.example.ecodot.ui.theme.GraphicEq
import com.example.ecodot.ui.theme.Headphones
import com.example.ecodot.ui.theme.InterFontFamily
import com.example.ecodot.ui.theme.KeyboardArrowDown
import com.example.ecodot.ui.theme.LocalEcoDotThemeTokens
import com.example.ecodot.ui.theme.Refresh
import com.example.ecodot.ui.theme.Search
import com.example.ecodot.ui.theme.SettingsEthernet
import com.example.ecodot.ui.theme.SimpIcons
import com.example.ecodot.ui.theme.SurroundSound
import com.example.ecodot.ui.theme.VolumeUp
import com.example.ecodot.ui.theme.poppinsFamily
import com.example.ecodot.ui.viewmodel.MusicViewModel
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * SimpMusic-inspired 10-band Parametric/FixedBand Equalizer with full 8,800+
 * Jaakko Pasanen AutoEq headphone/IEM/TWS database, M3 Expressive Preamp bar,
 * interactive directly-draggable Bezier curve graph, studio Bass Boost, Mid-Side
 * Spatial Surround, ReplayGain Normalize Volume, and compliant System EQ panel.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EqualizerScreen(
    viewModel: MusicViewModel,
    onBack: () -> Unit
) {
    val eqEnabled by viewModel.eqEnabled.collectAsState()
    val eqBands by viewModel.eqBands.collectAsState()
    val eqPreampDb by viewModel.eqPreampDb.collectAsState()
    val selectedAutoEqName by viewModel.selectedAutoEqName.collectAsState()
    val selectedAutoEqSource by viewModel.selectedAutoEqSource.collectAsState()
    val deviceEqSpec by viewModel.deviceEqSpec.collectAsState()
    val customPresets by viewModel.customEqPresets.collectAsState()
    val virtualizerStrength by viewModel.virtualizerStrength.collectAsState()
    val bassBoostStrength by viewModel.bassBoostStrength.collectAsState()
    val normalizeVolume by viewModel.normalizeVolume.collectAsState()
    val selectedPreset by viewModel.selectedEqPreset.collectAsState()

    val tokens = LocalEcoDotThemeTokens.current
    val accent = tokens.accent
    val activeColor = if (eqEnabled) accent else tokens.textMuted.copy(alpha = 0.55f)
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scrollState = rememberScrollState()
    val bottomPad = LocalBottomContentPadding.current

    val systemEqLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) { /* OEM EQ returns cleanly */ }

    var showPresetsSheet by remember { mutableStateOf(false) }
    var showAutoEqSheet by remember { mutableStateOf(false) }
    var showSavePresetDialog by remember { mutableStateOf(false) }
    var presetNameInput by remember { mutableStateOf("") }
    var activeDragBand by remember { mutableStateOf<Int?>(null) }

    val freqsHz = deviceEqSpec.centerFreqsHz.ifEmpty { EQ_10_BAND_FREQS_HZ }
    val bandCount = freqsHz.size
    val minMb = deviceEqSpec.minLevelMb // -1200
    val maxMb = deviceEqSpec.maxLevelMb // +1200
    val bandLevels = remember(eqBands, bandCount) {
        (0 until bandCount).map { eqBands[it] ?: 0 }
    }
    val freqLabels = remember(freqsHz) {
        freqsHz.map(::formatEqFrequencyCompact)
    }

    val cardBg = Color(0xFF1A171E)
    val cardStroke = tokens.borderSubtle.copy(alpha = 0.55f)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(tokens.background)
    ) {
        AdaptiveCenteredBox(
            maxWidth = 760.dp,
            modifier = Modifier
                .fillMaxSize()
                .displayCutoutPadding()
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    .padding(horizontal = 18.dp)
                    .padding(top = 10.dp, bottom = bottomPad + 16.dp)
            ) {
                // ── Top Back Button ──────────────────────────────────────────
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .size(40.dp)
                        .offset(x = (-8).dp)
                ) {
                    Icon(
                        imageVector = SimpIcons.ArrowBack,
                        contentDescription = "Back",
                        tint = tokens.textPrimary
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))

                // ── SimpMusic Header: Title + Subtitle + M3 Switch ───────────
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Equalizer",
                            color = tokens.textPrimary,
                            fontFamily = poppinsFamily,
                            fontSize = 26.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.4).sp
                        )
                        Text(
                            text = "Shape the sound with a ten-band curve",
                            color = tokens.textSecondary,
                            fontFamily = InterFontFamily,
                            fontSize = 13.5.sp
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Switch(
                        checked = eqEnabled,
                        onCheckedChange = { viewModel.toggleEq() },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = tokens.onAccent,
                            checkedTrackColor = accent,
                            uncheckedThumbColor = tokens.textMuted,
                            uncheckedTrackColor = cardBg,
                            uncheckedBorderColor = tokens.borderSubtle
                        )
                    )
                }

                Spacer(modifier = Modifier.height(20.dp))

                // ── Main 10-Band + AutoEq Card ───────────────────────────────
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = cardBg,
                    border = BorderStroke(0.8.dp, cardStroke),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 22.dp)
                    ) {
                        // Presets selector row
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { showPresetsSheet = true }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Presets",
                                color = tokens.textSecondary,
                                fontFamily = InterFontFamily,
                                fontSize = 14.5.sp,
                                modifier = Modifier.width(88.dp)
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Text(
                                    text = selectedPreset.ifBlank { "Flat" },
                                    color = tokens.textPrimary,
                                    fontFamily = poppinsFamily,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(
                                    imageVector = SimpIcons.KeyboardArrowDown,
                                    contentDescription = "Choose preset",
                                    tint = tokens.textPrimary.copy(alpha = 0.85f),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        // AutoEq headphone/IEM selector row
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { showAutoEqSheet = true }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "AutoEq",
                                color = tokens.textSecondary,
                                fontFamily = InterFontFamily,
                                fontSize = 14.5.sp,
                                modifier = Modifier.width(88.dp)
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Column(modifier = Modifier.weight(1f, fill = false)) {
                                    Text(
                                        text = selectedAutoEqName.ifBlank { "Choose headphone" },
                                        color = if (selectedAutoEqName.isNotBlank()) tokens.textPrimary else tokens.textSecondary,
                                        fontFamily = poppinsFamily,
                                        fontSize = 15.5.sp,
                                        fontWeight = if (selectedAutoEqName.isNotBlank()) FontWeight.SemiBold else FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (selectedAutoEqName.isNotBlank() && selectedAutoEqSource.isNotBlank()) {
                                        Text(
                                            text = "Measured by $selectedAutoEqSource",
                                            color = accent.copy(alpha = 0.85f),
                                            fontFamily = InterFontFamily,
                                            fontSize = 11.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(
                                    imageVector = SimpIcons.KeyboardArrowDown,
                                    contentDescription = "Choose headphone or IEM",
                                    tint = tokens.textSecondary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            if (selectedAutoEqName.isNotBlank()) {
                                IconButton(
                                    onClick = { viewModel.clearAutoEqSelection() },
                                    modifier = Modifier.size(32.dp)
                                ) {
                                    Icon(
                                        imageVector = SimpIcons.Close,
                                        contentDescription = "Clear AutoEq",
                                        tint = tokens.textMuted,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(18.dp))

                        // ── M3 Expressive Preamp Bar ─────────────────────────
                        Text(
                            text = "Preamp",
                            color = tokens.textSecondary,
                            fontFamily = InterFontFamily,
                            fontSize = 14.sp
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ExpressivePillBarSlider(
                                value = eqPreampDb,
                                valueRange = -12f..12f,
                                enabled = eqEnabled,
                                accentColor = activeColor,
                                trackColor = Color(0xFF332D3B),
                                onValueChange = { viewModel.setEqPreampDb(it) },
                                modifier = Modifier
                                    .weight(1f)
                                    .height(34.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            val preampFormatted = if (eqPreampDb % 1f == 0f) {
                                "${eqPreampDb.toInt()} dB"
                            } else {
                                String.format(java.util.Locale.US, "%.1f dB", eqPreampDb)
                            }
                            Text(
                                text = preampFormatted,
                                color = tokens.textSecondary,
                                fontFamily = InterFontFamily,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                textAlign = TextAlign.End,
                                modifier = Modifier.width(54.dp)
                            )
                        }

                        Spacer(modifier = Modifier.height(22.dp))

                        // ── Interactive 10-Band Bezier Curve Graph ───────────
                        AnimatedVisibility(
                            visible = activeDragBand != null,
                            enter = fadeIn(),
                            exit = fadeOut()
                        ) {
                            val idx = activeDragBand ?: 0
                            val freqText = freqLabels.getOrElse(idx) { "" }
                            val gainDb = (bandLevels.getOrElse(idx) { 0 }) / 100f
                            val sign = if (gainDb > 0f) "+" else ""
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 6.dp),
                                horizontalArrangement = Arrangement.Center
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = accent.copy(alpha = 0.2f),
                                    border = BorderStroke(0.7.dp, accent.copy(alpha = 0.5f))
                                ) {
                                    Text(
                                        text = "${freqText} Hz  ·  ${sign}${String.format(java.util.Locale.US, "%.1f", gainDb)} dB",
                                        color = accent,
                                        fontFamily = InterFontFamily,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(236.dp)
                        ) {
                            // Y-Axis Labels (+12dB / -12dB)
                            Column(
                                modifier = Modifier
                                    .width(42.dp)
                                    .fillMaxHeight()
                                    .padding(vertical = 8.dp),
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "+${maxMb / 100}dB",
                                    color = tokens.textSecondary,
                                    fontFamily = InterFontFamily,
                                    fontSize = 11.5.sp
                                )
                                Text(
                                    text = "${minMb / 100}dB",
                                    color = tokens.textSecondary,
                                    fontFamily = InterFontFamily,
                                    fontSize = 11.5.sp
                                )
                            }

                            // Directly-draggable 10-band spline canvas
                            InteractiveTenBandCurveCanvas(
                                bandLevelsMb = bandLevels,
                                minLevelMb = minMb,
                                maxLevelMb = maxMb,
                                enabled = eqEnabled,
                                accentColor = activeColor,
                                activeBandIndex = activeDragBand,
                                onBandDragStart = { idx -> activeDragBand = idx },
                                onBandDragEnd = { activeDragBand = null },
                                onBandChange = { idx, mb ->
                                    if (!eqEnabled) viewModel.toggleEq()
                                    viewModel.setEqBand(idx, mb)
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))

                        // X-Axis Octave Frequency Labels (31 .. 16k)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 42.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            freqLabels.forEachIndexed { idx, label ->
                                val isActive = activeDragBand == idx
                                Text(
                                    text = label,
                                    color = if (isActive) accent else tokens.textSecondary,
                                    fontFamily = InterFontFamily,
                                    fontSize = 11.sp,
                                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(22.dp))

                        // Bottom action pills (Save Preset + Reset matching screenshot)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    presetNameInput = ""
                                    showSavePresetDialog = true
                                },
                                colors = ButtonDefaults.filledTonalButtonColors(
                                    containerColor = accent.copy(alpha = 0.14f),
                                    contentColor = accent
                                ),
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp)
                            ) {
                                Icon(
                                    imageVector = SimpIcons.Add,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Save Preset",
                                    fontFamily = InterFontFamily,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }

                            OutlinedButton(
                                onClick = {
                                    viewModel.resetEqToFlat()
                                    Toast.makeText(context, "Equalizer reset to flat", Toast.LENGTH_SHORT).show()
                                },
                                shape = CircleShape,
                                border = BorderStroke(1.dp, tokens.borderSubtle),
                                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 10.dp)
                            ) {
                                Text(
                                    text = "Reset",
                                    color = tokens.textPrimary,
                                    fontFamily = poppinsFamily,
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // ── Studio Effects Card (Bass Boost + Spatial Surround) ──────
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = cardBg,
                    border = BorderStroke(0.8.dp, cardStroke),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 18.dp),
                        verticalArrangement = Arrangement.spacedBy(18.dp)
                    ) {
                        StudioSliderRow(
                            icon = SimpIcons.GraphicEq,
                            title = "Bass Boost",
                            subtitle = "82 Hz studio low-shelf (wired & BT)",
                            strength = bassBoostStrength,
                            enabled = eqEnabled,
                            accentColor = activeColor,
                            onChange = { viewModel.setBassBoostStrength(it) }
                        )
                        HorizontalDivider(color = cardStroke)
                        StudioSliderRow(
                            icon = SimpIcons.SurroundSound,
                            title = "Spatial Surround",
                            subtitle = "Mid-Side soundstage widener (wired & BT)",
                            strength = virtualizerStrength,
                            enabled = eqEnabled,
                            accentColor = activeColor,
                            onChange = { viewModel.setVirtualizerStrength(it) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // ── Normalize Volume & System Equalizer Panel ────────────────
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = cardBg,
                    border = BorderStroke(0.8.dp, cardStroke),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { viewModel.setNormalizeVolume(!normalizeVolume) }
                                .padding(horizontal = 18.dp, vertical = 15.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(activeColor.copy(alpha = 0.14f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = SimpIcons.VolumeUp,
                                    contentDescription = null,
                                    tint = activeColor,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Normalize Volume",
                                    color = tokens.textPrimary,
                                    fontFamily = InterFontFamily,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = "Real-time −14 dBFS leveling & soft limiter",
                                    color = tokens.textSecondary,
                                    fontFamily = InterFontFamily,
                                    fontSize = 12.sp
                                )
                            }
                            Switch(
                                checked = normalizeVolume,
                                onCheckedChange = { viewModel.setNormalizeVolume(it) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = tokens.onAccent,
                                    checkedTrackColor = accent,
                                    uncheckedThumbColor = tokens.textMuted,
                                    uncheckedTrackColor = cardBg,
                                    uncheckedBorderColor = tokens.borderSubtle
                                )
                            )
                        }

                        HorizontalDivider(
                            color = cardStroke,
                            modifier = Modifier.padding(horizontal = 18.dp)
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    val sid = AudioEffectManager.activeAudioSessionId
                                    if (sid == 0) {
                                        Toast.makeText(
                                            context,
                                            "Play a song first so the system equalizer can attach",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    } else {
                                        AudioEffectManager.broadcastOpenSession(context, sid)
                                    }
                                    val panelIntent = Intent(AudioEffect.ACTION_DISPLAY_AUDIO_EFFECT_CONTROL_PANEL).apply {
                                        putExtra(AudioEffect.EXTRA_PACKAGE_NAME, context.packageName)
                                        putExtra(AudioEffect.EXTRA_CONTENT_TYPE, AudioEffect.CONTENT_TYPE_MUSIC)
                                        if (sid != 0) putExtra(AudioEffect.EXTRA_AUDIO_SESSION, sid)
                                    }
                                    try {
                                        systemEqLauncher.launch(panelIntent)
                                    } catch (_: Exception) {
                                        runCatching {
                                            context.startActivity(Intent(Settings.ACTION_SOUND_SETTINGS))
                                        }.onFailure {
                                            Toast.makeText(context, "Device equalizer not found", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                                .padding(horizontal = 18.dp, vertical = 15.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(38.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(tokens.surfaceElevated),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = SimpIcons.SettingsEthernet,
                                    contentDescription = null,
                                    tint = tokens.textPrimary.copy(alpha = 0.85f),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(14.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "System Equalizer Panel",
                                    color = tokens.textPrimary,
                                    fontFamily = InterFontFamily,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    text = "Open OEM Dolby / MusicFX / SoundAlive",
                                    color = tokens.textSecondary,
                                    fontFamily = InterFontFamily,
                                    fontSize = 12.sp
                                )
                            }
                            Icon(
                                imageVector = SimpIcons.ChevronRight,
                                contentDescription = null,
                                tint = tokens.textMuted,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
        }
    }

    // ── Presets Bottom Sheet ─────────────────────────────────────────────────
    if (showPresetsSheet) {
        ModalBottomSheet(
            onDismissRequest = { showPresetsSheet = false },
            containerColor = Color(0xFF1E1B22)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp)
            ) {
                Text(
                    text = "EQ Presets",
                    color = tokens.textPrimary,
                    fontFamily = poppinsFamily,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(10.dp))
                LazyColumn(
                    modifier = Modifier.heightIn(max = 420.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (customPresets.isNotEmpty()) {
                        item {
                            Text(
                                text = "SAVED CUSTOM",
                                color = tokens.textMuted,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                letterSpacing = 1.sp,
                                modifier = Modifier.padding(top = 6.dp, bottom = 4.dp)
                            )
                        }
                        items(customPresets, key = { "c_${it.name}" }) { preset ->
                            PresetSheetRow(
                                preset = preset,
                                selected = selectedPreset == preset.name,
                                accentColor = accent,
                                onSelect = {
                                    if (!eqEnabled) viewModel.toggleEq()
                                    viewModel.applyEqPreset(preset)
                                    showPresetsSheet = false
                                },
                                onDelete = { viewModel.deleteCustomEqPreset(preset.name) }
                            )
                        }
                    }
                    item {
                        Text(
                            text = "BUILT-IN 10-BAND PROFILES",
                            color = tokens.textMuted,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 1.sp,
                            modifier = Modifier.padding(top = 10.dp, bottom = 4.dp)
                        )
                    }
                    items(DEFAULT_EQ_PRESETS, key = { "b_${it.name}" }) { preset ->
                        PresetSheetRow(
                            preset = preset,
                            selected = selectedPreset == preset.name,
                            accentColor = accent,
                            onSelect = {
                                if (!eqEnabled) viewModel.toggleEq()
                                viewModel.applyEqPreset(preset)
                                showPresetsSheet = false
                            },
                            onDelete = null
                        )
                    }
                }
            }
        }
    }

    // ── AutoEq 8,800+ Headphone / IEM / TWS Search Sheet ─────────────────────
    if (showAutoEqSheet) {
        AutoEqPickerBottomSheet(
            accentColor = accent,
            selectedName = selectedAutoEqName,
            onDismiss = { showAutoEqSheet = false },
            onSelectProfile = { entry, onDone ->
                scope.launch {
                    val curve = AutoEqRepository.fetchCurve(entry)
                    onDone()
                    if (curve != null) {
                        viewModel.applyAutoEqCurve(curve)
                        Toast.makeText(
                            context,
                            "Applied ${curve.name} (${String.format(java.util.Locale.US, "%.1f", curve.preampDb)} dB preamp)",
                            Toast.LENGTH_SHORT
                        ).show()
                        showAutoEqSheet = false
                    } else {
                        Toast.makeText(
                            context,
                            "Could not load AutoEq curve — check connection",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            }
        )
    }

    // ── Save Custom Preset Dialog ────────────────────────────────────────────
    if (showSavePresetDialog) {
        AlertDialog(
            onDismissRequest = { showSavePresetDialog = false },
            containerColor = Color(0xFF231F29),
            titleContentColor = tokens.textPrimary,
            textContentColor = tokens.textSecondary,
            title = { Text("Save Custom Preset", fontFamily = poppinsFamily, fontWeight = FontWeight.SemiBold) },
            text = {
                OutlinedTextField(
                    value = presetNameInput,
                    onValueChange = { if (it.length <= 28) presetNameInput = it },
                    singleLine = true,
                    placeholder = { Text("e.g. My IEM Tune", color = tokens.textMuted) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = tokens.textPrimary,
                        unfocusedTextColor = tokens.textPrimary,
                        focusedBorderColor = accent,
                        unfocusedBorderColor = tokens.borderSubtle,
                        cursorColor = accent
                    ),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        val trimmed = presetNameInput.trim()
                        if (trimmed.isNotEmpty()) {
                            viewModel.saveCustomEqPreset(trimmed)
                            showSavePresetDialog = false
                            Toast.makeText(context, "Saved preset \"$trimmed\"", Toast.LENGTH_SHORT).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = accent, contentColor = tokens.onAccent)
                ) {
                    Text("Save", fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSavePresetDialog = false }) {
                    Text("Cancel", color = tokens.textSecondary)
                }
            }
        )
    }
}

@Composable
private fun PresetSheetRow(
    preset: EqPreset,
    selected: Boolean,
    accentColor: Color,
    onSelect: () -> Unit,
    onDelete: (() -> Unit)?
) {
    val tokens = LocalEcoDotThemeTokens.current
    Surface(
        onClick = onSelect,
        shape = RoundedCornerShape(14.dp),
        color = if (selected) accentColor.copy(alpha = 0.14f) else Color.Transparent,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = preset.name,
                    color = if (selected) accentColor else tokens.textPrimary,
                    fontFamily = InterFontFamily,
                    fontSize = 15.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                )
                Text(
                    text = preset.description,
                    color = tokens.textSecondary,
                    fontFamily = InterFontFamily,
                    fontSize = 12.sp
                )
            }
            if (onDelete != null) {
                IconButton(onClick = onDelete, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = SimpIcons.DeleteOutline,
                        contentDescription = "Delete preset",
                        tint = tokens.textMuted,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            if (selected) {
                Icon(
                    imageVector = SimpIcons.Check,
                    contentDescription = null,
                    tint = accentColor,
                    modifier = Modifier.size(19.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AutoEqPickerBottomSheet(
    accentColor: Color,
    selectedName: String,
    onDismiss: () -> Unit,
    onSelectProfile: (AutoEqProfileEntry, () -> Unit) -> Unit
) {
    val context = LocalContext.current
    val tokens = LocalEcoDotThemeTokens.current
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(AutoEqCategory.ALL) }
    var allProfiles by remember { mutableStateOf(AutoEqRepository.FEATURED_PROFILES) }
    var isLoadingIndex by remember { mutableStateOf(true) }
    var fetchingPath by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        allProfiles = AutoEqRepository.loadIndex(context)
        isLoadingIndex = false
    }

    val filtered = remember(allProfiles, query, category) {
        allProfiles.asSequence()
            .filter { entry -> category == AutoEqCategory.ALL || entry.category == category }
            .filter { entry -> AutoEqRepository.matchesSearch(entry, query) }
            .take(500)
            .toList()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = Color(0xFF1E1B22)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.84f)
                .padding(horizontal = 18.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "AutoEq Profiles",
                        color = tokens.textPrimary,
                        fontFamily = poppinsFamily,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = when {
                            isLoadingIndex -> "Syncing full 8,850+ AutoEq database…"
                            allProfiles.size <= 50 -> "Showing ${allProfiles.size} offline profiles · tap refresh"
                            else -> "${allProfiles.size} headphones, TWS & IEMs"
                        },
                        color = tokens.textSecondary,
                        fontFamily = InterFontFamily,
                        fontSize = 12.sp
                    )
                }
                if (isLoadingIndex) {
                    CircularProgressIndicator(
                        color = accentColor,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(20.dp)
                    )
                } else {
                    IconButton(
                        onClick = {
                            isLoadingIndex = true
                            scope.launch {
                                allProfiles = AutoEqRepository.loadIndex(context, forceRefresh = true)
                                isLoadingIndex = false
                            }
                        },
                        modifier = Modifier.size(36.dp)
                    ) {
                        Icon(
                            imageVector = SimpIcons.Refresh,
                            contentDescription = "Refresh AutoEq database",
                            tint = accentColor,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                placeholder = {
                    Text("Search Sony, Moondrop, AirPods, HD 650…", color = tokens.textMuted, fontSize = 13.5.sp)
                },
                leadingIcon = {
                    Icon(SimpIcons.Search, contentDescription = null, tint = tokens.textSecondary, modifier = Modifier.size(18.dp))
                },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { query = "" }) {
                            Icon(SimpIcons.Close, contentDescription = "Clear", tint = tokens.textMuted, modifier = Modifier.size(18.dp))
                        }
                    }
                },
                shape = CircleShape,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = tokens.textPrimary,
                    unfocusedTextColor = tokens.textPrimary,
                    focusedBorderColor = accentColor,
                    unfocusedBorderColor = tokens.borderSubtle,
                    focusedContainerColor = Color(0xFF151219),
                    unfocusedContainerColor = Color(0xFF151219)
                ),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(10.dp))

            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(AutoEqCategory.entries) { cat ->
                    val isSelected = category == cat
                    FilterChip(
                        selected = isSelected,
                        onClick = { category = cat },
                        label = {
                            Text(
                                text = cat.label,
                                fontFamily = InterFontFamily,
                                fontSize = 12.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                            )
                        },
                        shape = CircleShape,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = accentColor.copy(alpha = 0.2f),
                            selectedLabelColor = accentColor
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                if (filtered.isEmpty()) {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 36.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "No matching headphones or IEMs found",
                                color = tokens.textMuted,
                                fontFamily = InterFontFamily,
                                fontSize = 13.5.sp
                            )
                        }
                    }
                } else {
                    items(filtered, key = { it.relativePath }) { entry ->
                        val isBusy = fetchingPath == entry.relativePath
                        val isSelected = selectedName == entry.name
                        Surface(
                            onClick = {
                                if (fetchingPath == null) {
                                    fetchingPath = entry.relativePath
                                    onSelectProfile(entry) { fetchingPath = null }
                                }
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = if (isSelected) accentColor.copy(alpha = 0.14f) else Color.Transparent,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .clip(CircleShape)
                                        .background(Color(0xFF2B2632)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = SimpIcons.Headphones,
                                        contentDescription = null,
                                        tint = if (isSelected) accentColor else tokens.textSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = entry.name,
                                        color = if (isSelected) accentColor else tokens.textPrimary,
                                        fontFamily = InterFontFamily,
                                        fontSize = 14.sp,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = entry.source,
                                        color = tokens.textMuted,
                                        fontFamily = InterFontFamily,
                                        fontSize = 11.5.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                when {
                                    isBusy -> CircularProgressIndicator(
                                        color = accentColor,
                                        strokeWidth = 2.dp,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    isSelected -> Icon(
                                        imageVector = SimpIcons.Check,
                                        contentDescription = null,
                                        tint = accentColor,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Thick M3 Expressive Preamp / Effect bar with rounded pill active segment,
 * slim vertical indicator thumb, and subtle end dot — matching the SimpMusic screenshot.
 */
@Composable
private fun ExpressivePillBarSlider(
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    enabled: Boolean,
    accentColor: Color,
    trackColor: Color,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val fraction = ((value - valueRange.start) / (valueRange.endInclusive - valueRange.start))
        .coerceIn(0f, 1f)

    fun dispatchX(x: Float, width: Float) {
        val ratio = (x / width.coerceAtLeast(1f)).coerceIn(0f, 1f)
        val mapped = valueRange.start + ratio * (valueRange.endInclusive - valueRange.start)
        onValueChange(mapped)
    }

    Canvas(
        modifier = modifier
            .pointerInput(enabled, valueRange) {
                detectTapGestures { offset ->
                    if (enabled) dispatchX(offset.x, size.width.toFloat())
                }
            }
            .pointerInput(enabled, valueRange) {
                detectHorizontalDragGestures { change, _ ->
                    if (enabled) {
                        change.consume()
                        dispatchX(change.position.x, size.width.toFloat())
                    }
                }
            }
    ) {
        val barH = 15.dp.toPx()
        val barTop = (size.height - barH) / 2f
        val thumbW = 3.5.dp.toPx()
        val thumbGap = 7.dp.toPx()
        val thumbX = (size.width * fraction).coerceIn(thumbW / 2f, size.width - thumbW / 2f)

        // Active left thick pill
        val activeRight = (thumbX - thumbGap).coerceAtLeast(0f)
        if (activeRight > 2f) {
            drawRoundRect(
                color = if (enabled) accentColor else accentColor.copy(alpha = 0.4f),
                topLeft = Offset(0f, barTop),
                size = Size(activeRight, barH),
                cornerRadius = CornerRadius(barH / 2f, barH / 2f)
            )
        }

        // Inactive right thick pill + end dot
        val inactiveLeft = (thumbX + thumbGap).coerceAtMost(size.width)
        val inactiveW = (size.width - inactiveLeft).coerceAtLeast(0f)
        if (inactiveW > 2f) {
            drawRoundRect(
                color = trackColor,
                topLeft = Offset(inactiveLeft, barTop),
                size = Size(inactiveW, barH),
                cornerRadius = CornerRadius(barH / 2f, barH / 2f)
            )
            drawCircle(
                color = if (enabled) accentColor else accentColor.copy(alpha = 0.35f),
                radius = 2.4.dp.toPx(),
                center = Offset(size.width - barH * 0.55f, size.height / 2f)
            )
        }

        // Vertical capsule thumb bar
        drawRoundRect(
            color = if (enabled) accentColor else accentColor.copy(alpha = 0.5f),
            topLeft = Offset(thumbX - thumbW / 2f, 2.dp.toPx()),
            size = Size(thumbW, size.height - 4.dp.toPx()),
            cornerRadius = CornerRadius(thumbW / 2f, thumbW / 2f)
        )
    }
}

/**
 * Interactive 10-band smooth Bezier spline EQ curve with vertical guide lines,
 * glowing circular pins, gradient area fill, and live touch-drag sculpting.
 */
@Composable
private fun InteractiveTenBandCurveCanvas(
    bandLevelsMb: List<Int>,
    minLevelMb: Int,
    maxLevelMb: Int,
    enabled: Boolean,
    accentColor: Color,
    activeBandIndex: Int?,
    onBandDragStart: (Int) -> Unit,
    onBandDragEnd: () -> Unit,
    onBandChange: (Int, Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val count = bandLevelsMb.size.coerceAtLeast(2)
    val rangeSpan = (maxLevelMb - minLevelMb).toFloat().coerceAtLeast(1f)
    val padTop = 10.dp
    val padBottom = 10.dp

    fun updateAt(pos: Offset, width: Float, height: Float, padTopPx: Float, padBottomPx: Float) {
        val usableH = (height - padTopPx - padBottomPx).coerceAtLeast(1f)
        val bandIdx = ((pos.x / width.coerceAtLeast(1f)) * (count - 1))
            .roundToInt()
            .coerceIn(0, count - 1)
        val yNorm = 1f - ((pos.y - padTopPx) / usableH).coerceIn(0f, 1f)
        val mb = (minLevelMb + yNorm * rangeSpan)
            .roundToInt()
            .coerceIn(minLevelMb, maxLevelMb)
        onBandDragStart(bandIdx)
        onBandChange(bandIdx, mb)
    }

    Canvas(
        modifier = modifier
            .pointerInput(count, minLevelMb, maxLevelMb) {
                detectTapGestures { offset ->
                    updateAt(offset, size.width.toFloat(), size.height.toFloat(), padTop.toPx(), padBottom.toPx())
                    onBandDragEnd()
                }
            }
            .pointerInput(count, minLevelMb, maxLevelMb) {
                detectDragGestures(
                    onDragStart = { offset ->
                        updateAt(offset, size.width.toFloat(), size.height.toFloat(), padTop.toPx(), padBottom.toPx())
                    },
                    onDragEnd = { onBandDragEnd() },
                    onDragCancel = { onBandDragEnd() },
                    onDrag = { change, _ ->
                        change.consume()
                        updateAt(change.position, size.width.toFloat(), size.height.toFloat(), padTop.toPx(), padBottom.toPx())
                    }
                )
            }
    ) {
        val padTopPx = padTop.toPx()
        val padBottomPx = padBottom.toPx()
        val usableH = (size.height - padTopPx - padBottomPx).coerceAtLeast(1f)
        val stepX = if (count > 1) size.width / (count - 1).toFloat() else size.width
        val zeroY = padTopPx + usableH * ((maxLevelMb.toFloat()) / rangeSpan)

        // Subtle horizontal 0 dB baseline
        drawLine(
            color = Color.White.copy(alpha = 0.14f),
            start = Offset(0f, zeroY),
            end = Offset(size.width, zeroY),
            strokeWidth = 1.dp.toPx()
        )

        // Vertical guide lines at each octave frequency
        for (i in 0 until count) {
            val x = i * stepX
            drawLine(
                color = if (activeBandIndex == i) accentColor.copy(alpha = 0.35f) else Color.White.copy(alpha = 0.09f),
                start = Offset(x, padTopPx),
                end = Offset(x, size.height - padBottomPx),
                strokeWidth = 1.dp.toPx()
            )
        }

        val points = bandLevelsMb.mapIndexed { i, mb ->
            val norm = ((mb - minLevelMb).toFloat() / rangeSpan).coerceIn(0f, 1f)
            Offset(
                x = i * stepX,
                y = padTopPx + usableH * (1f - norm)
            )
        }

        val splinePath = Path().apply {
            moveTo(points.first().x, points.first().y)
            for (i in 0 until points.size - 1) {
                val p0 = points[i]
                val p1 = points[i + 1]
                val midX = (p0.x + p1.x) / 2f
                cubicTo(midX, p0.y, midX, p1.y, p1.x, p1.y)
            }
        }

        val fillPath = Path().apply {
            addPath(splinePath)
            lineTo(points.last().x, size.height - padBottomPx)
            lineTo(points.first().x, size.height - padBottomPx)
            close()
        }

        val fillAlpha = if (enabled) 0.34f else 0.12f
        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(
                    accentColor.copy(alpha = fillAlpha),
                    accentColor.copy(alpha = 0.04f)
                ),
                startY = padTopPx,
                endY = size.height - padBottomPx
            )
        )

        drawPath(
            path = splinePath,
            color = if (enabled) accentColor else accentColor.copy(alpha = 0.45f),
            style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )

        // Glowing band control pins
        points.forEachIndexed { idx, pt ->
            val isActive = activeBandIndex == idx
            if (isActive) {
                drawCircle(
                    color = accentColor.copy(alpha = 0.28f),
                    radius = 12.dp.toPx(),
                    center = pt
                )
            }
            drawCircle(
                color = if (enabled) accentColor else accentColor.copy(alpha = 0.5f),
                radius = if (isActive) 5.5.dp.toPx() else 3.8.dp.toPx(),
                center = pt
            )
        }
    }
}

@Composable
private fun StudioSliderRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    strength: Int,
    enabled: Boolean,
    accentColor: Color,
    onChange: (Int) -> Unit
) {
    val tokens = LocalEcoDotThemeTokens.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(accentColor.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = accentColor, modifier = Modifier.size(19.dp))
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    color = tokens.textPrimary,
                    fontFamily = InterFontFamily,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = subtitle,
                    color = tokens.textSecondary,
                    fontFamily = InterFontFamily,
                    fontSize = 11.5.sp
                )
            }
            Text(
                text = "${(strength / 10)}%",
                color = if (enabled) accentColor else tokens.textMuted,
                fontFamily = InterFontFamily,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        ExpressivePillBarSlider(
            value = strength.toFloat(),
            valueRange = 0f..1000f,
            enabled = enabled,
            accentColor = accentColor,
            trackColor = Color(0xFF332D3B),
            onValueChange = { onChange(it.roundToInt()) },
            modifier = Modifier
                .fillMaxWidth()
                .height(30.dp)
        )
    }
}
