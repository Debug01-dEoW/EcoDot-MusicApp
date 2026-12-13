package com.example.ecodot.util

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.annotation.DrawableRes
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
    }

    fun launcherBitmapResFor(style: AppLogoStyle): Int = when (style) {
        AppLogoStyle.AURA_GRADIENT -> R.mipmap.ic_launcher_aura
        AppLogoStyle.LIQUID_CRYSTAL -> R.mipmap.ic_launcher_crystal
        AppLogoStyle.MONOCHROME_SATIN -> R.mipmap.ic_launcher_mono
        AppLogoStyle.CHROMATIC_GLASS -> R.mipmap.ic_launcher_prism
    }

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
