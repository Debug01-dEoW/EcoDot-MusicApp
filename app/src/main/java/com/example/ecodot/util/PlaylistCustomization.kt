package com.example.ecodot.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import androidx.compose.ui.graphics.Color
import com.squareup.moshi.JsonClass
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

@JsonClass(generateAdapter = true)
data class CustomCover(
    val startColor: String = "#FF1DB954",
    val endColor: String = "#FF070708",
    val isPrivate: Boolean = false,
    val tags: List<String> = emptyList()
)

object PlaylistCustomizer {
    private val moshi = Moshi.Builder()
        .addLast(KotlinJsonAdapterFactory())
        .build()
    private val coverAdapter = moshi.adapter(CustomCover::class.java)

    val gradientPresets: List<Pair<String, String>> = listOf(
        "#FF1DB954" to "#FF0D2C1D", // Emerald
        "#FF4FACFE" to "#FF00F2FE", // Cyber Blue
        "#FFF857A6" to "#FFFF5858", // Sunset Pink
        "#FF7F00FF" to "#FFE100FF", // Neon Violet
        "#FFFF416C" to "#FFFF4B2B", // Crimson Ember
        "#FF3A7BD5" to "#FF1D2731", // Midnight Slate
        "#FFF7971E" to "#FFFFD200", // Amber Glow
        "#FF11998E" to "#FF0D2621"  // Deep Teal
    )

    fun parseCustomCover(json: String?): CustomCover? {
        if (json.isNullOrEmpty() || !json.trim().startsWith("{")) return null
        return runCatching { coverAdapter.fromJson(json) }.getOrNull()
    }

    fun serializeCustomCover(cover: CustomCover): String {
        return coverAdapter.toJson(cover)
    }

    fun parseColorSafe(hex: String, fallback: Color): Color {
        return try {
            Color(android.graphics.Color.parseColor(hex))
        } catch (_: Exception) {
            fallback
        }
    }

    /**
     * Resolves a stored playlist/album cover URI for Coil and UI checks.
     * Transparently converts legacy raw internal file paths (starting with "/")
     * into proper "file://" URIs so older saved covers render reliably.
     */
    fun resolveCoverImageModel(coverArtUri: String?): String? {
        val raw = coverArtUri?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (raw.startsWith("{")) return null
        if (raw.startsWith("http://", ignoreCase = true) ||
            raw.startsWith("https://", ignoreCase = true) ||
            raw.startsWith("file://", ignoreCase = true) ||
            raw.startsWith("content://", ignoreCase = true)
        ) {
            return raw
        }
        if (raw.startsWith("/")) {
            val file = File(raw)
            if (file.exists()) {
                return Uri.fromFile(file).toString()
            }
        }
        return null
    }

    /**
     * Copies a user-selected image URI into private app storage, fixing EXIF orientation
     * and downsampling large photos to max 1024px so Coil and backups stay fast & lean.
     * Returns a proper "file://" URI ready for Room persistence and Coil rendering.
     */
    suspend fun saveCoverImageToInternalStorage(
        context: Context,
        uri: Uri,
        prefix: String = "playlist_cover"
    ): String? = withContext(Dispatchers.IO) {
        try {
            val resolver = context.contentResolver
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, bounds)
            }

            val maxDim = 1024
            var sampleSize = 1
            while (bounds.outWidth / sampleSize > maxDim * 2 || bounds.outHeight / sampleSize > maxDim * 2) {
                sampleSize *= 2
            }

            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
            val rawBitmap = resolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOpts)
            }

            val outFile = File(context.filesDir, "${prefix}_${System.currentTimeMillis()}.jpg")

            if (rawBitmap == null) {
                // Fallback: copy raw stream if decoder couldn't parse (e.g. animated webp/heif fallback)
                resolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(outFile).use { output -> input.copyTo(output) }
                } ?: return@withContext null
                return@withContext Uri.fromFile(outFile).toString()
            }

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

            val rotated = if (!matrix.isIdentity) {
                Bitmap.createBitmap(rawBitmap, 0, 0, rawBitmap.width, rawBitmap.height, matrix, true)
                    .also { if (it !== rawBitmap) rawBitmap.recycle() }
            } else {
                rawBitmap
            }

            val largest = maxOf(rotated.width, rotated.height)
            val scaled = if (largest > maxDim) {
                val ratio = maxDim.toFloat() / largest.toFloat()
                Bitmap.createScaledBitmap(
                    rotated,
                    (rotated.width * ratio).toInt().coerceAtLeast(1),
                    (rotated.height * ratio).toInt().coerceAtLeast(1),
                    true
                ).also { if (it !== rotated) rotated.recycle() }
            } else {
                rotated
            }

            FileOutputStream(outFile).use { output ->
                scaled.compress(Bitmap.CompressFormat.JPEG, 88, output)
            }
            scaled.recycle()

            Uri.fromFile(outFile).toString()
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }
}
