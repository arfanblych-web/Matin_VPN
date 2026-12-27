package com.matin.vpn

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONArray
import java.nio.ByteBuffer
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Stores VPN profile links encrypted with an AES key held by Android Keystore.
 * The key is non-exportable and the encrypted data stays in app-private storage.
 */
class ProfileStore(context: Context) {
    private val preferences = context.applicationContext
        .getSharedPreferences("matin_vpn_secure_profiles", Context.MODE_PRIVATE)

    fun load(): List<String> {
        val encrypted = preferences.getString(DATA_KEY, null) ?: return emptyList()
        return try {
            val plainText = decrypt(Base64.decode(encrypted, Base64.NO_WRAP))
            val array = JSONArray(plainText)
            List(array.length()) { index -> array.getString(index) }
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun loadWithDefault(defaultProfile: String): List<String> {
        val profiles = load().toMutableList()
        if (!preferences.getBoolean(DEFAULT_PROFILE_SEEDED, false)) {
            if (defaultProfile !in profiles) profiles.add(defaultProfile)
            if (save(profiles)) {
                preferences.edit().putBoolean(DEFAULT_PROFILE_SEEDED, true).apply()
            }
        }
        return profiles
    }

    fun save(profiles: List<String>): Boolean {
        return try {
            val array = JSONArray()
            profiles.forEach { array.put(it) }
            val encrypted = encrypt(array.toString())
            preferences.edit()
                .putString(DATA_KEY, Base64.encodeToString(encrypted, Base64.NO_WRAP))
                .commit()
        } catch (_: Exception) {
            false
        }
    }

    private fun encrypt(value: String): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val encrypted = cipher.doFinal(value.toByteArray(Charsets.UTF_8))
        return ByteBuffer.allocate(4 + cipher.iv.size + encrypted.size)
            .putInt(cipher.iv.size)
            .put(cipher.iv)
            .put(encrypted)
            .array()
    }

    private fun decrypt(payload: ByteArray): String {
        val buffer = ByteBuffer.wrap(payload)
        val ivLength = buffer.int
        require(ivLength in 12..16 && ivLength <= buffer.remaining())
        val iv = ByteArray(ivLength)
        buffer.get(iv)
        val encrypted = ByteArray(buffer.remaining())
        buffer.get(encrypted)

        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
        return String(cipher.doFinal(encrypted), Charsets.UTF_8)
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEY_STORE).apply { load(null) }
        val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
        if (existing != null) return existing

        val generator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            ANDROID_KEY_STORE
        )
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build()
        )
        return generator.generateKey()
    }

    private companion object {
        const val DATA_KEY = "encrypted_profiles"
        const val DEFAULT_PROFILE_SEEDED = "default_vless_profile_seeded"
        const val KEY_ALIAS = "matin_vpn_profiles_aes_key"
        const val ANDROID_KEY_STORE = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}
