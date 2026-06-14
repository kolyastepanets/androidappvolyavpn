package com.volya.vpn.data.local

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKeys

class WgKeyStore(context: Context) {

    private val prefs: SharedPreferences = EncryptedSharedPreferences.create(
        "volya_secure_prefs",
        MasterKeys.getOrCreate(MasterKeys.AES256_GCM_SPEC),
        context,
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )

    fun savePrivateKey(base64: String) {
        prefs.edit().putString(KEY_WG_PRIVATE, base64).apply()
    }

    fun getPrivateKey(): String? {
        return prefs.getString(KEY_WG_PRIVATE, null)
    }

    fun clear() {
        prefs.edit().remove(KEY_WG_PRIVATE).apply()
    }

    companion object {
        private const val KEY_WG_PRIVATE = "wg_private_key"
    }
}
