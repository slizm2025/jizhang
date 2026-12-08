package com.example.jizhang.data.sync

import com.example.jizhang.data.backup.BackupDto
import com.example.jizhang.data.db.entity.AccountAdjustmentEntity
import com.example.jizhang.data.db.entity.AccountTransferEntity
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

@Serializable
data class EncryptedEnvelope(
    val format: String = SyncCrypto.ENVELOPE_FORMAT_V1,
    val iterations: Int = SyncCrypto.DEFAULT_PBKDF2_ITERATIONS,
    val saltBase64: String,
    val ivBase64: String,
    val cipherBase64: String
)

object SyncCrypto {

    internal const val ENVELOPE_FORMAT_V1 = "jizhang-aes-gcm-v1"
    internal const val DEFAULT_PBKDF2_ITERATIONS = 210_000
    internal const val MIN_PBKDF2_ITERATIONS = 10_000
    internal const val MAX_PBKDF2_ITERATIONS = 1_000_000
    internal const val MAX_DECOMPRESSED_BYTES = 50 * 1024 * 1024 // 50 MB 解压上限，防范压缩炸弹 OOM

    private const val PBKDF2_ALGO = "PBKDF2WithHmacSHA256"
    private const val AES_GCM_TRANSFORMATION = "AES/GCM/NoPadding"
    private const val KEY_BITS = 256
    private const val SALT_BYTES = 16
    private const val IV_BYTES = 12
    private const val GCM_TAG_BITS = 128

    private val canonicalJson = Json {
        prettyPrint = false
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    /**
     * 计算逻辑内容的确定性 SHA-256（剥离 exportedAt / appVersion 等易变字段，并稳定排序），
     * 保证数据未变化时多次导出哈希完全一致，杜绝误判冲突与无效上传。
     */
    fun canonicalBackupHash(dto: BackupDto): String {
        val normalized = dto.copy(
            exportedAt = 0L,
            appVersion = "",
            ledgers = dto.ledgers.sortedBy { it.id },
            categories = dto.categories.sortedBy { it.id },
            tags = dto.tags.sortedBy { it.id },
            records = dto.records.sortedBy { it.id },
            recordTags = dto.recordTags.sortedWith(compareBy({ it.recordId }, { it.tagId })),
            budgets = dto.budgets.sortedBy { it.id },
            recurringBills = dto.recurringBills?.sortedBy { it.id },
            durableItems = dto.durableItems?.sortedBy { it.id },
            // Match the DAO order used by older clients when hashing their exports.
            accounts = dto.accounts?.sortedWith(compareBy({ it.archived }, { it.sortOrder }, { it.id })),
            accountTransfers = dto.accountTransfers?.sortedWith(
                compareByDescending<AccountTransferEntity> { it.occurredAt }.thenByDescending { it.id }
            ),
            accountAdjustments = dto.accountAdjustments?.sortedWith(
                compareByDescending<AccountAdjustmentEntity> { it.occurredAt }.thenByDescending { it.id }
            )
        )
        val encoded = canonicalJson.encodeToString(normalized).toByteArray(Charsets.UTF_8)
        return sha256Hex(encoded)
    }

    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun gzipCompress(plainUtf8: String): ByteArray {
        val baos = ByteArrayOutputStream()
        GZIPOutputStream(baos).use { gzip ->
            gzip.write(plainUtf8.toByteArray(Charsets.UTF_8))
        }
        return baos.toByteArray()
    }

    fun gzipDecompress(compressed: ByteArray, maxBytes: Int = MAX_DECOMPRESSED_BYTES): String {
        GZIPInputStream(ByteArrayInputStream(compressed)).use { gzip ->
            val out = ByteArrayOutputStream()
            val buf = ByteArray(8192)
            var total = 0
            while (true) {
                val read = gzip.read(buf)
                if (read <= 0) break
                total += read
                if (total > maxBytes) {
                    throw IllegalStateException("云端备份解压体积超过安全上限 (${maxBytes / (1024 * 1024)} MB)")
                }
                out.write(buf, 0, read)
            }
            return out.toString(Charsets.UTF_8.name())
        }
    }

    /**
     * 先 GZIP 压缩，再使用用户口令通过 PBKDF2 + AES-256-GCM 加密。
     */
    fun encryptJson(plainJson: String, passphrase: String): ByteArray {
        require(passphrase.isNotBlank()) { "加密口令不能为空" }
        val compressed = gzipCompress(plainJson)
        val random = SecureRandom()
        val salt = ByteArray(SALT_BYTES).also { random.nextBytes(it) }
        val iv = ByteArray(IV_BYTES).also { random.nextBytes(it) }
        val iterations = DEFAULT_PBKDF2_ITERATIONS
        val secretKey = deriveKey(passphrase, salt, iterations)

        val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
        val cipherBytes = cipher.doFinal(compressed)

        val envelope = EncryptedEnvelope(
            format = ENVELOPE_FORMAT_V1,
            iterations = iterations,
            saltBase64 = Base64.getEncoder().encodeToString(salt),
            ivBase64 = Base64.getEncoder().encodeToString(iv),
            cipherBase64 = Base64.getEncoder().encodeToString(cipherBytes)
        )
        return canonicalJson.encodeToString(envelope).toByteArray(Charsets.UTF_8)
    }

    fun decryptJson(payload: ByteArray, passphrase: String): String {
        require(passphrase.isNotBlank()) { "云端数据已加密，请先填写正确的加密口令" }
        val envelope = runCatching {
            canonicalJson.decodeFromString<EncryptedEnvelope>(payload.toString(Charsets.UTF_8))
        }.getOrElse {
            throw IllegalStateException("云端加密数据格式无效")
        }
        if (envelope.format != ENVELOPE_FORMAT_V1) {
            throw IllegalStateException("不支持的加密数据格式: ${envelope.format}")
        }
        if (envelope.iterations !in MIN_PBKDF2_ITERATIONS..MAX_PBKDF2_ITERATIONS) {
            throw IllegalStateException("云端加密参数异常（迭代次数超出安全范围）")
        }
        val (salt, iv, cipherBytes) = runCatching {
            val s = Base64.getDecoder().decode(envelope.saltBase64)
            val v = Base64.getDecoder().decode(envelope.ivBase64)
            val c = Base64.getDecoder().decode(envelope.cipherBase64)
            Triple(s, v, c)
        }.getOrElse {
            throw IllegalStateException("云端加密数据编码损坏")
        }
        if (salt.size != SALT_BYTES || iv.size != IV_BYTES || cipherBytes.size <= GCM_TAG_BITS / 8) {
            throw IllegalStateException("云端加密数据头长度无效")
        }

        val secretKey = deriveKey(passphrase, salt, envelope.iterations)

        val decrypted = runCatching {
            val cipher = Cipher.getInstance(AES_GCM_TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_BITS, iv))
            cipher.doFinal(cipherBytes)
        }.getOrElse {
            throw IllegalStateException("解密失败，请检查同步加密口令是否正确")
        }
        return gzipDecompress(decrypted)
    }

    private fun deriveKey(passphrase: String, salt: ByteArray, iterations: Int): SecretKeySpec {
        val factory = SecretKeyFactory.getInstance(PBKDF2_ALGO)
        val chars = passphrase.toCharArray()
        val spec = PBEKeySpec(chars, salt, iterations, KEY_BITS)
        var encoded: ByteArray? = null
        return try {
            encoded = factory.generateSecret(spec).encoded
            SecretKeySpec(encoded, "AES")
        } finally {
            spec.clearPassword()
            chars.fill('\u0000')
            encoded?.fill(0)
        }
    }
}
