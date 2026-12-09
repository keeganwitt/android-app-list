package com.github.keeganwitt.applist

data class AppItemUiModel(
    val packageName: String,
    val appName: String,
    val infoText: String,
    val infoUrl: String? = null,
    val isLoading: Boolean = false,
    val isLaunchable: Boolean = false,
    val scrollbarTimestamp: Long? = null,
)
