package com.uncap.navigator.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.nio.ByteBuffer
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

object KeystoreVault {
    private const val PROVIDER = "AndroidKeyStore"
    private const val ALIAS = "uncap_vault_key_v1"
    private const val TRANSFORM = "AES/GCM/NoPadding"

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance(PROVIDER).apply { load(null) }
        (ks.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val gen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER)
        gen.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .build()
        )
        return gen.generateKey()
    }

    fun encrypt(plain: String): String {
        if (plain.isEmpty()) return ""
        return runCatching {
            val c = Cipher.getInstance(TRANSFORM)
            c.init(Cipher.ENCRYPT_MODE, key())
            val ct = c.doFinal(plain.toByteArray(Charsets.UTF_8))
            val buf = ByteBuffer.allocate(1 + c.iv.size + ct.size)
            buf.put(c.iv.size.toByte()).put(c.iv).put(ct)
            "UC1:" + Base64.encodeToString(buf.array(), Base64.NO_WRAP)
        }.getOrDefault(plain)
    }

    fun decrypt(enc: String): String {
        if (enc.isEmpty() || !enc.startsWith("UC1:")) return enc
        return runCatching {
            val buf = ByteBuffer.wrap(Base64.decode(enc.removePrefix("UC1:"), Base64.NO_WRAP))
            val iv = ByteArray(buf.get().toInt()).also { buf.get(it) }
            val ct = ByteArray(buf.remaining()).also { buf.get(it) }
            val c = Cipher.getInstance(TRANSFORM)
            c.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, iv))
            String(c.doFinal(ct), Charsets.UTF_8)
        }.getOrDefault("")
    }
}
