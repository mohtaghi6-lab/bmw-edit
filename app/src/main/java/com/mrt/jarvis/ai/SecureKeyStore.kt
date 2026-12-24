package com.mrt.jarvis.ai

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.mrt.jarvis.diagnostics.AppLog
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Stores the user's OpenAI key encrypted with an AES-256-GCM key that lives in the Android Keystore
 * (non-exportable). Only the ciphertext + IV are kept in SharedPreferences. The key is never in the
 * source, the APK or git; it is entered by the user in Settings.
 */
class SecureKeyStore(ctx: Context) {
    private val prefs = ctx.getSharedPreferences("mrt1_secure", Context.MODE_PRIVATE)

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        kg.init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build())
        return kg.generateKey()
    }

    fun save(apiKey: String): Boolean = try {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key())
        val ct = c.doFinal(apiKey.trim().toByteArray(Charsets.UTF_8))
        prefs.edit().putString("iv", Base64.encodeToString(c.iv, Base64.NO_WRAP))
            .putString("ct", Base64.encodeToString(ct, Base64.NO_WRAP)).apply()
        true
    } catch (t: Throwable) { AppLog.e("keystore", "encrypt failed", t); false }

    fun load(): String? = try {
        val iv = prefs.getString("iv", null); val ct = prefs.getString("ct", null)
        if (iv == null || ct == null) null else {
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, Base64.decode(iv, Base64.NO_WRAP)))
            String(c.doFinal(Base64.decode(ct, Base64.NO_WRAP)), Charsets.UTF_8)
        }
    } catch (t: Throwable) { AppLog.e("keystore", "decrypt failed", t); null }

    fun has(): Boolean = prefs.contains("ct")

    fun clear() { prefs.edit().clear().apply() }

    /** e.g. "sk-…a1B2" — never shows the full key */
    fun masked(): String? = load()?.let { k -> if (k.length <= 8) "••••" else k.take(3) + "…" + k.takeLast(4) }

    companion object { private const val ALIAS = "mrt1_openai_key" }
}
