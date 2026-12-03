package io.github.boulea7.spatialfiles.core.persistence

import io.github.boulea7.spatialfiles.core.Clock
import io.github.boulea7.spatialfiles.core.SystemClock
import io.github.boulea7.spatialfiles.core.json.MiniJson.obj
import io.github.boulea7.spatialfiles.core.json.MiniJson.arr
import io.github.boulea7.spatialfiles.core.json.MiniJson.int
import io.github.boulea7.spatialfiles.core.json.MiniJson.long
import io.github.boulea7.spatialfiles.core.json.MiniJson.nullableLong
import io.github.boulea7.spatialfiles.core.json.MiniJson.str
import io.github.boulea7.spatialfiles.core.model.EncryptedSecret
import io.github.boulea7.spatialfiles.core.model.SmbServerConfig
import java.io.File

/**
 * `servers.json` 存储（SPEC §7 / §4.1-9）：服务器配置数组，密码只以
 * [EncryptedSecret]（Keystore AES-GCM 的 IV + 密文 Base64）形态落盘，
 * 本类与 [ServerCodec] 永远不接触明文密码。
 *
 * 原子写 / `.bak` / 损坏隔离复用 [AtomicJsonStore]；单条配置字段缺失或
 * 越界时按默认值宽松解码，避免一条坏记录拖垮整个服务器列表。
 */
class ServerStore(
    dir: File,
    private val cipher: CredentialCipher,
    clock: Clock = SystemClock,
) {
    private val store = AtomicJsonStore<List<SmbServerConfig>>(
        file = File(dir, FILE_NAME),
        clock = clock,
        migrator = SchemaMigrator(emptyList(), SERVERS_SCHEMA_VERSION),
        decode = ServerCodec::fromRoot,
        encode = ServerCodec::toRoot,
        default = { emptyList() },
    )

    val recovery: StoreRecovery get() = store.recovery

    fun load(): List<SmbServerConfig> = store.load()

    fun save(servers: List<SmbServerConfig>) {
        store.save(servers)
    }

    fun find(id: String): SmbServerConfig? = load().firstOrNull { it.id == id }

    /**
     * 连接时在 IO 线程内存解密密码（SPEC §4.1-9：密码仅连接时解密到内存，
     * 不写日志、不进 StateFlow 持久状态、不进异常消息）。无保存密码返回 null；
     * 设备 Keystore 不可用时 [CredentialCipher.decrypt] 由 Android 实现抛出，
     * 上层据此把服务器标记为「凭据不可用，请重新输入」。
     */
    fun decryptPassword(server: SmbServerConfig): String? =
        server.encryptedPassword?.let { cipher.decrypt(it) }

    /** 插入或按 id 更新，返回最新列表（调用方在 IO 线程使用）。 */
    fun upsert(server: SmbServerConfig): List<SmbServerConfig> {
        val current = load().toMutableList()
        val index = current.indexOfFirst { it.id == server.id }
        if (index >= 0) current[index] = server else current.add(server)
        save(current)
        return current
    }

    fun remove(id: String): List<SmbServerConfig> {
        val updated = load().filterNot { it.id == id }
        save(updated)
        return updated
    }

    companion object {
        const val FILE_NAME: String = "servers.json"
        const val SERVERS_SCHEMA_VERSION: Int = 1
    }
}

/** servers.json 显式编解码；密文对象只含 ivBase64 / ciphertextBase64。 */
object ServerCodec {

    fun toRoot(servers: List<SmbServerConfig>): Map<String, Any?> = linkedMapOf(
        "schemaVersion" to ServerStore.SERVERS_SCHEMA_VERSION,
        "servers" to servers.map(::serverToMap),
    )

    fun fromRoot(root: Map<String, Any?>): List<SmbServerConfig> =
        root.arr("servers")?.mapNotNull { item ->
            (item as? Map<*, *>)?.let { map ->
                @Suppress("UNCHECKED_CAST")
                serverFromMap(map as Map<String, Any?>)
            }
        } ?: emptyList()

    fun serverToMap(s: SmbServerConfig): Map<String, Any?> = linkedMapOf(
        "id" to s.id,
        "remark" to s.remark,
        "host" to s.host,
        "port" to s.port,
        "share" to s.share,
        "username" to s.username,
        "domain" to s.domain,
        "encryptedPassword" to s.encryptedPassword?.let { secret ->
            linkedMapOf(
                "ivBase64" to secret.ivBase64,
                "ciphertextBase64" to secret.ciphertextBase64,
            )
        },
        "createdAtEpochMs" to s.createdAtEpochMs,
        "lastConnectedAtEpochMs" to s.lastConnectedAtEpochMs,
    )

    fun serverFromMap(o: Map<String, Any?>): SmbServerConfig = SmbServerConfig(
        id = o.str("id"),
        remark = o.str("remark"),
        host = o.str("host"),
        port = o.int("port", 445).coerceIn(1, 65535),
        share = o.str("share"),
        username = o.str("username"),
        domain = o.str("domain"),
        encryptedPassword = o.obj("encryptedPassword")?.let { secret ->
            EncryptedSecret(
                ivBase64 = secret.str("ivBase64"),
                ciphertextBase64 = secret.str("ciphertextBase64"),
            )
        },
        createdAtEpochMs = o.long("createdAtEpochMs", 0L),
        lastConnectedAtEpochMs = o.nullableLong("lastConnectedAtEpochMs"),
    )
}
