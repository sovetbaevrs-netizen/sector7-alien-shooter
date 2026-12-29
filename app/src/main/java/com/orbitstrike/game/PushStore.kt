package com.orbitstrike.game

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

// Test credentials and previous FCM tokens never enter WebView or work input.
internal object PushStore {
    private const val ALIAS = "roy.push.v1"
    @Synchronized private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(ALIAS,null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore").run {
            init(KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).build())
            generateKey()
        }
    }
    fun put(ctx: Context, field: String, value: String) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE,key())
        cipher.updateAAD(field.toByteArray())
        val data = cipher.iv + cipher.doFinal(value.toByteArray())
        check(Push.prefs(ctx).edit().putString(field,Base64.encodeToString(data,Base64.NO_WRAP)).commit())
    }
    fun read(ctx: Context, field: String): String? {
        val encoded = Push.prefs(ctx).getString(field,null) ?: return null
        val data = Base64.decode(encoded,Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE,key(),GCMParameterSpec(128,data,0,12))
        cipher.updateAAD(field.toByteArray())
        return String(cipher.doFinal(data,12,data.size-12),Charsets.UTF_8)
    }
}
