package com.phoneguard.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** App settings. The Gmail app password is stored encrypted with a key kept in the phone's secure hardware. */
class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("phoneguard", Context.MODE_PRIVATE)

    var protectionOn: Boolean
        get() = sp.getBoolean("protectionOn", false)
        set(v) = sp.edit().putBoolean("protectionOn", v).apply()

    /** Take the photo after this many wrong attempts in a row (1–3). */
    var threshold: Int
        get() = sp.getInt("threshold", 1)
        set(v) = sp.edit().putInt("threshold", v.coerceIn(1, 3)).apply()

    var emailOn: Boolean
        get() = sp.getBoolean("emailOn", false)
        set(v) = sp.edit().putBoolean("emailOn", v).apply()

    var gmailAddress: String
        get() = sp.getString("gmail", "") ?: ""
        set(v) = sp.edit().putString("gmail", v.trim()).apply()

    var sendTo: String
        get() = sp.getString("sendTo", "") ?: ""
        set(v) = sp.edit().putString("sendTo", v.trim()).apply()

    var lastCaptureAt: Long
        get() = sp.getLong("lastCaptureAt", 0L)
        set(v) = sp.edit().putLong("lastCaptureAt", v).apply()

    var appPassword: String
        get() = sp.getString("appPassword", null)?.let { Secret.decrypt(it) } ?: ""
        set(v) {
            val clean = v.replace(" ", "")
            sp.edit().putString("appPassword", if (clean.isEmpty()) null else Secret.encrypt(clean)).apply()
        }

    val hasAppPassword: Boolean get() = sp.getString("appPassword", null) != null

    /** Where emails go: the "send to" address, or the Gmail itself if empty. */
    fun recipient(): String = sendTo.ifBlank { gmailAddress }

    fun emailReady(): Boolean = emailOn && gmailAddress.contains("@") && hasAppPassword
}

/** AES-GCM with a key that never leaves the Android Keystore. */
private object Secret {
    private const val ALIAS = "phoneguard_secret"

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build(),
        )
        return gen.generateKey()
    }

    fun encrypt(plain: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        val out = cipher.iv + cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(out, Base64.NO_WRAP)
    }

    fun decrypt(stored: String): String? = runCatching {
        val bytes = Base64.decode(stored, Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes.copyOfRange(0, 12)))
        String(cipher.doFinal(bytes.copyOfRange(12, bytes.size)), Charsets.UTF_8)
    }.getOrNull()
}
