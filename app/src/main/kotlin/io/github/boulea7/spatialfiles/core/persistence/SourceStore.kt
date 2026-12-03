package io.github.boulea7.spatialfiles.core.persistence

import io.github.boulea7.spatialfiles.core.json.MiniJson.arr
import io.github.boulea7.spatialfiles.core.json.MiniJson.int
import io.github.boulea7.spatialfiles.core.json.MiniJson.str
import io.github.boulea7.spatialfiles.core.model.SourceConfig
import java.io.File

/**
 * 持久化的来源记录（`sources.json`，SPEC §7）：只保存 SAF 授权来源的可重建子集
 * （LocalTree 的 treeUri/标题、UsbVolume 的 volumeId/treeUri/标题）。
 *
 * SMB 服务器配置（含加密密码）由 [ServerStore] 负责；GazeDrop 是固定约定来源，
 * 其适配器从主存储 Download 树授权派生，不单独落盘。
 *
 * 原子写 / `.bak` / 损坏隔离复用 [AtomicJsonStore]，与 settings.json / servers.json 同一协议。
 */
data class PersistedSource(
    /** "local" | "usb"。 */
    val kind: String,
    val id: String,
    val title: String,
    val treeUri: String? = null,
    val volumeId: String? = null,
) {
    fun toConfig(): SourceConfig = when (kind) {
        KIND_USB -> SourceConfig.UsbVolume(
            volumeId = volumeId ?: id.removePrefix("usb:"),
            title = title,
            treeUri = treeUri,
        )
        else -> SourceConfig.LocalTree(
            treeUri = treeUri ?: id.removePrefix("local:"),
            title = title,
        )
    }

    companion object {
        const val KIND_LOCAL: String = "local"
        const val KIND_USB: String = "usb"

        fun from(config: SourceConfig): PersistedSource? = when (config) {
            is SourceConfig.LocalTree ->
                PersistedSource(KIND_LOCAL, config.id, config.title, config.treeUri, null)
            is SourceConfig.UsbVolume ->
                PersistedSource(KIND_USB, config.id, config.title, config.treeUri, config.volumeId)
            else -> null
        }
    }
}

class SourceStore(dir: File) {

    private val store = AtomicJsonStore<List<PersistedSource>>(
        file = File(dir, FILE_NAME),
        migrator = SchemaMigrator(emptyList(), SOURCES_SCHEMA_VERSION),
        decode = SourceCodec::fromRoot,
        encode = SourceCodec::toRoot,
        default = { emptyList() },
    )

    val recovery: StoreRecovery get() = store.recovery

    fun load(): List<PersistedSource> = store.load()

    fun save(sources: List<PersistedSource>) {
        store.save(sources)
    }

    companion object {
        const val FILE_NAME: String = "sources.json"
        const val SOURCES_SCHEMA_VERSION: Int = 1
    }
}

/** sources.json 显式编解码；字段缺失按默认值宽松解码，坏记录不拖垮整个来源列表。 */
object SourceCodec {

    fun toRoot(sources: List<PersistedSource>): Map<String, Any?> = linkedMapOf(
        "schemaVersion" to SourceStore.SOURCES_SCHEMA_VERSION,
        "sources" to sources.map(::sourceToMap),
    )

    fun fromRoot(root: Map<String, Any?>): List<PersistedSource> =
        root.arr("sources")?.mapNotNull { item ->
            (item as? Map<*, *>)?.let { map ->
                @Suppress("UNCHECKED_CAST")
                sourceFromMap(map as Map<String, Any?>)
            }
        } ?: emptyList()

    fun sourceToMap(s: PersistedSource): Map<String, Any?> = linkedMapOf(
        "kind" to s.kind,
        "id" to s.id,
        "title" to s.title,
        "treeUri" to s.treeUri,
        "volumeId" to s.volumeId,
    )

    fun sourceFromMap(o: Map<String, Any?>): PersistedSource? {
        val kind = o.str("kind", PersistedSource.KIND_LOCAL)
        val id = o.str("id")
        if (id.isBlank()) return null
        return PersistedSource(
            kind = kind,
            id = id,
            title = o.str("title"),
            treeUri = o["treeUri"] as? String,
            volumeId = o["volumeId"] as? String,
        )
    }
}
