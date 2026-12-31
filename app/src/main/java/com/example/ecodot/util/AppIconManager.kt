package com.example.ecodot.util

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import androidx.annotation.DrawableRes
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import com.example.ecodot.R
import com.example.ecodot.data.local.prefs.AppLogoStyle
import com.example.ecodot.data.local.prefs.UserPreferencesManager

/**
 * Coordinates user-selectable EcoDot launcher icons via Android <activity-alias> components
 * and supplies matching in-app preview drawables.
 */
object AppIconManager {

    @DrawableRes
    fun previewDrawableFor(style: AppLogoStyle): Int = when (style) {
        AppLogoStyle.AURA_GRADIENT -> R.drawable.ic_logo_preview_aura
        AppLogoStyle.LIQUID_CRYSTAL -> R.drawable.ic_logo_preview_crystal
        AppLogoStyle.MONOCHROME_SATIN -> R.drawable.ic_logo_preview_mono
        AppLogoStyle.CHROMATIC_GLASS -> R.drawable.ic_logo_preview_prism
        AppLogoStyle.PRISM_GOLD -> R.drawable.ic_logo_preview_gold
    }

    fun launcherBitmapResFor(style: AppLogoStyle): Int = when (style) {
        AppLogoStyle.AURA_GRADIENT -> R.mipmap.ic_launcher_aura
        AppLogoStyle.LIQUID_CRYSTAL -> R.mipmap.ic_launcher_crystal
        AppLogoStyle.MONOCHROME_SATIN -> R.mipmap.ic_launcher_mono
        AppLogoStyle.CHROMATIC_GLASS -> R.mipmap.ic_launcher_prism
        AppLogoStyle.PRISM_GOLD -> R.mipmap.ic_launcher_gold
    }

    /**
     * Ordered drawable resource candidates for notification large icons:
     * decodes raster PNG previews directly instead of XML <adaptive-icon> mipmaps
     * (which BitmapFactory.decodeResource returns null for on API 26+).
     */
    fun notificationBitmapCandidatesFor(style: AppLogoStyle): List<Int> = listOf(
        previewDrawableFor(style),
        launcherBitmapResFor(style),
        R.drawable.ic_logo_preview_prism
    )

    /**
     * Loads the exact EcoDot Prism (or selected) logo as a 256x256 opaque-backed [Bitmap]
     * suitable for NotificationCompat.Builder.setLargeIcon on all Android / OEM skins.
     */
    fun loadNotificationLogoBitmap(
        context: Context,
        style: AppLogoStyle = AppLogoStyle.CHROMATIC_GLASS,
        sizePx: Int = 256
    ): Bitmap? = runCatching {
        val options = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        val decoded: Bitmap = BitmapFactory.decodeResource(context.resources, previewDrawableFor(style), options)
            ?: ContextCompat.getDrawable(context, launcherBitmapResFor(style))?.toBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
            ?: BitmapFactory.decodeResource(context.resources, R.drawable.ic_logo_preview_prism, options)
            ?: ContextCompat.getDrawable(context, R.mipmap.ic_launcher_prism)?.toBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
            ?: return@runCatching null

        val output = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        canvas.drawColor(Color.BLACK)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(decoded, null, Rect(0, 0, sizePx, sizePx), paint)
        if (decoded != output && !decoded.isRecycled) {
            decoded.recycle()
        }
        output
    }.getOrNull()

    /**
     * Enables [targetStyle]'s launcher alias before disabling others so the launcher never sees
     * zero enabled LAUNCHER activities and kills or removes the app shortcut prematurely.
     */
    fun applyLauncherIcon(context: Context, targetStyle: AppLogoStyle) {
        runCatching {
            val appContext = context.applicationContext
            val pm = appContext.packageManager
            val pkg = appContext.packageName
            val targetComp = ComponentName(pkg, targetStyle.aliasClassName)

            val alreadyMatched = pm.getComponentEnabledSetting(targetComp) ==
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED &&
                AppLogoStyle.entries
                    .filter { it != targetStyle }
                    .all {
                        pm.getComponentEnabledSetting(ComponentName(pkg, it.aliasClassName)) ==
                            PackageManager.COMPONENT_ENABLED_STATE_DISABLED
                    }
            if (alreadyMatched) return

            pm.setComponentEnabledSetting(
                targetComp,
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP
            )

            AppLogoStyle.entries.forEach { style ->
                if (style != targetStyle) {
                    pm.setComponentEnabledSetting(
                        ComponentName(pkg, style.aliasClassName),
                        PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                        PackageManager.DONT_KILL_APP
                    )
                }
            }
        }
    }

    fun syncLauncherIconState(context: Context, prefsManager: UserPreferencesManager) {
        applyLauncherIcon(context, prefsManager.appLogoStyle)
    }
}
