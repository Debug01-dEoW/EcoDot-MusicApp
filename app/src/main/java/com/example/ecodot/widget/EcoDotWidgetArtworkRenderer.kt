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
 * Loads, caches, and renders rounded artwork & full-bleed scrim backgrounds
 * sized cleanly for Android RemoteViews (keeps binder payloads compact).
 */
object EcoDotWidgetArtworkRenderer {

    private const val DISK_CACHE_FILE = "widget_art_cache.jpg"
    private const val DISK_CACHE_KEY_FILE = "widget_art_cache.key"

    @Volatile private var cachedKey: String? = null
    @Volatile private var cachedSource: Bitmap? = null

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
        return fetched
    }

    fun renderRoundedSquare(source: Bitmap, sizePx: Int = 144, cornerRadiusPx: Float = 32f): Bitmap {
        val output = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        paint.shader = centerCropShader(source, sizePx.toFloat(), sizePx.toFloat())
        canvas.drawRoundRect(
            RectF(0f, 0f, sizePx.toFloat(), sizePx.toFloat()),
            cornerRadiusPx,
            cornerRadiusPx,
            paint
        )
        return output
    }

    fun renderCircleAvatar(source: Bitmap, sizePx: Int = 112): Bitmap {
        val output = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        paint.shader = centerCropShader(source, sizePx.toFloat(), sizePx.toFloat())
        val radius = sizePx / 2f
        canvas.drawCircle(radius, radius, radius, paint)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            color = Color.argb(65, 255, 255, 255)
        }
        canvas.drawCircle(radius, radius, radius - 1f, borderPaint)
        return output
    }

    /**
     * Renders the full-bleed rounded album-art card for the square/expanded widget
     * with top/bottom dark gradient scrims and a subtle translucent outer rim.
     */
    fun renderSquareHeroBackground(
        source: Bitmap?,
        widthDp: Float,
        heightDp: Float,
        density: Float
    ): Bitmap {
        val aspect = if (widthDp > 10f && heightDp > 10f) {
            (widthDp / heightDp).coerceIn(0.65f, 1.55f)
        } else {
            1f
        }
        val maxSide = 420f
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
        val cornerPx = (26f * scaleToDp).coerceIn(24f, targetW * 0.2f)
        val strokePx = (1.2f * scaleToDp).coerceIn(1.5f, 4f)

        val output = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val rect = RectF(0f, 0f, targetW.toFloat(), targetH.toFloat())

        val artPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        if (source != null && !source.isRecycled) {
            artPaint.shader = centerCropShader(source, targetW.toFloat(), targetH.toFloat())
        } else {
            artPaint.shader = LinearGradient(
                0f, 0f, targetW.toFloat(), targetH.toFloat(),
                intArrayOf(Color.rgb(34, 34, 40), Color.rgb(18, 18, 22), Color.rgb(12, 12, 14)),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRoundRect(rect, cornerPx, cornerPx, artPaint)

        // Top & bottom scrim gradients for sharp text and control contrast.
        val scrimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(
                0f, 0f, 0f, targetH.toFloat(),
                intArrayOf(
                    Color.argb(170, 8, 8, 10),
                    Color.argb(45, 8, 8, 10),
                    Color.argb(24, 8, 8, 10),
                    Color.argb(150, 8, 8, 10),
                    Color.argb(228, 6, 6, 8)
                ),
                floatArrayOf(0f, 0.26f, 0.48f, 0.72f, 1f),
                Shader.TileMode.CLAMP
            )
        }
        canvas.drawRoundRect(rect, cornerPx, cornerPx, scrimPaint)

        // Subtle glass rim border matching the reference card.
        val rimInset = strokePx / 2f
        val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = strokePx
            color = Color.argb(58, 255, 255, 255)
        }
        canvas.drawRoundRect(
            RectF(rimInset, rimInset, targetW - rimInset, targetH - rimInset),
            cornerPx - rimInset,
            cornerPx - rimInset,
            rimPaint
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
