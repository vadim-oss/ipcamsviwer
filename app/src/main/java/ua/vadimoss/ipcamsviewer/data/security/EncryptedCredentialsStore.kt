package ua.vadimoss.ipcamsviewer.data.security

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

class EncryptedCredentialsStore(
    context: Context,
) : CredentialsStore {
    private val preferences = EncryptedSharedPreferences.create(
        context,
        FILE_NAME,
        MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build(),
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
    )

    override fun savePassword(ref: String, password: String) {
        preferences.edit().putString(ref, password).apply()
    }

    override fun getPassword(ref: String?): String? =
        ref?.let { preferences.getString(it, null) }

    override fun deletePassword(ref: String?) {
        ref ?: return
        preferences.edit().remove(ref).apply()
    }

    private companion object {
        const val FILE_NAME = "camera_credentials"
    }
}

