package com.github.keeganwitt.applist

import android.os.Bundle
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.preference.ListPreference
import androidx.preference.PreferenceFragmentCompat
import androidx.preference.SwitchPreferenceCompat
import com.github.keeganwitt.applist.databinding.ActivitySettingsBinding
import com.github.keeganwitt.applist.utils.PermissionUtils
import com.github.keeganwitt.applist.utils.applySafeDrawingInsets
import com.github.keeganwitt.applist.utils.enableLegacyEdgeToEdge
import com.github.keeganwitt.applist.utils.nightMode
import com.github.keeganwitt.applist.utils.updateSystemBarAppearance

class SettingsActivity : AppCompatActivity() {
    private lateinit var binding: ActivitySettingsBinding

    override fun onCreate(savedInstanceState: Bundle?) {
        enableLegacyEdgeToEdge()
        super.onCreate(savedInstanceState)
        binding = ActivitySettingsBinding.inflate(layoutInflater)
        setContentView(binding.root)
        binding.root.applySafeDrawingInsets()
        updateSystemBarAppearance()

        setSupportActionBar(binding.toolbar)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)

        if (savedInstanceState == null) {
            supportFragmentManager
                .beginTransaction()
                .replace(R.id.settings_container, SettingsFragment())
                .commit()
        }
    }

    class SettingsFragment : PreferenceFragmentCompat() {
        override fun onCreatePreferences(
            savedInstanceState: Bundle?,
            rootKey: String?,
        ) {
            setPreferencesFromResource(R.xml.settings_preferences, rootKey)

            findPreference<SwitchPreferenceCompat>(AppSettings.KEY_CRASH_REPORTING_ENABLED)
                ?.setOnPreferenceChangeListener { _, newValue ->
                    val enabled = newValue as Boolean
                    try {
                        val crashlytics =
                            com.google.firebase.crashlytics.FirebaseCrashlytics
                                .getInstance()
                        crashlytics.isCrashlyticsCollectionEnabled = enabled
                        if (!enabled) {
                            crashlytics.deleteUnsentReports()
                        }
                    } catch (e: Throwable) {
                        android.util.Log.w(
                            "SettingsActivity",
                            "Failed to update Firebase Crashlytics",
                            e,
                        )
                    }
                    true
                }

            findPreference<ListPreference>(AppSettings.KEY_THEME_MODE)
                ?.setOnPreferenceChangeListener { _, newValue ->
                    val mode = AppSettings.ThemeMode.valueOf(newValue as String)
                    AppCompatDelegate
                        .setDefaultNightMode(mode.nightMode)
                    true
                }

            findPreference<SwitchPreferenceCompat>(AppSettings.KEY_INCLUDE_USAGE_STATS_IN_EXPORT)
                ?.setOnPreferenceChangeListener { _, newValue ->
                    val enabled = newValue as Boolean
                    if (enabled && !PermissionUtils.hasUsageStatsPermission(requireContext())) {
                        PermissionUtils.requestUsageStatsPermission(requireActivity())
                    }
                    true
                }
        }
    }
}
