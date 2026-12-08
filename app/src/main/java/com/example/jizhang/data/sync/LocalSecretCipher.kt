package com.example.jizhang.data.sync

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * 使用 Android Keystore 硬件/系统密钥加密本地持久化敏感凭据（WebDAV 密码与 E2E 同步口令）。
 * - 密文格式：`enc:v1:<base64(12-byte IV + ciphertext + 16-byte GCM tag)>`
 * - 兼容旧版明文配置：未带前缀的值直接原样返回，下次保存时自动升级为密文。
 * - JVM 测试注入临时密钥；生产环境无法加密时不写入凭据。
 */
object LocalSecretCipher {
    internal const val PREFIX = "enc:v1:"
    private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
    private const val KEY_ALIAS = "jizhang_local_sync_secrets_v1"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val IV_BYTES = 12
    private const val TAG_BITS = 128

    @Volatile
    internal var testKeyOverride: SecretKey? = null

    fun encrypt(plain: String): String {
        if (plain.isEmpty()) return plain
        val key = checkNotNull(resolveSecretKey()) { "系统密钥不可用，未保存云同步凭据" }
        return try {
            val cipher = Cipher.getInstance(TRANSFORMATION)
            if (testKeyOverride != null) {
                val iv = ByteArray(IV_BYTES).also { SecureRandom().nextBytes(it) }
                cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
                val cipherBytes = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
                encodeEnvelope(iv, cipherBytes)
            } else {
                // AndroidKeyStore 强制由 Keystore 自身生成随机 IV
                cipher.init(Cipher.ENCRYPT_MODE, key)
                val iv = cipher.iv
                val cipherBytes = cipher.doFinal(plain.toByteArray(Charsets.UTF_8))
                encodeEnvelope(iv, cipherBytes)
            }
        } catch (e: Exception) {
            throw IllegalStateException("本地安全加密失败，已拒绝明文落盘", e)
        }
    }

    fun decrypt(stored: String): String {
        if (stored.isEmpty() || !stored.startsWith(PREFIX)) return stored
        val key = resolveSecretKey() ?: return ""
        return runCatching {
            val payload = Base64.getDecoder().decode(stored.removePrefix(PREFIX))
            if (payload.size <= IV_BYTES) return@runCatching ""
            val iv = payload.copyOfRange(0, IV_BYTES)
            val cipherBytes = payload.copyOfRange(IV_BYTES, payload.size)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(TAG_BITS, iv))
            cipher.doFinal(cipherBytes).toString(Charsets.UTF_8)
        }.getOrDefault("")
    }

    private fun encodeEnvelope(iv: ByteArray, cipherBytes: ByteArray): String {
        val combined = ByteArray(iv.size + cipherBytes.size)
        System.arraycopy(iv, 0, combined, 0, iv.size)
        System.arraycopy(cipherBytes, 0, combined, iv.size, cipherBytes.size)
        return PREFIX + Base64.getEncoder().encodeToString(combined)
    }

    private fun resolveSecretKey(): SecretKey? {
        testKeyOverride?.let { return it }
        return runCatching {
            val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
            val existing = keyStore.getKey(KEY_ALIAS, null) as? SecretKey
            if (existing != null) return@runCatching existing

            val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE_PROVIDER)
            val spec = KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256)
                .setRandomizedEncryptionRequired(true)
                .build()
            keyGen.init(spec)
            keyGen.generateKey()
        }.getOrNull()
    }
}
