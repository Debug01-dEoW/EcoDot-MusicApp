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
        sizePx: Int = 220,
        cornerRadiusPx: Float = 44f
    ): Bitmap {
        val output = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val rect = RectF(0f, 0f, sizePx.toFloat(), sizePx.toFloat())
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            shader = centerCropShader(source, sizePx.toFloat(), sizePx.toFloat())
        }
        canvas.drawRoundRect(rect, cornerRadiusPx, cornerRadiusPx, paint)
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
     * Renders a rich, borderless Apple Music / Spotify-style ambient blurred artwork
     * backdrop so the wide widget unmistakably glows with the exact colors of each song.
     */
    fun renderWideCardBackground(
        source: Bitmap?,
        palette: WidgetDynamicPalette,
        widthDp: Float,
        heightDp: Float
    ): Bitmap {
        val aspect = if (widthDp > 40f && heightDp > 40f) {
            (widthDp / heightDp).coerceIn(1.5f, 4.8f)
        } else {
            2.6f
        }
        val targetW = 520
        val targetH = (targetW / aspect).roundToInt().coerceIn(110, 300)
        val scaleToDp = if (widthDp > 40f) targetW / widthDp else 1.5f
        val cornerPx = (26f * scaleToDp).coerceIn(24f, targetH * 0.34f)

        val output = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val rect = RectF(0f, 0f, targetW.toFloat(), targetH.toFloat())

        if (source != null && !source.isRecycled) {
            val ambient = buildAmbientBlurredArtwork(source, targetW, targetH)
            val artPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
                shader = BitmapShader(ambient, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            }
            canvas.drawRoundRect(rect, cornerPx, cornerPx, artPaint)

            // Gentle dark tonal readability wash (keeps real cover hues lush, never muddy grey!)
            val tintPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, targetW.toFloat(), targetH.toFloat(),
                    intArrayOf(
                        Color.argb(96, 8, 8, 12),
                        Color.argb(122, 6, 6, 10),
                        Color.argb(154, 4, 4, 8)
                    ),
                    floatArrayOf(0f, 0.55f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRoundRect(rect, cornerPx, cornerPx, tintPaint)
        } else {
            val basePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, 0f, targetW.toFloat(), targetH.toFloat(),
                    intArrayOf(palette.surfaceTop, palette.surfaceBottom),
                    floatArrayOf(0f, 1f),
                    Shader.TileMode.CLAMP
                )
            }
            canvas.drawRoundRect(rect, cornerPx, cornerPx, basePaint)
        }

        return output
    }

    /**
     * Generates a silky, saturation-boosted blurred artwork mesh (zero RenderScript, < 2ms).
     */
    private fun buildAmbientBlurredArtwork(source: Bitmap, targetW: Int, targetH: Int): Bitmap {
        val smallW = 40
        val smallH = (smallW * (targetH.toFloat() / targetW.toFloat())).roundToInt().coerceIn(14, 32)
        val cropped = Bitmap.createBitmap(smallW, smallH, Bitmap.Config.ARGB_8888)
        val cCanvas = Canvas(cropped)
        val cPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            shader = centerCropShader(source, smallW.toFloat(), smallH.toFloat())
        }
        cCanvas.drawRect(0f, 0f, smallW.toFloat(), smallH.toFloat(), cPaint)

        // Saturation + gentle brightness boost so blurred hues feel vibrant like Apple Music / Spotify
        val pixels = IntArray(smallW * smallH)
        cropped.getPixels(pixels, 0, smallW, 0, 0, smallW, smallH)
        val hsv = FloatArray(3)
        for (i in pixels.indices) {
            Color.colorToHSV(pixels[i], hsv)
            hsv[1] = (hsv[1] * 1.42f).coerceIn(0f, 1f)
            hsv[2] = (hsv[2] * 0.92f).coerceIn(0.08f, 0.88f)
            pixels[i] = Color.HSVToColor(hsv)
        }
        val temp = IntArray(pixels.size)
        // 3 smooth separable box-blur passes -> silky Gaussian-like glow
        repeat(3) {
            val r = 4
            for (y in 0 until smallH) {
                val rowOff = y * smallW
                for (x in 0 until smallW) {
                    var sumR = 0; var sumG = 0; var sumB = 0; var count = 0
                    for (dx in -r..r) {
                        val nx = (x + dx).coerceIn(0, smallW - 1)
                        val p = pixels[rowOff + nx]
                        sumR += Color.red(p); sumG += Color.green(p); sumB += Color.blue(p); count++
                    }
                    temp[rowOff + x] = Color.rgb(sumR / count, sumG / count, sumB / count)
                }
            }
            for (y in 0 until smallH) {
                for (x in 0 until smallW) {
                    var sumR = 0; var sumG = 0; var sumB = 0; var count = 0
                    for (dy in -r..r) {
                        val ny = (y + dy).coerceIn(0, smallH - 1)
                        val p = temp[ny * smallW + x]
                        sumR += Color.red(p); sumG += Color.green(p); sumB += Color.blue(p); count++
                    }
                    pixels[y * smallW + x] = Color.rgb(sumR / count, sumG / count, sumB / count)
                }
            }
        }
        cropped.setPixels(pixels, 0, smallW, 0, 0, smallW, smallH)
        val scaled = Bitmap.createScaledBitmap(cropped, targetW, targetH, true)
        cropped.recycle()
        return scaled
    }

    /**
     * Renders full-bleed borderless rounded album artwork filling 100% of the widget
     * with a soft bottom scrim so bare white controls stay crisp over bright covers.
     */
    fun renderSquareHeroBackground(
        source: Bitmap?,
        palette: WidgetDynamicPalette,
        widthDp: Float,
        heightDp: Float,
        density: Float
    ): Bitmap {
        val aspect = if (widthDp > 10f && heightDp > 10f) {
            (widthDp / heightDp).coerceIn(0.45f, 2.2f)
        } else {
            1f
        }
        val maxSide = 520f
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
        val cornerPx = (28f * scaleToDp).coerceIn(28f, minOf(targetW, targetH) * 0.22f)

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

        // Smooth bottom gradient scrim keeps bare white transport icons razor sharp (zero container!)
        val scrimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, targetH * 0.44f, 0f, targetH.toFloat(),
                intArrayOf(Color.TRANSPARENT, Color.argb(120, 0, 0, 0), Color.argb(190, 0, 0, 0)),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRoundRect(rect, cornerPx, cornerPx, scrimPaint)
        return output
    }

    /**
     * Renders the signature floating translucent frosted-glass capsule pill
     * with a soft specular sheen and smoked center circle for Play/Pause.
     */
    fun renderFrostedTransportPill(
        widthPx: Int = 340,
        heightPx: Int = 112
    ): Bitmap {
        val output = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val rect = RectF(0f, 0f, widthPx.toFloat(), heightPx.toFloat())
        val radius = heightPx / 2f

        // Base smoked translucent glass fill
        val basePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.argb(96, 18, 22, 30)
        }
        canvas.drawRoundRect(rect, radius, radius, basePaint)

        // Subtle top-down frosted sheen
        val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, 0f, heightPx.toFloat(),
                intArrayOf(Color.argb(34, 255, 255, 255), Color.argb(6, 255, 255, 255), Color.TRANSPARENT),
                floatArrayOf(0f, 0.45f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRoundRect(rect, radius, radius, sheenPaint)

        // Slightly brighter smoked circular halo behind the center Play/Pause button
        val centerCirclePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.argb(92, 62, 68, 78)
        }
        canvas.drawCircle(widthPx / 2f, heightPx / 2f, heightPx * 0.44f, centerCirclePaint)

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
