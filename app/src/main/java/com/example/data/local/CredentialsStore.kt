package com.example.data.local

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.example.data.model.S3Credentials
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class CredentialsStore(context: Context) {

    private val encryptedPrefs: SharedPreferences = createEncryptedPrefs(context.applicationContext)

    private val _credentials = MutableStateFlow(readCurrentCredentials())
    val credentials: StateFlow<S3Credentials> = _credentials.asStateFlow()

    fun current(): S3Credentials = _credentials.value

    fun save(accessKey: String, secretKey: String) {
        val cleanAccess = accessKey.trim()
        val cleanSecret = secretKey.trim()
        encryptedPrefs.edit()
            .putString(KEY_ACCESS, cleanAccess)
            .putString(KEY_SECRET, cleanSecret)
            .apply()
        _credentials.value = S3Credentials(
            accessKey = cleanAccess,
            secretKey = cleanSecret
        )
    }

    fun clear() {
        encryptedPrefs.edit()
            .remove(KEY_ACCESS)
            .remove(KEY_SECRET)
            .apply()
        _credentials.value = S3Credentials()
    }

    private fun readCurrentCredentials(): S3Credentials {
        return S3Credentials(
            accessKey = encryptedPrefs.getString(KEY_ACCESS, "").orEmpty(),
            secretKey = encryptedPrefs.getString(KEY_SECRET, "").orEmpty()
        )
    }

    private fun createEncryptedPrefs(context: Context): SharedPreferences {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()

        return try {
            EncryptedSharedPreferences.create(
                context,
                PREFS_FILE_NAME,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        } catch (_: Exception) {
            // Recover gracefully if keystore state was invalidated after device restore
            context.deleteSharedPreferences(PREFS_FILE_NAME)
            EncryptedSharedPreferences.create(
                context,
                PREFS_FILE_NAME,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        }
    }

    companion object {
        private const val PREFS_FILE_NAME = "wayback_s3_credentials"
        private const val KEY_ACCESS = "s3_access_key"
        private const val KEY_SECRET = "s3_secret_key"
    }
}
