package com.example.data.local

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.example.data.model.S3Credentials
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.security.KeyStore

class CredentialsStore(context: Context) {

    private val appContext: Context = context.applicationContext

    @Volatile
    private var encryptedPrefs: SharedPreferences = createOrResetEncryptedPrefs(appContext)

    private val _credentials = MutableStateFlow(readCurrentCredentials())
    val credentials: StateFlow<S3Credentials> = _credentials.asStateFlow()

    fun current(): S3Credentials = _credentials.value

    fun save(accessKey: String, secretKey: String) {
        val cleanAccess = accessKey.trim()
        val cleanSecret = secretKey.trim()
        val saved = runCatching {
            encryptedPrefs.edit()
                .putString(KEY_ACCESS, cleanAccess)
                .putString(KEY_SECRET, cleanSecret)
                .commit()
        }.getOrDefault(false)

        if (!saved) {
            // Reinitialize keystore & encrypted prefs once if key alias was invalidated
            encryptedPrefs = resetAndRecreateEncryptedPrefs(appContext)
            runCatching {
                encryptedPrefs.edit()
                    .putString(KEY_ACCESS, cleanAccess)
                    .putString(KEY_SECRET, cleanSecret)
                    .commit()
            }
        }

        _credentials.value = S3Credentials(
            accessKey = cleanAccess,
            secretKey = cleanSecret
        )
    }

    fun clear() {
        runCatching {
            encryptedPrefs.edit()
                .remove(KEY_ACCESS)
                .remove(KEY_SECRET)
                .commit()
        }.onFailure {
            appContext.deleteSharedPreferences(PREFS_FILE_NAME)
            encryptedPrefs = resetAndRecreateEncryptedPrefs(appContext)
        }
        _credentials.value = S3Credentials()
    }

    private fun readCurrentCredentials(): S3Credentials {
        return runCatching {
            S3Credentials(
                accessKey = encryptedPrefs.getString(KEY_ACCESS, "").orEmpty(),
                secretKey = encryptedPrefs.getString(KEY_SECRET, "").orEmpty()
            )
        }.getOrElse {
            encryptedPrefs = resetAndRecreateEncryptedPrefs(appContext)
            S3Credentials()
        }
    }

    private fun createOrResetEncryptedPrefs(context: Context): SharedPreferences {
        return runCatching {
            buildEncryptedPrefs(context)
        }.getOrElse {
            resetAndRecreateEncryptedPrefs(context)
        }
    }

    private fun resetAndRecreateEncryptedPrefs(context: Context): SharedPreferences {
        runCatching { context.deleteSharedPreferences(PREFS_FILE_NAME) }
        runCatching {
            val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE)
            keyStore.load(null)
            if (keyStore.containsAlias(MasterKey.DEFAULT_MASTER_KEY_ALIAS)) {
                keyStore.deleteEntry(MasterKey.DEFAULT_MASTER_KEY_ALIAS)
            }
        }
        return runCatching {
            buildEncryptedPrefs(context)
        }.getOrElse {
            // Last-resort private prefs fallback only if hardware Keystore is unavailable (e.g. JVM tests)
            context.getSharedPreferences(FALLBACK_PREFS_FILE_NAME, Context.MODE_PRIVATE)
        }
    }

    private fun buildEncryptedPrefs(context: Context): SharedPreferences {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()

        return EncryptedSharedPreferences.create(
            context,
            PREFS_FILE_NAME,
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val PREFS_FILE_NAME = "wayback_s3_credentials"
        private const val FALLBACK_PREFS_FILE_NAME = "wayback_s3_credentials_fallback"
        private const val KEY_ACCESS = "s3_access_key"
        private const val KEY_SECRET = "s3_secret_key"
    }
}
