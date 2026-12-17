package id.ikhwan.qrissoundbox

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.nio.charset.StandardCharsets
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

object SecureStore {
    private const val KEY_ALIAS = "qris_soundbox_device_token"
    private const val PREFS = "qris_soundbox_secure"
    private const val TOKEN_KEY = "device_token"

    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore")
        store.load(null)
        val existing = store.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            "AndroidKeyStore"
        )
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }

    fun saveDeviceToken(context: Context, token: String) {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (token.isBlank()) {
            prefs.edit().remove(TOKEN_KEY).apply()
            return
        }

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val encrypted = cipher.doFinal(token.toByteArray(StandardCharsets.UTF_8))
        val payload = cipher.iv + encrypted
        prefs.edit()
            .putString(TOKEN_KEY, Base64.encodeToString(payload, Base64.NO_WRAP))
            .apply()
    }

    fun readDeviceToken(context: Context): String {
        return try {
            val encoded = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(TOKEN_KEY, null) ?: return ""
            val payload = Base64.decode(encoded, Base64.NO_WRAP)
            if (payload.size <= 12) return ""

            val iv = payload.copyOfRange(0, 12)
            val ciphertext = payload.copyOfRange(12, payload.size)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
            String(cipher.doFinal(ciphertext), StandardCharsets.UTF_8)
        } catch (_: Exception) {
            ""
        }
    }
}

object AppConfig {
    private const val PREFS = "qris_soundbox_config"
    const val DEFAULT_API = "https://qris-soundbox-api.ikhwaneffect97.workers.dev"

    private fun prefs(context: Context) =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun save(
        context: Context,
        apiUrl: String,
        token: String,
        voiceId: String,
        requireQris: Boolean
    ) {
        prefs(context).edit()
            .putString("api_url", apiUrl.trim().trimEnd('/'))
            .putString("voice_id", voiceId.trim())
            .putBoolean("require_qris", requireQris)
            .apply()
        SecureStore.saveDeviceToken(context, token.trim())
    }

    fun apiUrl(context: Context): String =
        prefs(context).getString("api_url", DEFAULT_API) ?: DEFAULT_API

    fun token(context: Context): String = SecureStore.readDeviceToken(context)

    fun voiceId(context: Context): String =
        prefs(context).getString("voice_id", "") ?: ""

    fun requireQris(context: Context): Boolean =
        prefs(context).getBoolean("require_qris", true)

    fun setLastEvent(context: Context, message: String) {
        prefs(context).edit().putString("last_event", message).apply()
    }

    fun lastEvent(context: Context): String =
        prefs(context).getString("last_event", "Belum ada notifikasi yang diproses.") 
            ?: "Belum ada notifikasi yang diproses."
}
