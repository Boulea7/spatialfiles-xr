package io.github.boulea7.spatialfiles.core.persistence

import io.github.boulea7.spatialfiles.core.Clock
import io.github.boulea7.spatialfiles.core.SystemClock
import io.github.boulea7.spatialfiles.core.json.MiniJson.obj
import io.github.boulea7.spatialfiles.core.json.MiniJson.bool
import io.github.boulea7.spatialfiles.core.json.MiniJson.int
import io.github.boulea7.spatialfiles.core.json.MiniJson.str
import io.github.boulea7.spatialfiles.core.model.AppLocale
import io.github.boulea7.spatialfiles.core.model.AppSettings
import io.github.boulea7.spatialfiles.core.model.FontScale
import io.github.boulea7.spatialfiles.core.model.WindowGeometry
import java.io.File

/**
 * `settings.json` 存储（SPEC §7）：schemaVersion=1、语言、W1/W2 几何、
 * 无障碍开关（降低透明度 / 字号档位 / 减弱动效 / 触觉 / 音效）、并发上限。
 * 原子写 + `.bak` + 损坏隔离由 [AtomicJsonStore] 保证。
 */
class SettingsStore(
    dir: File,
    clock: Clock = SystemClock,
) {
    private val store = AtomicJsonStore<AppSettings>(
        file = File(dir, FILE_NAME),
        clock = clock,
        migrator = SchemaMigrator(emptyList(), AppSettings.SCHEMA_VERSION),
        decode = SettingsCodec::fromMap,
        encode = SettingsCodec::toMap,
        default = { AppSettings.DEFAULT },
    )

    val recovery: StoreRecovery get() = store.recovery

    fun load(): AppSettings = store.load().normalized()

    fun save(settings: AppSettings) {
        store.save(settings.normalized())
    }

    companion object {
        const val FILE_NAME: String = "settings.json"
    }
}

/** settings.json 显式编解码（缺字段走默认，多余字段忽略，向前兼容）。 */
object SettingsCodec {

    fun toMap(s: AppSettings): Map<String, Any?> = linkedMapOf(
        "schemaVersion" to s.schemaVersion,
        "language" to s.language.code,
        "w1" to geometryToMap(s.w1),
        "w2" to geometryToMap(s.w2),
        "reduceTransparency" to s.reduceTransparency,
        "fontScale" to s.fontScale.key,
        "reduceMotion" to s.reduceMotion,
        "hapticsEnabled" to s.hapticsEnabled,
        "audioEnabled" to s.audioEnabled,
        "transferConcurrency" to s.transferConcurrency,
        "onboardingCompleted" to s.onboardingCompleted,
        "lastSourceId" to s.lastSourceId,
    )

    fun fromMap(root: Map<String, Any?>): AppSettings {
        val w1 = root.obj("w1")?.let(::geometryFromMap) ?: WindowGeometry.DEFAULT_W1
        val w2 = root.obj("w2")?.let(::geometryFromMap) ?: WindowGeometry.DEFAULT_W2
        return AppSettings(
            schemaVersion = root.int("schemaVersion", AppSettings.SCHEMA_VERSION),
            language = AppLocale.fromCode(root.str("language", AppLocale.ZH_CN.code)),
            w1 = w1,
            w2 = w2,
            reduceTransparency = root.bool("reduceTransparency", false),
            fontScale = FontScale.fromKey(root.str("fontScale", FontScale.STANDARD.key)),
            reduceMotion = root.bool("reduceMotion", false),
            hapticsEnabled = root.bool("hapticsEnabled", true),
            audioEnabled = root.bool("audioEnabled", true),
            transferConcurrency = root.int(
                "transferConcurrency",
                AppSettings.MAX_TRANSFER_CONCURRENCY,
            ),
            onboardingCompleted = root.bool("onboardingCompleted", false),
            lastSourceId = root.str("lastSourceId").ifEmpty { null },
        )
    }

    private fun geometryToMap(g: WindowGeometry): Map<String, Any?> = linkedMapOf(
        "widthDp" to g.widthDp,
        "heightDp" to g.heightDp,
        "xDp" to g.xDp,
        "yDp" to g.yDp,
    )

    private fun geometryFromMap(o: Map<String, Any?>): WindowGeometry = WindowGeometry(
        widthDp = o.int("widthDp", WindowGeometry.DEFAULT_W1.widthDp),
        heightDp = o.int("heightDp", WindowGeometry.DEFAULT_W1.heightDp),
        xDp = (o["xDp"] as? Number)?.toInt(),
        yDp = (o["yDp"] as? Number)?.toInt(),
    )
}
