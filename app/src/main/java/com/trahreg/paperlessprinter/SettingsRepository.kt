package com.trahreg.paperlessprinter

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.nio.ByteBuffer
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class SettingsRepository(context: Context) {
    private val preferences =
        context.getSharedPreferences("paperless_settings", Context.MODE_PRIVATE)

    fun load(): ServerSettings {
        val encryptedToken = preferences.getString(KEY_TOKEN, null)
        val token = encryptedToken?.let(::decryptToken).orEmpty()
        return ServerSettings(
            serverUrl = preferences.getString(KEY_URL, DEFAULT_URL).orEmpty(),
            apiToken = token,
            defaultTags = preferences.getString(KEY_TAGS, "").orEmpty()
                .split(",").map(String::trim).filter(String::isNotEmpty),
            correspondent = preferences.getString(KEY_CORRESPONDENT, "").orEmpty(),
            documentType = preferences.getString(KEY_DOCUMENT_TYPE, "").orEmpty(),
            createdDate = preferences.getString(KEY_CREATED_DATE, "").orEmpty(),
        )
    }

    fun save(settings: ServerSettings) {
        val editor = preferences.edit()
            .putString(KEY_URL, settings.serverUrl.trim().trimEnd('/'))
            .putString(KEY_TAGS, settings.defaultTags.joinToString(", "))
            .putString(KEY_CORRESPONDENT, settings.correspondent.trim())
            .putString(KEY_DOCUMENT_TYPE, settings.documentType.trim())
            .putString(KEY_CREATED_DATE, settings.createdDate.trim())
        if (settings.apiToken.isBlank()) {
            editor.remove(KEY_TOKEN)
        } else {
            editor.putString(KEY_TOKEN, encryptToken(settings.apiToken.trim()))
        }
        check(editor.commit()) { "Could not save settings." }
    }

    private fun encryptToken(token: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateKey())
        val encrypted = cipher.doFinal(token.toByteArray(Charsets.UTF_8))
        val payload = ByteBuffer.allocate(cipher.iv.size + encrypted.size)
            .put(cipher.iv)
            .put(encrypted)
            .array()
        return Base64.encodeToString(payload, Base64.NO_WRAP)
    }

    private fun decryptToken(encoded: String): String {
        val payload = Base64.decode(encoded, Base64.NO_WRAP)
        require(payload.size > GCM_IV_LENGTH) { "Saved API token is invalid; enter it again." }
        val buffer = ByteBuffer.wrap(payload)
        val iv = ByteArray(GCM_IV_LENGTH).also(buffer::get)
        val encrypted = ByteArray(buffer.remaining()).also(buffer::get)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, getOrCreateKey(), GCMParameterSpec(128, iv))
        return cipher.doFinal(encrypted).toString(Charsets.UTF_8)
    }

    private fun getOrCreateKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEY_STORE).apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEY_STORE).run {
            init(
                KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setRandomizedEncryptionRequired(true)
                    .build(),
            )
            generateKey()
        }
    }

    private companion object {
        const val KEY_URL = "server_url"
        const val KEY_TOKEN = "encrypted_api_token"
        const val KEY_TAGS = "default_tags"
        const val KEY_CORRESPONDENT = "default_correspondent"
        const val KEY_DOCUMENT_TYPE = "default_document_type"
        const val KEY_CREATED_DATE = "default_created_date"
        const val KEY_ALIAS = "paperless_api_token"
        const val ANDROID_KEY_STORE = "AndroidKeyStore"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val GCM_IV_LENGTH = 12
        const val DEFAULT_URL = "http://192.168.69.7:8077"
    }
}
