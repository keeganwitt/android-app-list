package com.github.keeganwitt.applist

import java.text.DateFormat
import java.util.Date
import java.util.Locale

enum class AppInfoField(
    val titleResId: Int,
    val requiresUsageStats: Boolean = false,
    val isSize: Boolean = false,
    internal val isDate: Boolean = false,
    val isExportable: Boolean = true,
) {
    APP_NAME(R.string.appInfoField_appName, isExportable = false) {
        override fun getValue(app: App) = null
    },
    PACKAGE_NAME(R.string.appInfoField_packageName, isExportable = false) {
        override fun getValue(app: App) = app.packageName
    },
    APK_SIZE(R.string.appInfoField_apkSize, isSize = true) {
        override fun getValue(app: App) = app.sizes.apkBytes
    },
    APP_SIZE(R.string.appInfoField_appSize, requiresUsageStats = true, isSize = true) {
        override fun getValue(app: App) = app.sizes.appBytes
    },
    ARCHIVED(R.string.appInfoField_archived) {
        override fun getValue(app: App) = app.archived
    },
    CACHE_SIZE(R.string.appInfoField_cacheSize, requiresUsageStats = true, isSize = true) {
        override fun getValue(app: App) = app.sizes.cacheBytes
    },
    DATA_SIZE(R.string.appInfoField_dataSize, requiresUsageStats = true, isSize = true) {
        override fun getValue(app: App) = app.sizes.dataBytes
    },
    ENABLED(R.string.appInfoField_enabled) {
        override fun getValue(app: App) = app.enabled
    },
    EXISTS_IN_APP_STORE(R.string.appInfoField_exists_in_app_store) {
        override fun getValue(app: App) = app.existsInStore
    },
    EXTERNAL_CACHE_SIZE(R.string.appInfoField_externalCacheSize, requiresUsageStats = true, isSize = true) {
        override fun getValue(app: App) = app.sizes.externalCacheBytes
    },
    FIRST_INSTALLED(R.string.appInfoField_firstInstalled, isDate = true) {
        override fun getValue(app: App) = app.firstInstalled
    },
    GRANTED_PERMISSIONS(R.string.appInfoField_grantedPermissions) {
        override fun getValue(app: App) = app.grantedPermissionsCount
    },
    LAST_UPDATED(R.string.appInfoField_lastUpdated, isDate = true) {
        override fun getValue(app: App) = app.lastUpdated
    },
    LAST_USED(R.string.appInfoField_lastUsed, requiresUsageStats = true, isDate = true) {
        override fun getValue(app: App) = app.lastUsed
    },
    MIN_SDK(R.string.appInfoField_minSdk) {
        override fun getValue(app: App) = app.minSdk
    },
    PACKAGE_MANAGER(R.string.appInfoField_packageManager) {
        override fun getValue(app: App) = app.installerName
    },
    REQUESTED_PERMISSIONS(R.string.appInfoField_requestedPermissions) {
        override fun getValue(app: App) = app.requestedPermissionsCount
    },
    STORE_URL(R.string.appInfoField_storeUrl) {
        override fun getValue(app: App) = app.storeUrl
    },
    TARGET_SDK(R.string.appInfoField_targetSdk) {
        override fun getValue(app: App) = app.targetSdk
    },
    TOTAL_SIZE(R.string.appInfoField_totalSize, requiresUsageStats = true, isSize = true) {
        override fun getValue(app: App) = app.sizes.totalBytes
    },
    VERSION(R.string.appInfoField_version) {
        override fun getValue(app: App) = app.versionName
    },
    ;

    abstract fun getValue(app: App): Comparable<*>?

    open fun getFormattedValue(
        app: App,
        unknownValue: String = "",
        loadingFailedValue: String? = null,
    ): String {
        if (loadingFailedValue != null && this in app.failedFields) return loadingFailedValue
        val value = getValue(app)
        return when {
            isDate -> {
                val timestamp = value as? Long
                if (timestamp == null || timestamp == 0L) {
                    unknownValue
                } else {
                    formatDate(timestamp)
                }
            }

            isSize -> {
                val size = value as? Long
                if (size == null || (size == 0L && (this == APK_SIZE || this == TOTAL_SIZE))) {
                    unknownValue
                } else {
                    size.toString()
                }
            }

            else -> {
                value?.toString() ?: unknownValue
            }
        }
    }

    protected fun formatDate(timestamp: Long?): String =
        timestamp?.let {
            val currentLocale = Locale.getDefault()
            var cache = dateFormatCache.get()!!
            if (cache.locale != currentLocale) {
                cache = DateFormatCache(currentLocale, DateFormat.getDateTimeInstance())
                dateFormatCache.set(cache)
            }
            cache.dateFormat.format(Date(it))
        } ?: ""

    private class DateFormatCache(
        val locale: Locale,
        val dateFormat: DateFormat,
    )

    companion object {
        val DEFAULT = VERSION

        private val dateFormatCache =
            object : ThreadLocal<DateFormatCache>() {
                override fun initialValue(): DateFormatCache {
                    val locale = Locale.getDefault()
                    return DateFormatCache(locale, DateFormat.getDateTimeInstance())
                }
            }
    }
}
