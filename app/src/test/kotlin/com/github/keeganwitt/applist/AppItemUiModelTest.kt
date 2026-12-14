package com.github.keeganwitt.applist

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale

class AppItemUiModelTest {
    @Test
    fun `scrollbar label follows the active alphabetical sort`() {
        val item = AppItemUiModel("com.test.app", " instagram", "")
        val locale = Locale.forLanguageTag("tr")

        assertEquals("İ", item.scrollbarLabel(AppInfoField.APP_NAME, locale, ::formatMonthYear))
        assertEquals("C", item.scrollbarLabel(AppInfoField.PACKAGE_NAME, locale, ::formatMonthYear))
        assertNull(item.scrollbarLabel(AppInfoField.PACKAGE_MANAGER, locale, ::formatMonthYear))
    }

    @Test
    fun `scrollbar label supports numbers and supplementary letters and groups symbols`() {
        val item = AppItemUiModel("com.test.app", "", "")

        assertEquals("#", item.scrollbarLabel(AppInfoField.APP_NAME, Locale.ROOT, ::formatMonthYear))
        assertEquals("#", item.copy(appName = "★ Test").scrollbarLabel(AppInfoField.APP_NAME, Locale.ROOT, ::formatMonthYear))
        assertEquals("7", item.copy(appName = "7-Zip").scrollbarLabel(AppInfoField.APP_NAME, Locale.ROOT, ::formatMonthYear))
        assertEquals("𐐀", item.copy(appName = "𐐨 test").scrollbarLabel(AppInfoField.APP_NAME, Locale.ROOT, ::formatMonthYear))
    }

    @Test
    fun `scrollbar uses the formatted value for numeric fields and version names`() {
        val fields =
            mapOf(
                AppInfoField.VERSION to "10.0-beta",
                AppInfoField.APP_SIZE to "84 MB",
                AppInfoField.MIN_SDK to "24",
                AppInfoField.TARGET_SDK to "35",
                AppInfoField.GRANTED_PERMISSIONS to "0",
                AppInfoField.REQUESTED_PERMISSIONS to "12",
            )
        //noinspection DestructingShortFormNameMismatch
        for ((field, value) in fields) {
            val item = AppItemUiModel("com.test.app", "Test App", value)
            assertEquals(value, item.scrollbarLabel(field, Locale.ROOT, ::formatMonthYear))
        }
    }

    @Test
    fun `scrollbar uses month and year for dates and preserves missing date messages`() {
        val item = AppItemUiModel("com.test.app", "Test App", "Dec 8, 2026", scrollbarTimestamp = 42L)
        for (field in listOf(AppInfoField.FIRST_INSTALLED, AppInfoField.LAST_UPDATED, AppInfoField.LAST_USED)) {
            assertEquals("month for 42", item.scrollbarLabel(field, Locale.ROOT, ::formatMonthYear))
        }
        val unknown = item.copy(infoText = "Unknown", scrollbarTimestamp = null)
        assertEquals("Unknown", unknown.scrollbarLabel(AppInfoField.LAST_USED, Locale.ROOT, ::formatMonthYear))
    }

    private fun formatMonthYear(timestamp: Long): String = "month for $timestamp"

    @Test
    fun `given AppItemUiModel, when created with all fields, then all fields are set correctly`() {
        val model =
            AppItemUiModel(
                packageName = "com.test.app",
                appName = "Test App",
                infoText = "1.0.0",
            )

        assertEquals("com.test.app", model.packageName)
        assertEquals("Test App", model.appName)
        assertEquals("1.0.0", model.infoText)
        assertEquals(null, model.infoUrl)
        assertFalse(model.isLoading)
    }

    @Test
    fun `given AppItemUiModel created with infoUrl, then infoUrl is set`() {
        val model =
            AppItemUiModel(
                packageName = "com.test.app",
                appName = "Test App",
                infoText = "https://test.url",
                infoUrl = "https://test.url",
            )

        assertEquals("https://test.url", model.infoUrl)
    }

    @Test
    fun `given AppItemUiModel created with isLoading true, then isLoading is true`() {
        val model =
            AppItemUiModel(
                packageName = "com.test.app",
                appName = "Test App",
                infoText = "1.0.0",
                isLoading = true,
            )

        assertTrue(model.isLoading)
    }

    @Test
    fun `given two AppItemUiModel instances with same data, when compared, then they are equal`() {
        val model1 =
            AppItemUiModel(
                packageName = "com.test.app",
                appName = "Test App",
                infoText = "1.0.0",
            )

        val model2 =
            AppItemUiModel(
                packageName = "com.test.app",
                appName = "Test App",
                infoText = "1.0.0",
            )

        assertEquals(model1.packageName, model2.packageName)
        assertEquals(model1.appName, model2.appName)
        assertEquals(model1.infoText, model2.infoText)
    }

    @Test
    fun `given AppItemUiModel, when copy with modified field, then only that field changes`() {
        val model =
            AppItemUiModel(
                packageName = "com.test.app",
                appName = "Test App",
                infoText = "1.0.0",
            )

        val modifiedModel = model.copy(infoText = "2.0.0")

        assertEquals("2.0.0", modifiedModel.infoText)
        assertEquals(model.packageName, modifiedModel.packageName)
        assertEquals(model.appName, modifiedModel.appName)
    }

    @Test
    fun `given AppItemUiModel with empty strings, when created, then empty strings are preserved`() {
        val model =
            AppItemUiModel(
                packageName = "",
                appName = "",
                infoText = "",
            )

        assertEquals("", model.packageName)
        assertEquals("", model.appName)
        assertEquals("", model.infoText)
    }

    @Test
    fun `given AppItemUiModel with special characters, when created, then special characters are preserved`() {
        val model =
            AppItemUiModel(
                packageName = "com.test.app-special_123",
                appName = "Test & App <tag>",
                infoText = "Version \"1.0\" & 'more'",
            )

        assertEquals("com.test.app-special_123", model.packageName)
        assertEquals("Test & App <tag>", model.appName)
        assertEquals("Version \"1.0\" & 'more'", model.infoText)
    }
}
