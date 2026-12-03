package io.github.boulea7.spatialfiles.core.persistence

import io.github.boulea7.spatialfiles.core.model.EncryptedSecret

/**
 * 凭据加解密端口（SPEC §7 `KeystoreCipher`）。
 *
 * 生产实现（Day5 SMB 数据层，Android 平台）使用 Android Keystore 内
 * AES-256-GCM 主密钥 + 每条密码随机 12 字节 IV；设备无 Keystore 时
 * 该服务器标记「凭据不可用，请重新输入」，**不降级明文**。
 *
 * 核心存储只依赖本接口与 [EncryptedSecret] 模型，JVM 单测用可逆测试实现
 * 验证「servers.json 中 grep 不到明文密码」与往返恢复。
 */
interface CredentialCipher {
    fun encrypt(plaintext: String): EncryptedSecret
    fun decrypt(secret: EncryptedSecret): String
}
