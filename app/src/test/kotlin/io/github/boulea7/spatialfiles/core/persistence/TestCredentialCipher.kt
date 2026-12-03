package io.github.boulea7.spatialfiles.core.persistence

import io.github.boulea7.spatialfiles.core.model.EncryptedSecret
import java.util.Base64
import java.util.Random

/**
 * 测试用可逆「加密」器：固定密钥 + 每条随机 IV 的 XOR 混淆 + Base64。
 * 仅用于 JVM 单测验证 ServerStore 的密文落盘与往返；生产使用 Android
 * Keystore AES-256-GCM 实现 [CredentialCipher]，不在核心内提供任何明文降级实现。
 */
class TestCredentialCipher(seed: Long = 42L) : CredentialCipher {

    private val key: ByteArray = byteArrayOf(7, 13, 29, 47, 61, 97, 113, 127)
    private val random = Random(seed)

    override fun encrypt(plaintext: String): EncryptedSecret {
        val iv = ByteArray(IV_LENGTH).also { random.nextBytes(it) }
        val data = plaintext.toByteArray(Charsets.UTF_8)
        val ciphertext = ByteArray(data.size) { i ->
            (data[i].toInt() xor key[i % key.size].toInt() xor iv[i % IV_LENGTH].toInt()).toByte()
        }
        return EncryptedSecret(
            ivBase64 = Base64.getEncoder().encodeToString(iv),
            ciphertextBase64 = Base64.getEncoder().encodeToString(ciphertext),
        )
    }

    override fun decrypt(secret: EncryptedSecret): String {
        val iv = Base64.getDecoder().decode(secret.ivBase64)
        val ciphertext = Base64.getDecoder().decode(secret.ciphertextBase64)
        val plain = ByteArray(ciphertext.size) { i ->
            (ciphertext[i].toInt() xor key[i % key.size].toInt() xor iv[i % iv.size].toInt()).toByte()
        }
        return String(plain, Charsets.UTF_8)
    }

    private companion object {
        const val IV_LENGTH: Int = 12
    }
}
