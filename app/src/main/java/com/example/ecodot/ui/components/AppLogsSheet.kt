package com.example.ecodot.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.example.ecodot.ui.theme.*
import com.example.ecodot.util.AppLogEntry
import com.example.ecodot.util.EcoDotAppLogger
import com.example.ecodot.util.LogCategory
import com.example.ecodot.util.LogSanitizer
import java.io.File

private enum class LogFilter(val label: String) {
    ALL("All"),
    ERRORS("Errors & Crashes"),
    PLAYBACK("Playback & Streams"),
    DOWNLOADS_LYRICS("Downloads & Lyrics")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppLogsBottomSheet(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val tokens = LocalEcoDotThemeTokens.current
    val entries by EcoDotAppLogger.entries.collectAsState()
    val lastCrash by EcoDotAppLogger.lastCrashSummary.collectAsState()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var selectedFilter by remember { mutableStateOf(LogFilter.ALL) }

    val filteredEntries = remember(entries, selectedFilter) {
        val base = when (selectedFilter) {
            LogFilter.ALL -> entries
            LogFilter.ERRORS -> entries.filter { it.level == "E" || it.category == LogCategory.CRASH }
            LogFilter.PLAYBACK -> entries.filter {
                it.category == LogCategory.PLAYBACK || it.category == LogCategory.STREAM
            }
            LogFilter.DOWNLOADS_LYRICS -> entries.filter {
                it.category == LogCategory.DOWNLOAD || it.category == LogCategory.LYRICS || it.category == LogCategory.UPDATE
            }
        }
        base.asReversed()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = tokens.surface,
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(vertical = 12.dp)
                    .width(40.dp)
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(tokens.borderStrong)
            )
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.86f)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Playback & Crash Logs",
                        color = tokens.textPrimary,
                        fontFamily = poppinsFamily,
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 18.sp
                    )
                    Text(
                        text = "${filteredEntries.size} entries · Sanitized locally on device",
                        color = tokens.textSecondary,
                        fontFamily = InterFontFamily,
                        fontSize = 12.sp
                    )
                }
                IconButton(onClick = onDismiss) {
                    Icon(SimpIcons.Close, contentDescription = "Close", tint = tokens.textSecondary)
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Action Buttons (Copy / Share / Clear)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        val report = EcoDotAppLogger.buildExportableReport()
                        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                        clipboard.setPrimaryClip(ClipData.newPlainText("EcoDot Logs", report))
                        Toast.makeText(context, "Diagnostic logs copied", Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = tokens.accent,
                        contentColor = tokens.onAccent
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Copy", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                }
                OutlinedButton(
                    onClick = {
                        runCatching {
                            val exportDir = File(context.cacheDir, "logs").apply { mkdirs() }
                            val file = File(exportDir, "EcoDot_Diagnostics.txt")
                            file.writeText(EcoDotAppLogger.buildExportableReport())
                            val uri = FileProvider.getUriForFile(
                                context,
                                "${context.packageName}.fileprovider",
                                file
                            )
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_STREAM, uri)
                                putExtra(Intent.EXTRA_SUBJECT, "EcoDot Playback & Crash Logs")
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(Intent.createChooser(shareIntent, "Share EcoDot logs"))
                        }.onFailure {
                            Toast.makeText(context, "Unable to export log file", Toast.LENGTH_SHORT).show()
                        }
                    },
                    border = BorderStroke(1.dp, tokens.borderStrong),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(SimpIcons.Share, null, tint = tokens.textPrimary, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Export", color = tokens.textPrimary, fontWeight = FontWeight.Medium, fontSize = 13.sp)
                }
                OutlinedButton(
                    onClick = {
                        EcoDotAppLogger.clearLogs()
                        Toast.makeText(context, "Logs cleared", Toast.LENGTH_SHORT).show()
                    },
                    border = BorderStroke(1.dp, tokens.borderSubtle),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(SimpIcons.DeleteOutline, null, tint = Color(0xFFFF6B6B), modifier = Modifier.size(16.dp))
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Filter Pills
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LogFilter.entries.forEach { filter ->
                    val selected = filter == selectedFilter
                    Surface(
                        onClick = { selectedFilter = filter },
                        shape = CircleShape,
                        color = if (selected) tokens.accent else tokens.surfaceElevated,
                        border = if (selected) null else BorderStroke(0.75.dp, tokens.borderSubtle)
                    ) {
                        Text(
                            text = filter.label,
                            color = if (selected) tokens.onAccent else tokens.textSecondary,
                            fontFamily = InterFontFamily,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            fontSize = 11.5.sp,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            LazyColumn(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                if (!lastCrash.isNullOrBlank()) {
                    item(key = "last_crash_card") {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Color(0xFF3A1214),
                            border = BorderStroke(1.dp, Color(0xFFFF5252).copy(alpha = 0.6f))
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = SimpIcons.ErrorOutline,
                                        contentDescription = null,
                                        tint = Color(0xFFFF7575),
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "Last Uncaught Crash Trace",
                                        color = Color(0xFFFF8A80),
                                        fontFamily = InterFontFamily,
                                        fontWeight = FontWeight.SemiBold,
                                        fontSize = 13.sp
                                    )
                                }
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = lastCrash.orEmpty().take(1200),
                                    color = Color(0xFFFFCDD2),
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.5.sp,
                                    lineHeight = 14.sp
                                )
                            }
                        }
                    }
                }

                if (filteredEntries.isEmpty()) {
                    item(key = "empty_logs") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "No diagnostic events recorded for this filter yet.",
                                color = tokens.textMuted,
                                fontFamily = InterFontFamily,
                                fontSize = 13.sp
                            )
                        }
                    }
                } else {
                    items(filteredEntries) { entry ->
                        LogEntryCard(entry)
                    }
                }
            }
        }
    }
}

@Composable
private fun LogEntryCard(entry: AppLogEntry) {
    val tokens = LocalEcoDotThemeTokens.current
    val badgeColor = when {
        entry.level == "E" || entry.category == LogCategory.CRASH -> Color(0xFFFF5252)
        entry.category == LogCategory.STREAM -> Color(0xFFFFB300)
        entry.category == LogCategory.DOWNLOAD -> Color(0xFF00C853)
        else -> tokens.accent
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(tokens.surfaceElevated)
            .border(0.6.dp, tokens.borderSubtle, RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .padding(top = 4.dp)
                .size(7.dp)
                .clip(CircleShape)
                .background(badgeColor)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = LogSanitizer.formatLine(entry),
            color = tokens.textSecondary,
            fontFamily = FontFamily.Monospace,
            fontSize = 11.sp,
            lineHeight = 15.sp,
            modifier = Modifier.weight(1f)
        )
    }
}
