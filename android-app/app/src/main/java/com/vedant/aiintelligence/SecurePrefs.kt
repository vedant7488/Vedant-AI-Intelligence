package com.vedant.aiintelligence

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * Keystore-backed encrypted preferences.
 *
 * Migration is copy-then-verify. The plaintext legacy store is cleared only
 * after every value has been verified in encrypted storage; conflicts or
 * unsupported values stop migration without deleting the original data.
 */
object SecurePrefs {
    private const val LEGACY_FILE = "owner_settings"
    private const val ENCRYPTED_FILE = "owner_settings_secure"
    // v2 rechecks stores that may already have received the older v1 marker.
    private const val MIGRATION_MARKER = "__secure_migration_v2_complete"

    @Synchronized
    fun open(context: Context): SharedPreferences {
        val appContext = context.applicationContext
        val masterKey = MasterKey.Builder(appContext)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        val encrypted = EncryptedSharedPreferences.create(
            appContext,
            ENCRYPTED_FILE,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
        migrateLegacy(appContext, encrypted)
        return encrypted
    }

    private fun migrateLegacy(context: Context, encrypted: SharedPreferences) {
        val legacy = context.getSharedPreferences(LEGACY_FILE, Context.MODE_PRIVATE)
        if (encrypted.getBoolean(MIGRATION_MARKER, false)) {
            // Earlier releases retained this already-migrated plaintext file for recovery.
            // Its encrypted counterpart was verified before the marker was written.
            if (legacy.all.isNotEmpty()) {
                check(legacy.edit().clear().commit()) {
                    "Verified plaintext legacy preferences could not be cleared"
                }
            }
            return
        }

        val oldValues = legacy.all
        val editor = encrypted.edit()

        for ((key, value) in oldValues) {
            if (key == MIGRATION_MARKER) continue

            if (encrypted.contains(key)) {
                check(encrypted.all[key] == value) {
                    "Encrypted preferences conflict for key: $key"
                }
                continue
            }

            when (value) {
                is String -> editor.putString(key, value)
                is Int -> editor.putInt(key, value)
                is Long -> editor.putLong(key, value)
                is Boolean -> editor.putBoolean(key, value)
                is Float -> editor.putFloat(key, value)
                is Set<*> -> {
                    check(value.all { it is String }) {
                        "Unsupported set value in legacy preferences for key: $key"
                    }
                    editor.putStringSet(key, value.filterIsInstance<String>().toSet())
                }
                else -> error("Unsupported legacy preference type for key: $key")
            }
        }

        check(editor.commit()) {
            "Encrypted preferences migration could not be committed"
        }
        for ((key, value) in oldValues) {
            if (key == MIGRATION_MARKER) continue
            check(encrypted.contains(key) && encrypted.all[key] == value) {
                "Encrypted preferences verification failed for key: $key"
            }
        }
        check(encrypted.edit().putBoolean(MIGRATION_MARKER, true).commit()) {
            "Encrypted preferences migration marker could not be saved"
        }
        // The encrypted copy and migration marker are now committed and verified.
        // Remove the plaintext legacy copy so sensitive settings are not left readable.
        check(legacy.edit().clear().commit()) {
            "Verified plaintext legacy preferences could not be cleared"
        }
    }
}
