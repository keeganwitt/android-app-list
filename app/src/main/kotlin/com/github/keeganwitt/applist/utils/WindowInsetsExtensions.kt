package com.github.keeganwitt.applist.utils

import android.app.Activity
import android.content.res.Configuration
import android.os.Build
import android.view.View
import android.view.WindowManager
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.doOnAttach
import androidx.core.view.updatePadding
import com.github.keeganwitt.applist.R

internal fun Activity.enableLegacyEdgeToEdge() {
    val sdk = Build.VERSION.SDK_INT
    if (sdk >= Build.VERSION_CODES.VANILLA_ICE_CREAM) return

    val systemBarTheme =
        when {
            sdk >= Build.VERSION_CODES.Q -> R.style.ThemeOverlay_AppList_LegacySystemBars
            sdk >= Build.VERSION_CODES.O -> R.style.ThemeOverlay_AppList_LegacySystemBars_OpaqueNavigation
            else -> R.style.ThemeOverlay_AppList_LegacySystemBars_DarkNavigation
        }
    theme.applyStyle(systemBarTheme, true)
    WindowCompat.setDecorFitsSystemWindows(window, false)

    if (sdk >= Build.VERSION_CODES.P) {
        window.attributes =
            window.attributes.apply {
                layoutInDisplayCutoutMode =
                    if (sdk >= Build.VERSION_CODES.R) {
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                    } else {
                        WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                    }
            }
    }
}

internal fun Activity.updateSystemBarAppearance() {
    val isLightMode =
        resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK != Configuration.UI_MODE_NIGHT_YES
    WindowCompat.getInsetsController(window, window.decorView).apply {
        isAppearanceLightStatusBars = isLightMode
        isAppearanceLightNavigationBars = isLightMode
    }
}

internal fun View.applySafeDrawingInsets() {
    val initialPadding = Insets.of(paddingLeft, paddingTop, paddingRight, paddingBottom)
    ViewCompat.setOnApplyWindowInsetsListener(this) { view, windowInsets ->
        val safeDrawingInsets =
            windowInsets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout(),
            )
        view.updatePadding(
            left = initialPadding.left + safeDrawingInsets.left,
            top = initialPadding.top + safeDrawingInsets.top,
            right = initialPadding.right + safeDrawingInsets.right,
            bottom = initialPadding.bottom + safeDrawingInsets.bottom,
        )
        windowInsets
    }
    doOnAttach(ViewCompat::requestApplyInsets)
}
