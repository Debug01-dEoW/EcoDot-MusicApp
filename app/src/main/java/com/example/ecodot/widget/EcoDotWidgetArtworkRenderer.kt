package com.example.ecodot.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.net.Uri
import com.example.ecodot.data.remote.EcoDotHttp
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Loads, caches, and renders Material 3 Expressive song-colored widget artwork,
 * full-bleed scrim cards, wide tonal cards, pill/squircle buttons, and crisp progress bars.
 */
object EcoDotWidgetArtworkRenderer {

    private const val DISK_CACHE_FILE = "widget_art_cache.jpg"
    private const val DISK_CACHE_KEY_FILE = "widget_art_cache.key"

    @Volatile private var cachedKey: String? = null
    @Volatile private var cachedSource: Bitmap? = null
    @Volatile private var cachedPalette: WidgetDynamicPalette = WidgetDynamicPalette.defaultPalette()

    fun loadArtworkAndPaletteSync(context: Context, artworkUri: String?): Pair<Bitmap?, WidgetDynamicPalette> {
        val bmp = loadArtworkSync(context, artworkUri)
        if (bmp == null) {
            cachedPalette = WidgetDynamicPalette.defaultPalette()
            return null to cachedPalette
        }
        return bmp to cachedPalette
    }

    fun loadArtworkSync(context: Context, artworkUri: String?): Bitmap? {
        if (artworkUri.isNullOrBlank()) return null

        cachedSource?.let { bmp ->
            if (!bmp.isRecycled && cachedKey == artworkUri) return bmp
        }

        val diskFile = File(context.cacheDir, DISK_CACHE_FILE)
        val keyFile = File(context.cacheDir, DISK_CACHE_KEY_FILE)
        if (diskFile.exists() && keyFile.exists()) {
            val savedKey = runCatching { keyFile.readText() }.getOrNull()
            if (savedKey == artworkUri) {
                val fromDisk = runCatching { BitmapFactory.decodeFile(diskFile.absolutePath) }.getOrNull()
                if (fromDisk != null) {
                    cachedKey = artworkUri
                    cachedSource = fromDisk
                    cachedPalette = WidgetDynamicPalette.fromBitmap(fromDisk)
                    EcoDotWidgetStateStore.savePalette(context, cachedPalette)
                    return fromDisk
                }
            }
        }

        val fetched = runCatching {
            when {
                artworkUri.startsWith("http://", ignoreCase = true) ||
                    artworkUri.startsWith("https://", ignoreCase = true) -> {
                    val req = Request.Builder()
                        .url(artworkUri)
                        .header("User-Agent", "EcoDot-Android")
                        .build()
                    EcoDotHttp.apiClient.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) return@use null
                        val bytes = resp.body?.bytes() ?: return@use null
                        decodeSampledBytes(bytes, 512)
                    }
                }
                artworkUri.startsWith("content://", ignoreCase = true) ||
                    artworkUri.startsWith("file://", ignoreCase = true) -> {
                    context.contentResolver.openInputStream(Uri.parse(artworkUri))?.use { stream ->
                        decodeSampledBytes(stream.readBytes(), 512)
                    }
                }
                else -> {
                    val file = File(artworkUri)
                    if (file.exists()) decodeSampledBytes(file.readBytes(), 512) else null
                }
            }
        }.getOrNull() ?: return null

        runCatching {
            FileOutputStream(diskFile).use { out ->
                fetched.compress(Bitmap.CompressFormat.JPEG, 88, out)
            }
            keyFile.writeText(artworkUri)
        }

        cachedKey = artworkUri
        cachedSource = fetched
        cachedPalette = WidgetDynamicPalette.fromBitmap(fetched)
        EcoDotWidgetStateStore.savePalette(context, cachedPalette)
        return fetched
    }

    fun renderRoundedSquare(
        source: Bitmap,
        palette: WidgetDynamicPalette,
        sizePx: Int = 156,
        cornerRadiusPx: Float = 36f
    ): Bitmap {
        val output = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val rect = RectF(0f, 0f, sizePx.toFloat(), sizePx.toFloat())
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            shader = centerCropShader(source, sizePx.toFloat(), sizePx.toFloat())
        }
        canvas.drawRoundRect(rect, cornerRadiusPx, cornerRadiusPx, paint)

        val border = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            color = palette.rimStroke
        }
        canvas.drawRoundRect(RectF(1f, 1f, sizePx - 1f, sizePx - 1f), cornerRadiusPx - 1f, cornerRadiusPx - 1f, border)
        return output
    }

    fun renderCircleAvatar(source: Bitmap, palette: WidgetDynamicPalette, sizePx: Int = 118): Bitmap {
        val output = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            shader = centerCropShader(source, sizePx.toFloat(), sizePx.toFloat())
        }
        val radius = sizePx / 2f
        canvas.drawCircle(radius, radius, radius, paint)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2.4f
            color = palette.rimStroke
        }
        canvas.drawCircle(radius, radius, radius - 1.2f, borderPaint)
        return output
    }

    /**
     * Renders the wide 4x2 card background tinted to the active song's Material You palette,
     * with a soft corner glow behind the album art and a delicate translucent edge rim.
     */
    fun renderWideCardBackground(
        palette: WidgetDynamicPalette,
        widthDp: Float,
        heightDp: Float
    ): Bitmap {
        val aspect = if (widthDp > 40f && heightDp > 40f) {
            (widthDp / heightDp).coerceIn(1.6f, 3.8f)
        } else {
            2.45f
        }
        val targetW = 480
        val targetH = (targetW / aspect).roundToInt().coerceIn(144, 270)
        val scaleToDp = if (widthDp > 40f) targetW / widthDp else 1.45f
        val cornerPx = (30f * scaleToDp).coerceIn(30f, targetH * 0.36f)
        val strokePx = (1.1f * scaleToDp).coerceIn(1.5f, 3.0f)

        val output = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val rect = RectF(0f, 0f, targetW.toFloat(), targetH.toFloat())

        val basePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, targetW.toFloat(), targetH.toFloat(),
                intArrayOf(palette.surfaceTop, palette.surfaceBottom),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRoundRect(rect, cornerPx, cornerPx, basePaint)

        // Pixel Material You dual-corner soft radial glow mesh
        val glowPrimary = Color.argb(
            58,
            Color.red(palette.primaryAccent),
            Color.green(palette.primaryAccent),
            Color.blue(palette.primaryAccent)
        )
        val glowSecondary = Color.argb(
            36,
            Color.red(palette.primaryAccent),
            Color.green(palette.primaryAccent),
            Color.blue(palette.primaryAccent)
        )
        val glowPaint1 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                targetW * 0.14f,
                targetH * 0.22f,
                targetW * 0.56f,
                intArrayOf(glowPrimary, Color.TRANSPARENT),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRoundRect(rect, cornerPx, cornerPx, glowPaint1)

        val glowPaint2 = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = RadialGradient(
                targetW * 0.88f,
                targetH * 0.85f,
                targetW * 0.48f,
                intArrayOf(glowSecondary, Color.TRANSPARENT),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRoundRect(rect, cornerPx, cornerPx, glowPaint2)

        // Soft rim border
        val rimInset = strokePx / 2f
        val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = strokePx
            color = palette.rimStroke
        }
        canvas.drawRoundRect(
            RectF(rimInset, rimInset, targetW - rimInset, targetH - rimInset),
            cornerPx - rimInset,
            cornerPx - rimInset,
            rimPaint
        )
        return output
    }

    /**
     * Renders the full-bleed rounded album-art card for the square/expanded widget
     * with song-tinted Material You top & bottom scrim gradients and a subtle rim border.
     */
    fun renderSquareHeroBackground(
        source: Bitmap?,
        palette: WidgetDynamicPalette,
        widthDp: Float,
        heightDp: Float,
        density: Float
    ): Bitmap {
        val aspect = if (widthDp > 10f && heightDp > 10f) {
            (widthDp / heightDp).coerceIn(0.65f, 1.55f)
        } else {
            1f
        }
        val maxSide = 440f
        val targetW: Int
        val targetH: Int
        if (aspect >= 1f) {
            targetW = maxSide.roundToInt()
            targetH = (maxSide / aspect).roundToInt().coerceAtLeast(180)
        } else {
            targetH = maxSide.roundToInt()
            targetW = (maxSide * aspect).roundToInt().coerceAtLeast(180)
        }
        val scaleToDp = if (widthDp > 10f) targetW / widthDp else density
        val cornerPx = (28f * scaleToDp).coerceIn(28f, targetW * 0.2f)
        val strokePx = (1.2f * scaleToDp).coerceIn(1.5f, 3.8f)

        val output = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val rect = RectF(0f, 0f, targetW.toFloat(), targetH.toFloat())

        val artPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        if (source != null && !source.isRecycled) {
            artPaint.shader = centerCropShader(source, targetW.toFloat(), targetH.toFloat())
        } else {
            artPaint.shader = LinearGradient(
                0f, 0f, targetW.toFloat(), targetH.toFloat(),
                intArrayOf(palette.surfaceTop, palette.surfaceBottom),
                floatArrayOf(0f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRoundRect(rect, cornerPx, cornerPx, artPaint)

        // Material You tinted top & bottom scrims so big song title & controls pop crisply
        val sR = Color.red(palette.surfaceBottom)
        val sG = Color.green(palette.surfaceBottom)
        val sB = Color.blue(palette.surfaceBottom)
        val scrimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, 0f, targetH.toFloat(),
                intArrayOf(
                    Color.argb(150, sR, sG, sB),
                    Color.argb(40, sR, sG, sB),
                    Color.argb(18, sR, sG, sB),
                    Color.argb(155, sR, sG, sB),
                    Color.argb(232, sR, sG, sB)
                ),
                floatArrayOf(0f, 0.24f, 0.44f, 0.68f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRoundRect(rect, cornerPx, cornerPx, scrimPaint)

        val rimInset = strokePx / 2f
        val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = strokePx
            color = palette.rimStroke
        }
        canvas.drawRoundRect(
            RectF(rimInset, rimInset, targetW - rimInset, targetH - rimInset),
            cornerPx - rimInset,
            cornerPx - rimInset,
            rimPaint
        )
        return output
    }

    /**
     * Renders a sleek rounded Material 3 pill/squircle button shape (safe across API 24-37).
     */
    fun renderRoundedShape(
        widthPx: Int,
        heightPx: Int,
        cornerRadiusPx: Float,
        fillColor: Int,
        strokeColor: Int = Color.TRANSPARENT,
        strokeWidthPx: Float = 0f
    ): Bitmap {
        val output = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val inset = strokeWidthPx / 2f
        val rect = RectF(inset, inset, widthPx - inset, heightPx - inset)
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = fillColor
        }
        canvas.drawRoundRect(rect, cornerRadiusPx, cornerRadiusPx, fillPaint)
        if (strokeWidthPx > 0f && Color.alpha(strokeColor) > 0) {
            val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = strokeWidthPx
                color = strokeColor
            }
            canvas.drawRoundRect(rect, cornerRadiusPx, cornerRadiusPx, strokePaint)
        }
        return output
    }

    /**
     * Renders Pixel Android 17 Material 3 Expressive wavy progress bar:
     * - While playing: smooth sinusoidal played track advancing with [wavePhase]
     *   + vertical capsule thumb bar + clean flat inactive track.
     * - While paused: flattens gracefully into a clean straight pill track.
     */
    fun renderProgressBar(
        progressPermille: Int,
        fillColor: Int,
        trackColor: Int,
        isPlaying: Boolean = false,
        wavePhase: Float = 0f,
        widthPx: Int = 420,
        heightPx: Int = 26
    ): Bitmap {
        val output = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val thumbW = 5.5f
        val thumbH = heightPx * 0.78f
        val centerY = heightPx / 2f
        val pad = thumbW
        val usableW = (widthPx - pad * 2f).coerceAtLeast(1f)
        val ratio = (progressPermille.coerceIn(0, WidgetLayoutModeResolver.MAX_PROGRESS)) /
            WidgetLayoutModeResolver.MAX_PROGRESS.toFloat()
        val thumbX = pad + usableW * ratio
        val strokeW = heightPx * 0.22f

        // Inactive right straight pill track
        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = strokeW
            strokeCap = Paint.Cap.ROUND
            color = trackColor
        }
        val rightStart = (thumbX + thumbW * 1.4f).coerceAtMost(widthPx - pad)
        if (widthPx - pad > rightStart + 1f) {
            canvas.drawLine(rightStart, centerY, widthPx - pad, centerY, trackPaint)
        }

        // Active played segment (squiggly sine wave while playing, flat straight pill while paused)
        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = strokeW
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            color = fillColor
        }
        val leftEnd = (thumbX - thumbW * 1.4f).coerceAtLeast(pad)
        if (leftEnd > pad + 1f) {
            if (isPlaying) {
                val amp = heightPx * 0.165f
                val waveLen = 34f
                val path = android.graphics.Path()
                val step = 3f
                var x = pad
                val startY = centerY + amp * kotlin.math.sin(((x / waveLen) * 2.0 * kotlin.math.PI) + wavePhase).toFloat()
                path.moveTo(x, startY)
                while (x < leftEnd) {
                    x = (x + step).coerceAtMost(leftEnd)
                    val fadeEnd = ((leftEnd - x) / 10f).coerceIn(0f, 1f)
                    val y = centerY + amp * fadeEnd *
                        kotlin.math.sin(((x / waveLen) * 2.0 * kotlin.math.PI) + wavePhase).toFloat()
                    path.lineTo(x, y)
                }
                canvas.drawPath(path, fillPaint)
            } else {
                canvas.drawLine(pad, centerY, leftEnd, centerY, fillPaint)
            }
        }

        // Pixel vertical capsule thumb bar
        val thumbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = fillColor
        }
        val thumbTop = centerY - thumbH / 2f
        val thumbBottom = centerY + thumbH / 2f
        canvas.drawRoundRect(
            RectF(thumbX - thumbW / 2f, thumbTop, thumbX + thumbW / 2f, thumbBottom),
            thumbW / 2f,
            thumbW / 2f,
            thumbPaint
        )
        return output
    }

    private fun centerCropShader(source: Bitmap, destW: Float, destH: Float): BitmapShader {
        val srcW = source.width.toFloat().coerceAtLeast(1f)
        val srcH = source.height.toFloat().coerceAtLeast(1f)
        val scale = max(destW / srcW, destH / srcH)
        val dx = (destW - srcW * scale) * 0.5f
        val dy = (destH - srcH * scale) * 0.5f
        val matrix = Matrix().apply {
            setScale(scale, scale)
            postTranslate(dx, dy)
        }
        return BitmapShader(source, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
            setLocalMatrix(matrix)
        }
    }

    private fun decodeSampledBytes(bytes: ByteArray, maxDim: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        var sample = 1
        val maxSide = max(bounds.outWidth, bounds.outHeight)
        while (maxSide / (sample * 2) >= maxDim) {
            sample *= 2
        }
        val opts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    }
}
