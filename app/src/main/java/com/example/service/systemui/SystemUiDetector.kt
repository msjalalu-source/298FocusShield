package com.example.service.systemui

import android.os.Build
import com.example.util.OemUtils
import java.util.concurrent.ConcurrentHashMap

/**
 * Utility for recognizing system UI packages.
 * Quick Toggle Edit Block feature has been completely removed.
 */
object SystemUiDetector {

    private val systemUiPackageCache = ConcurrentHashMap<String, Boolean>()

    private const val SYSTEMUI_PACKAGE = "com.android.systemui"
    private const val MIUI_SYSTEMUI_PLUGIN_PACKAGE = "com.android.systemui.plugin"
    private const val MIUI_NOTIFICATION_PACKAGE = "com.miui.notification"
    private const val SEC_SYSTEMUI_PACKAGE = "com.samsung.android.app.cocktailbarservice"

    private val SYSTEMUI_PACKAGES: Set<String> = hashSetOf(
        SYSTEMUI_PACKAGE,
        MIUI_SYSTEMUI_PLUGIN_PACKAGE,
        MIUI_NOTIFICATION_PACKAGE,
        "com.miui.systemui",
        "com.miui.controlcenter",
        "com.miui.center"
    )

    // Known device manufacturer flags
    val isXiaomi: Boolean get() = OemUtils.isXiaomiDevice()

    val isSamsung: Boolean = run {
        val man = Build.MANUFACTURER
        val brand = Build.BRAND
        man.contains("samsung", ignoreCase = true) || brand.contains("samsung", ignoreCase = true)
    }

    fun resetStateForTesting() {
        systemUiPackageCache.clear()
    }

    /**
     * Checks if the package belongs to SystemUI using exact and OEM-specific matching.
     */
    fun isSystemUiPackage(pkg: CharSequence?): Boolean {
        if (pkg.isNullOrBlank()) return false

        val pkgStr = if (pkg is String) pkg else pkg.toString()
        val cached = systemUiPackageCache[pkgStr]
        if (cached != null) return cached

        val result = if (pkgStr.contains("systemui", ignoreCase = true)) {
            true
        } else {
            val lower = pkgStr.lowercase()
            SYSTEMUI_PACKAGES.contains(lower) ||
                (isSamsung && lower == SEC_SYSTEMUI_PACKAGE)
        }
        systemUiPackageCache[pkgStr] = result
        return result
    }
}
