package com.example.ecodot.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas as AndroidCanvas
import android.graphics.ColorMatrix as AndroidColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.BitmapDrawable
import android.media.ExifInterface
import android.net.Uri
import android.view.HapticFeedbackConstants
import android.widget.Toast
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.imageLoader
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.example.ecodot.ui.theme.Close
import com.example.ecodot.ui.theme.Crop
import com.example.ecodot.ui.theme.InterFontFamily
import com.example.ecodot.ui.theme.LocalEcoDotThemeTokens
import com.example.ecodot.ui.theme.Refresh
import com.example.ecodot.ui.theme.RotateRight
import com.example.ecodot.ui.theme.SimpIcons
import com.example.ecodot.ui.theme.Tune
import com.example.ecodot.ui.theme.poppinsFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import kotlin.math.roundToInt

private const val COVER_MIN_ZOOM = 1f
private const val COVER_MAX_ZOOM = 4f
private const val COVER_OUTPUT_SIZE = 1024

private enum class CoverAdjustTab(val label: String) {
    CROP("Crop"),
    ADJUST("Adjust")
}

private data class CoverCropLayout(
    val drawnWidth: Float,
    val drawnHeight: Float,
    val imageLeft: Float,
    val imageTop: Float,
    val clampedOffsetX: Float,
    val clampedOffsetY: Float
)

private fun computeCoverCropLayout(
    sourceWidth: Int,
    sourceHeight: Int,
    boxSize: Float,
    zoom: Float,
    offsetX: Float,
    offsetY: Float
): CoverCropLayout {
    val safeW = sourceWidth.coerceAtLeast(1).toFloat()
    val safeH = sourceHeight.coerceAtLeast(1).toFloat()
    val baseScale = maxOf(boxSize / safeW, boxSize / safeH)
    val scale = baseScale * zoom.coerceIn(COVER_MIN_ZOOM, COVER_MAX_ZOOM)
    val drawnW = safeW * scale
    val drawnH = safeH * scale
    val maxPanX = ((drawnW - boxSize) * 0.5f).coerceAtLeast(0f)
    val maxPanY = ((drawnH - boxSize) * 0.5f).coerceAtLeast(0f)
    val clampedX = offsetX.coerceIn(-maxPanX, maxPanX)
    val clampedY = offsetY.coerceIn(-maxPanY, maxPanY)
    return CoverCropLayout(
        drawnWidth = drawnW,
        drawnHeight = drawnH,
        imageLeft = (boxSize - drawnW) * 0.5f + clampedX,
        imageTop = (boxSize - drawnH) * 0.5f + clampedY,
        clampedOffsetX = clampedX,
        clampedOffsetY = clampedY
    )
}

private fun buildToneColorMatrix(
    brightnessPercent: Float,
    contrastPercent: Float,
    saturationPercent: Float
): AndroidColorMatrix {
    val saturation = (1f + saturationPercent / 100f).coerceIn(0f, 1.8f)
    val contrast = (1f + contrastPercent / 100f).coerceIn(0.5f, 1.6f)
    val brightnessOffset = (brightnessPercent / 100f) * 100f

    val satMatrix = AndroidColorMatrix().apply { setSaturation(saturation) }
    val translate = 128f * (1f - contrast) + brightnessOffset
    val toneMatrix = AndroidColorMatrix(
        floatArrayOf(
            contrast, 0f, 0f, 0f, translate,
            0f, contrast, 0f, 0f, translate,
            0f, 0f, contrast, 0f, translate,
            0f, 0f, 0f, 1f, 0f
        )
    )
    satMatrix.postConcat(toneMatrix)
    return satMatrix
}

/**
 * Full-screen square cover photo adjuster for playlists, Downloads, and Liked Songs.
 * Supports pinch-to-zoom, drag/pan, double-tap zoom, 90° rotation, horizontal flip,
 * and live Brightness / Contrast / Saturation adjustments baked directly into the saved JPEG.
 */
@Composable
fun CoverPhotoAdjustDialog(
    sourceModel: String,
    onDismiss: () -> Unit,
    onApply: (savedFileUri: String) -> Unit
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val tokens = LocalEcoDotThemeTokens.current

    var baseBitmap by remember(sourceModel) { mutableStateOf<Bitmap?>(null) }
    var loadError by remember(sourceModel) { mutableStateOf(false) }
    var isSaving by remember { mutableStateOf(false) }

    var activeTab by remember { mutableStateOf(CoverAdjustTab.CROP) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var panOffset by remember { mutableStateOf(Offset.Zero) }
    var rotationDeg by remember { mutableIntStateOf(0) }
    var flipHorizontal by remember { mutableStateOf(false) }
    var brightness by remember { mutableFloatStateOf(0f) }   // -40..+40
    var contrast by remember { mutableFloatStateOf(0f) }     // -40..+40
    var saturation by remember { mutableFloatStateOf(0f) }   // -100..+60
    var boxSize by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(sourceModel) {
        loadError = false
        val loaded = withContext(Dispatchers.IO) {
            loadEditableBitmap(context, sourceModel)
        }
        if (loaded != null) {
            baseBitmap = loaded
        } else {
            loadError = true
        }
    }

    // Transform bitmap only when rotation or horizontal flip changes
    val transformedBitmap = remember(baseBitmap, rotationDeg, flipHorizontal) {
        val src = baseBitmap ?: return@remember null
        if (rotationDeg == 0 && !flipHorizontal) return@remember src
        val matrix = Matrix().apply {
            if (flipHorizontal) postScale(-1f, 1f)
            if (rotationDeg != 0) postRotate(rotationDeg.toFloat())
        }
        runCatching {
            Bitmap.createBitmap(src, 0, 0, src.width, src.height, matrix, true)
        }.getOrDefault(src)
    }

    val previewImage = remember(transformedBitmap) {
        transformedBitmap?.asImageBitmap()
    }

    val androidMatrix = remember(brightness, contrast, saturation) {
        buildToneColorMatrix(brightness, contrast, saturation)
    }
    val composeColorFilter = remember(androidMatrix) {
        ColorFilter.colorMatrix(ColorMatrix(androidMatrix.array))
    }

    val isModified = zoom != 1f || panOffset != Offset.Zero || rotationDeg != 0 ||
        flipHorizontal || brightness != 0f || contrast != 0f || saturation != 0f

    Dialog(
        onDismissRequest = { if (!isSaving) onDismiss() },
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(tokens.background)
                .statusBarsPadding()
                .navigationBarsPadding()
                .displayCutoutPadding(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(58.dp)
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(enabled = !isSaving, onClick = onDismiss) {
                    Icon(
                        imageVector = SimpIcons.Close,
                        contentDescription = "Cancel",
                        tint = Color.White
                    )
                }

                Text(
                    text = "Adjust cover",
                    fontFamily = poppinsFamily,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White
                )

                Button(
                    enabled = transformedBitmap != null && !isSaving && boxSize > 0f,
                    onClick = {
                        val bmp = transformedBitmap ?: return@Button
                        if (boxSize <= 0f) return@Button
                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                        isSaving = true
                        scope.launch {
                            val savedUri = withContext(Dispatchers.IO) {
                                saveAdjustedCover(
                                    context = context,
                                    source = bmp,
                                    boxSize = boxSize,
                                    zoom = zoom,
                                    offsetX = panOffset.x,
                                    offsetY = panOffset.y,
                                    colorMatrix = androidMatrix
                                )
                            }
                            isSaving = false
                            if (savedUri != null) {
                                onApply(savedUri)
                            } else {
                                Toast.makeText(context, "Could not save cover photo", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = tokens.accent,
                        contentColor = tokens.onAccent,
                        disabledContainerColor = Color.White.copy(alpha = 0.14f)
                    ),
                    contentPadding = PaddingValues(horizontal = 18.dp, vertical = 8.dp)
                ) {
                    if (isSaving) {
                        EcoDotLoadingIndicator(
                            color = tokens.onAccent,
                            modifier = Modifier.size(16.dp)
                        )
                    } else {
                        Text(
                            text = "Apply",
                            fontFamily = poppinsFamily,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.weight(0.45f))

            // Square Cover Viewport
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(18.dp))
                    .background(tokens.surface)
                    .onSizeChanged { size ->
                        boxSize = size.width.coerceAtMost(size.height).toFloat()
                    }
                    .pointerInput(transformedBitmap) {
                        detectTransformGestures { _, pan, gestureZoom, _ ->
                            val bmp = transformedBitmap ?: return@detectTransformGestures
                            val side = size.width.coerceAtMost(size.height).toFloat()
                            val newZoom = (zoom * gestureZoom).coerceIn(COVER_MIN_ZOOM, COVER_MAX_ZOOM)
                            val layout = computeCoverCropLayout(
                                sourceWidth = bmp.width,
                                sourceHeight = bmp.height,
                                boxSize = side,
                                zoom = newZoom,
                                offsetX = panOffset.x + pan.x,
                                offsetY = panOffset.y + pan.y
                            )
                            zoom = newZoom
                            panOffset = Offset(layout.clampedOffsetX, layout.clampedOffsetY)
                        }
                    }
                    .pointerInput(transformedBitmap) {
                        detectTapGestures(
                            onDoubleTap = {
                                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                if (zoom > 1.25f) {
                                    zoom = 1f
                                    panOffset = Offset.Zero
                                } else {
                                    zoom = 2.2f
                                }
                            }
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                when {
                    loadError -> {
                        Text(
                            text = "Unable to load selected photo",
                            fontFamily = InterFontFamily,
                            fontSize = 14.sp,
                            color = Color.White.copy(alpha = 0.6f)
                        )
                    }
                    previewImage == null || transformedBitmap == null -> {
                        EcoDotLoadingIndicator(
                            color = tokens.accent,
                            modifier = Modifier.size(44.dp)
                        )
                    }
                    else -> {
                        val bmp = transformedBitmap
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val side = size.minDimension
                            val layout = computeCoverCropLayout(
                                sourceWidth = bmp.width,
                                sourceHeight = bmp.height,
                                boxSize = side,
                                zoom = zoom,
                                offsetX = panOffset.x,
                                offsetY = panOffset.y
                            )

                            drawImage(
                                image = previewImage,
                                dstOffset = IntOffset(
                                    layout.imageLeft.roundToInt(),
                                    layout.imageTop.roundToInt()
                                ),
                                dstSize = IntSize(
                                    layout.drawnWidth.roundToInt().coerceAtLeast(1),
                                    layout.drawnHeight.roundToInt().coerceAtLeast(1)
                                ),
                                colorFilter = composeColorFilter
                            )

                            // Subtle rule-of-thirds guides for crisp framing
                            val gridColor = Color.White.copy(alpha = 0.22f)
                            val strokeW = 0.8.dp.toPx()
                            val third = side / 3f
                            val twoThird = side * 2f / 3f
                            drawLine(gridColor, Offset(third, 0f), Offset(third, side), strokeW)
                            drawLine(gridColor, Offset(twoThird, 0f), Offset(twoThird, side), strokeW)
                            drawLine(gridColor, Offset(0f, third), Offset(side, third), strokeW)
                            drawLine(gridColor, Offset(0f, twoThird), Offset(side, twoThird), strokeW)

                            // Crisp frame outline
                            drawRoundRect(
                                color = Color.White.copy(alpha = 0.28f),
                                cornerRadius = androidx.compose.ui.geometry.CornerRadius(18.dp.toPx()),
                                style = Stroke(width = 1.dp.toPx())
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "Pinch or drag to frame · Double-tap to zoom",
                fontFamily = InterFontFamily,
                fontSize = 12.sp,
                color = Color.White.copy(alpha = 0.48f)
            )

            Spacer(modifier = Modifier.weight(0.55f))

            // Mode Tabs: Crop / Adjust
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(bottom = 14.dp)
            ) {
                CoverAdjustTab.entries.forEach { tab ->
                    val selected = activeTab == tab
                    Row(
                        modifier = Modifier
                            .clip(CircleShape)
                            .background(if (selected) tokens.accent else tokens.textPrimary.copy(alpha = 0.10f))
                            .clickable {
                                view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                activeTab = tab
                            }
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = if (tab == CoverAdjustTab.CROP) SimpIcons.Crop else SimpIcons.Tune,
                            contentDescription = null,
                            tint = if (selected) tokens.onAccent else tokens.textPrimary.copy(alpha = 0.85f),
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = tab.label,
                            fontFamily = InterFontFamily,
                            fontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (selected) tokens.onAccent else tokens.textPrimary.copy(alpha = 0.85f)
                        )
                    }
                }
            }

            // Tab Controls Panel
            AnimatedContent(
                targetState = activeTab,
                transitionSpec = {
                    fadeIn(tween(180)) togetherWith fadeOut(tween(140))
                },
                label = "cover_adjust_panel",
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 22.dp)
            ) { tab ->
                when (tab) {
                    CoverAdjustTab.CROP -> {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            AdjustmentSliderRow(
                                label = "Zoom",
                                valueText = String.format("%.1f×", zoom),
                                value = zoom,
                                valueRange = COVER_MIN_ZOOM..COVER_MAX_ZOOM,
                                accentColor = tokens.accent,
                                onValueChange = { newZoom ->
                                    val bmp = transformedBitmap ?: return@AdjustmentSliderRow
                                    val layout = computeCoverCropLayout(
                                        bmp.width, bmp.height, boxSize.coerceAtLeast(1f),
                                        newZoom, panOffset.x, panOffset.y
                                    )
                                    zoom = newZoom
                                    panOffset = Offset(layout.clampedOffsetX, layout.clampedOffsetY)
                                }
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                AdjustActionPill(
                                    label = "Rotate 90°",
                                    icon = SimpIcons.RotateRight,
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                        rotationDeg = (rotationDeg + 90) % 360
                                        panOffset = Offset.Zero
                                    }
                                )
                                AdjustActionPill(
                                    label = if (flipHorizontal) "Mirrored" else "Mirror",
                                    active = flipHorizontal,
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                        flipHorizontal = !flipHorizontal
                                    }
                                )
                                AdjustActionPill(
                                    label = "Reset",
                                    icon = SimpIcons.Refresh,
                                    enabled = isModified,
                                    modifier = Modifier.weight(0.9f),
                                    onClick = {
                                        view.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
                                        zoom = 1f
                                        panOffset = Offset.Zero
                                        rotationDeg = 0
                                        flipHorizontal = false
                                        brightness = 0f
                                        contrast = 0f
                                        saturation = 0f
                                    }
                                )
                            }
                        }
                    }

                    CoverAdjustTab.ADJUST -> {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            AdjustmentSliderRow(
                                label = "Brightness",
                                valueText = formatSignedPercent(brightness),
                                value = brightness,
                                valueRange = -40f..40f,
                                accentColor = tokens.accent,
                                onValueChange = { brightness = it }
                            )
                            AdjustmentSliderRow(
                                label = "Contrast",
                                valueText = formatSignedPercent(contrast),
                                value = contrast,
                                valueRange = -40f..40f,
                                accentColor = tokens.accent,
                                onValueChange = { contrast = it }
                            )
                            AdjustmentSliderRow(
                                label = "Saturation",
                                valueText = formatSignedPercent(saturation),
                                value = saturation,
                                valueRange = -100f..60f,
                                accentColor = tokens.accent,
                                onValueChange = { saturation = it }
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun formatSignedPercent(value: Float): String {
    val v = value.roundToInt()
    return when {
        v > 0 -> "+$v"
        else -> "$v"
    }
}

@Composable
private fun AdjustmentSliderRow(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    accentColor: Color,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                fontFamily = InterFontFamily,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
                color = Color.White.copy(alpha = 0.85f)
            )
            Text(
                text = valueText,
                fontFamily = InterFontFamily,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = Color.White.copy(alpha = 0.56f)
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = accentColor,
                activeTrackColor = accentColor,
                inactiveTrackColor = Color.White.copy(alpha = 0.16f)
            ),
            modifier = Modifier.height(30.dp)
        )
    }
}

@Composable
private fun AdjustActionPill(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    active: Boolean = false,
    enabled: Boolean = true,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val tokens = LocalEcoDotThemeTokens.current
    val bg = when {
        !enabled -> tokens.textPrimary.copy(alpha = 0.05f)
        active -> tokens.accent
        else -> tokens.textPrimary.copy(alpha = 0.10f)
    }
    val fg = when {
        !enabled -> tokens.textMuted
        active -> tokens.onAccent
        else -> tokens.textPrimary.copy(alpha = 0.92f)
    }
    Row(
        modifier = modifier
            .height(40.dp)
            .clip(CircleShape)
            .background(bg)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (icon != null) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = fg,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(5.dp))
        }
        Text(
            text = label,
            fontFamily = InterFontFamily,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = fg,
            maxLines = 1
        )
    }
}

private suspend fun loadEditableBitmap(context: Context, sourceModel: String): Bitmap? {
    return try {
        val trimmed = sourceModel.trim()
        if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) {
            val request = ImageRequest.Builder(context)
                .data(trimmed)
                .size(1600, 1600)
                .allowHardware(false)
                .build()
            val result = context.imageLoader.execute(request) as? SuccessResult ?: return null
            val bmp = (result.drawable as? BitmapDrawable)?.bitmap ?: return null
            return bmp.copy(Bitmap.Config.ARGB_8888, false)
        }

        val uri = if (trimmed.startsWith("/")) {
            Uri.fromFile(File(trimmed))
        } else {
            Uri.parse(trimmed)
        }

        val resolver = context.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, bounds)
        }
        val maxSide = 2048
        var sample = 1
        while (bounds.outWidth / sample > maxSide || bounds.outHeight / sample > maxSide) {
            sample *= 2
        }
        val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded = resolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        } ?: return null

        val orientation = try {
            resolver.openInputStream(uri)?.use { exifStream ->
                ExifInterface(exifStream).getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
                )
            } ?: ExifInterface.ORIENTATION_NORMAL
        } catch (_: Exception) {
            ExifInterface.ORIENTATION_NORMAL
        }

        val matrix = Matrix()
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
        }
        if (matrix.isIdentity) {
            decoded
        } else {
            Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
                .also { if (it !== decoded) decoded.recycle() }
        }
    } catch (e: Exception) {
        e.printStackTrace()
        null
    }
}

private fun saveAdjustedCover(
    context: Context,
    source: Bitmap,
    boxSize: Float,
    zoom: Float,
    offsetX: Float,
    offsetY: Float,
    colorMatrix: AndroidColorMatrix
): String? {
    return try {
        val layout = computeCoverCropLayout(
            sourceWidth = source.width,
            sourceHeight = source.height,
            boxSize = boxSize,
            zoom = zoom,
            offsetX = offsetX,
            offsetY = offsetY
        )
        val outScale = COVER_OUTPUT_SIZE.toFloat() / boxSize
        val output = Bitmap.createBitmap(COVER_OUTPUT_SIZE, COVER_OUTPUT_SIZE, Bitmap.Config.ARGB_8888)
        val canvas = AndroidCanvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(colorMatrix)
        }
        val dstRect = RectF(
            layout.imageLeft * outScale,
            layout.imageTop * outScale,
            (layout.imageLeft + layout.drawnWidth) * outScale,
            (layout.imageTop + layout.drawnHeight) * outScale
        )
        canvas.drawBitmap(source, null, dstRect, paint)

        val outFile = File(context.filesDir, "playlist_cover_${System.currentTimeMillis()}.jpg")
        FileOutputStream(outFile).use { stream ->
            output.compress(Bitmap.CompressFormat.JPEG, 90, stream)
        }
        output.recycle()
        Uri.fromFile(outFile).toString()
    } catch (e: Exception) {
        e.printStackTrace()
        null
    }
}
