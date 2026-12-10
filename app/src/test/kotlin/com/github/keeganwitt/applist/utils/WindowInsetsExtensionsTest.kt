package com.github.keeganwitt.applist.utils

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.view.View
import android.view.WindowManager.LayoutParams
import androidx.core.content.res.use
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.android.material.color.MaterialColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
class WindowInsetsExtensionsTest {
    @Test
    @Config(sdk = [25])
    fun `legacy navigation bar is dark before dark navigation icons are supported`() {
        val activity = createActivity()
        activity.enableLegacyEdgeToEdge()

        assertEquals(Color.BLACK, navigationBarColor(activity))
    }

    @Test
    @Config(sdk = [28])
    fun `legacy navigation bar uses the theme surface and allows short-edge cutouts`() {
        val activity = createActivity()
        activity.enableLegacyEdgeToEdge()

        val surface = MaterialColors.getColor(activity, com.google.android.material.R.attr.colorSurface, Color.MAGENTA)
        assertEquals(surface, navigationBarColor(activity))
        assertEquals(LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES, activity.window.attributes.layoutInDisplayCutoutMode)
    }

    @Test
    @Config(sdk = [34])
    fun `legacy navigation bar is transparent and allows cutouts on all edges`() {
        val activity = createActivity()
        activity.enableLegacyEdgeToEdge()

        assertEquals(Color.TRANSPARENT, navigationBarColor(activity))
        assertEquals(LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS, activity.window.attributes.layoutInDisplayCutoutMode)
    }

    @Test
    @Config(sdk = [35])
    fun `legacy setup leaves the window attributes alone with platform enforcement`() {
        val activity = createActivity()
        val initialCutoutMode = activity.window.attributes.layoutInDisplayCutoutMode
        val initialNavigationBarColor = navigationBarColor(activity)
        activity.enableLegacyEdgeToEdge()

        assertEquals(initialCutoutMode, activity.window.attributes.layoutInDisplayCutoutMode)
        assertEquals(initialNavigationBarColor, navigationBarColor(activity))
    }

    @Test
    @Config(sdk = [34], qualifiers = "notnight")
    fun `light theme uses dark system bar icons`() {
        val activity = createActivity()
        activity.updateSystemBarAppearance()

        val controller = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
        assertTrue(controller.isAppearanceLightStatusBars)
        assertTrue(controller.isAppearanceLightNavigationBars)
    }

    @Test
    @Config(sdk = [34], qualifiers = "night")
    fun `dark theme uses light system bar icons`() {
        val activity = createActivity()
        val controller = WindowCompat.getInsetsController(activity.window, activity.window.decorView)
        controller.isAppearanceLightStatusBars = true
        controller.isAppearanceLightNavigationBars = true
        activity.updateSystemBarAppearance()

        assertFalse(controller.isAppearanceLightStatusBars)
        assertFalse(controller.isAppearanceLightNavigationBars)
    }

    @Test
    fun `safe drawing insets preserve original padding and include system overlays`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val view = View(context).apply { setPadding(1, 2, 3, 4) }
        view.applySafeDrawingInsets()
        val insets =
            WindowInsetsCompat
                .Builder()
                .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, 20, 0, 0))
                .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, 40))
                .setInsets(WindowInsetsCompat.Type.captionBar(), Insets.of(10, 0, 0, 0))
                .setInsets(WindowInsetsCompat.Type.displayCutout(), Insets.of(0, 0, 30, 0))
                .setInsets(WindowInsetsCompat.Type.systemOverlays(), Insets.of(0, 100, 0, 0))
                .build()

        ViewCompat.dispatchApplyWindowInsets(view, insets)

        assertEquals(11, view.paddingLeft)
        assertEquals(102, view.paddingTop)
        assertEquals(33, view.paddingRight)
        assertEquals(44, view.paddingBottom)
    }

    @Test
    fun `reapplying safe drawing insets does not accumulate padding`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val view = View(context).apply { setPadding(1, 2, 3, 4) }
        view.applySafeDrawingInsets()
        val insets =
            WindowInsetsCompat
                .Builder()
                .setInsets(WindowInsetsCompat.Type.statusBars(), Insets.of(0, 20, 0, 0))
                .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 0, 40))
                .build()

        ViewCompat.dispatchApplyWindowInsets(view, insets)
        ViewCompat.dispatchApplyWindowInsets(view, insets)

        assertEquals(1, view.paddingLeft)
        assertEquals(22, view.paddingTop)
        assertEquals(3, view.paddingRight)
        assertEquals(44, view.paddingBottom)
    }

    private fun createActivity(): Activity =
        Robolectric.buildActivity(Activity::class.java).get().apply {
            setTheme(com.google.android.material.R.style.Theme_Material3_DayNight)
        }

    @Suppress("DEPRECATION")
    private fun navigationBarColor(activity: Activity): Int =
        activity.obtainStyledAttributes(intArrayOf(android.R.attr.navigationBarColor)).use {
            it.getColor(0, Color.MAGENTA)
        }
}
