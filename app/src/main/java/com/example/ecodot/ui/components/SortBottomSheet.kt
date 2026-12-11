package com.example.ecodot.ui.components
import com.example.ecodot.ui.theme.SimpIcons
import com.example.ecodot.ui.theme.Check
import com.example.ecodot.ui.theme.Close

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
import com.example.ecodot.ui.theme.InterFontFamily
import com.example.ecodot.ui.theme.LocalEcoDotThemeTokens
import com.example.ecodot.ui.theme.poppinsFamily

enum class LibrarySortOption(val id: String, val label: String) {
    RECENTLY_ADDED("RECENTLY_ADDED", "Recently Added"),
    ALPHABETICAL("ALPHABETICAL", "Alphabetical (A-Z)"),
    RECENTLY_PLAYED("RECENTLY_PLAYED", "Recently Played")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SortBottomSheet(
    currentSort: LibrarySortOption,
    onDismiss: () -> Unit,
    onSelectSort: (LibrarySortOption) -> Unit
) {
    val tokens = LocalEcoDotThemeTokens.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = tokens.surface,
        scrimColor = Color.Black.copy(alpha = 0.65f),
        dragHandle = {
            BottomSheetDefaults.DragHandle(color = tokens.borderStrong)
        },
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Sort by",
                    style = MaterialTheme.typography.titleLarge.copy(fontFamily = poppinsFamily),
                    fontWeight = FontWeight.SemiBold,
                    color = tokens.textPrimary
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        SimpIcons.Close,
                        contentDescription = "Close",
                        tint = tokens.textSecondary
                    )
                }
            }

            LibrarySortOption.entries.forEach { option ->
                val isSelected = option == currentSort
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(if (isSelected) tokens.surfaceElevated else Color.Transparent)
                        .then(
                            if (isSelected) Modifier.border(0.8.dp, tokens.borderSubtle, RoundedCornerShape(14.dp))
                            else Modifier
                        )
                        .clickable {
                            onSelectSort(option)
                            onDismiss()
                        }
                        .padding(horizontal = 14.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = option.label,
                        style = MaterialTheme.typography.bodyLarge.copy(fontFamily = InterFontFamily),
                        fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal,
                        color = if (isSelected) tokens.accent else tokens.textPrimary
                    )

                    if (isSelected) {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(tokens.accent),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                SimpIcons.Check,
                                contentDescription = null,
                                tint = tokens.onAccent,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
