package io.github.boulea7.spatialfiles.core.persistence

import io.github.boulea7.spatialfiles.core.Clock
import io.github.boulea7.spatialfiles.core.json.MiniJson
import io.github.boulea7.spatialfiles.core.model.AppLocale
import io.github.boulea7.spatialfiles.core.model.AppSettings
import io.github.boulea7.spatialfiles.core.model.FontScale
import io.github.boulea7.spatialfiles.core.model.WindowGeometry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class SettingsStoreTest {

    @Rule
    @JvmField
    val tempFolder = TemporaryFolder()

    private val fixedNow = 1_733_300_000_000L
    private val fixedClock: Clock = object : Clock {
        override fun nowMillis(): Long = fixedNow
    }

    private fun dir(): File = tempFolder.newFolder("spatialfiles")

    private fun store(dir: File = dir()): SettingsStore = SettingsStore(dir, fixedClock)

    private fun fullSettings() = AppSettings(
        schemaVersion = AppSettings.SCHEMA_VERSION,
        language = AppLocale.EN,
        w1 = WindowGeometry(widthDp = 1280, heightDp = 800, xDp = 12, yDp = 24),
        w2 = WindowGeometry(widthDp = 920, heightDp = 780),
        reduceTransparency = true,
        fontScale = FontScale.LARGE,
        reduceMotion = true,
        hapticsEnabled = false,
        audioEnabled = false,
        transferConcurrency = 2,
        onboardingCompleted = true,
        lastSourceId = "gazedrop",
    )

    @Test
    fun firstLaunchWithoutFileReturnsDefaultsChinese() {
        val settingsStore = store()
        val settings = settingsStore.load()
        assertEquals(AppLocale.ZH_CN, settings.language)
        assertEquals(FontScale.STANDARD, settings.fontScale)
        assertTrue(settings.hapticsEnabled)
        assertTrue(settings.audioEnabled)
        assertEquals(2, settings.transferConcurrency)
        assertEquals(StoreRecovery.EMPTY, settingsStore.recovery)
    }

    @Test
    fun fullSettingsRoundTripThroughJsonFile() {
        val dir = dir()
        val settingsStore = SettingsStore(dir, fixedClock)
        settingsStore.save(fullSettings())

        val main = File(dir, "settings.json")
        assertTrue(main.exists())
        // 原子写产物：tmp 已 rename 消失。
        assertFalse(File(dir, "settings.json.tmp").exists())

        val loaded = settingsStore.load()
        assertEquals(AppLocale.EN, loaded.language)
        assertEquals(1280, loaded.w1.widthDp)
        assertEquals(800, loaded.w1.heightDp)
        assertEquals(12, loaded.w1.xDp)
        assertEquals(24, loaded.w1.yDp)
        assertEquals(920, loaded.w2.widthDp)
        assertTrue(loaded.reduceTransparency)
        assertEquals(FontScale.LARGE, loaded.fontScale)
        assertTrue(loaded.reduceMotion)
        assertFalse(loaded.hapticsEnabled)
        assertFalse(loaded.audioEnabled)
        assertTrue(loaded.onboardingCompleted)
        assertEquals("gazedrop", loaded.lastSourceId)
        assertEquals(StoreRecovery.LOADED_MAIN, settingsStore.recovery)

        // 文件内容是合法 JSON 且包含契约键。
        val raw = main.readText(Charsets.UTF_8)
        val root = MiniJson.parseObject(raw)
        assertEquals(1L, root["schemaVersion"])
        assertEquals("en", root["language"])
        assertTrue(raw.contains("\"fontScale\": \"large\""))
    }

    @Test
    fun secondSaveKeepsDotBakOfPreviousVersion() {
        val dir = dir()
        val settingsStore = SettingsStore(dir, fixedClock)
        settingsStore.save(AppSettings.DEFAULT.copy(language = AppLocale.EN))
        settingsStore.save(AppSettings.DEFAULT.copy(language = AppLocale.ZH_CN))

        val bak = File(dir, "settings.json.bak")
        assertTrue(".bak must exist after second save", bak.exists())
        val bakRoot = MiniJson.parseObject(bak.readText(Charsets.UTF_8))
        assertEquals("en", bakRoot["language"])
        val mainRoot = MiniJson.parseObject(File(dir, "settings.json").readText(Charsets.UTF_8))
        assertEquals("zh-CN", mainRoot["language"])
    }

    @Test
    fun corruptMainFallsBackToValidBakAndRestoresMain() {
        val dir = dir()
        val writer = SettingsStore(dir, fixedClock)
        writer.save(fullSettings())          // 主文件 = 完整 EN 设置
        writer.save(AppSettings.DEFAULT)     // 上一版 EN 主文件复制为 .bak；主文件变为默认 ZH
        File(dir, "settings.json").writeText("{ this is not json !!!", Charsets.UTF_8)

        val reader = SettingsStore(dir, fixedClock)
        val loaded = reader.load()
        assertEquals(AppLocale.EN, loaded.language)
        assertEquals(FontScale.LARGE, loaded.fontScale)
        assertEquals(StoreRecovery.RESTORED_FROM_BACKUP, reader.recovery)

        // 主文件已被备份内容修复为合法 JSON。
        val repaired = MiniJson.parseObject(File(dir, "settings.json").readText(Charsets.UTF_8))
        assertEquals("en", repaired["language"])
        // 好备份保留且仍为 EN。
        val bakRoot = MiniJson.parseObject(File(dir, "settings.json.bak").readText(Charsets.UTF_8))
        assertEquals("en", bakRoot["language"])
    }

    @Test
    fun corruptMainAndBakAreQuarantinedAndDefaultsStart() {
        val dir = dir()
        File(dir, "settings.json").writeText("<<<broken>>>", Charsets.UTF_8)
        File(dir, "settings.json.bak").writeText("also broken {{{", Charsets.UTF_8)

        val settingsStore = SettingsStore(dir, fixedClock)
        val loaded = settingsStore.load()

        assertEquals(AppLocale.ZH_CN, loaded.language)
        assertEquals(StoreRecovery.RESET_CORRUPT, settingsStore.recovery)
        val quarantine = File(dir, "settings.corrupt-$fixedNow.json")
        assertTrue("corrupt main must be quarantined as ${quarantine.name}", quarantine.exists())
        // 坏主文件已从原位移走。
        assertFalse(File(dir, "settings.json").exists())
    }

    @Test
    fun missingMainButBakPresentLoadsBackup() {
        val dir = dir()
        val bakJson = MiniJson.stringify(SettingsCodec.toMap(fullSettings()), pretty = true)
        File(dir, "settings.json.bak").writeText(bakJson, Charsets.UTF_8)

        val settingsStore = SettingsStore(dir, fixedClock)
        val loaded = settingsStore.load()
        assertEquals(AppLocale.EN, loaded.language)
        assertEquals(StoreRecovery.LOADED_BACKUP, settingsStore.recovery)
        assertTrue(File(dir, "settings.json").exists())
    }

    @Test
    fun outOfRangeValuesAreNormalizedOnLoadAndSave() {
        val dir = dir()
        val raw = MiniJson.stringify(
            mapOf(
                "schemaVersion" to 1,
                "language" to "zh-CN",
                "transferConcurrency" to 99,
                "w1" to mapOf("widthDp" to 99999, "heightDp" to 10),
                "w2" to mapOf("widthDp" to 10, "heightDp" to 99999),
                "fontScale" to "huge",
            ),
            pretty = true,
        )
        File(dir, "settings.json").writeText(raw, Charsets.UTF_8)

        val loaded = SettingsStore(dir, fixedClock).load()
        assertEquals(2, loaded.transferConcurrency)
        assertEquals(WindowGeometry.MAX_DP, loaded.w1.widthDp)
        assertEquals(WindowGeometry.MIN_DP, loaded.w1.heightDp)
        assertEquals(WindowGeometry.MIN_DP, loaded.w2.widthDp)
        assertEquals(WindowGeometry.MAX_DP, loaded.w2.heightDp)
        // 未知字号键回退标准档。
        assertEquals(FontScale.STANDARD, loaded.fontScale)
    }

    @Test
    fun languageCodeVariantsResolve() {
        for ((code, expected) in listOf(
            "zh-CN" to AppLocale.ZH_CN,
            "zh-rCN" to AppLocale.ZH_CN,
            "zh" to AppLocale.ZH_CN,
            "en" to AppLocale.EN,
            "en-US" to AppLocale.EN,
            null to AppLocale.ZH_CN,
            "fr" to AppLocale.ZH_CN, // 不支持的语言默认中文（v1 仅中英）
        )) {
            assertEquals(code.toString(), expected, AppLocale.fromCode(code))
        }
    }

    @Test
    fun storageDirectoryIsCreatedIfMissing() {
        val nested = File(tempFolder.root, "a/b/spatialfiles")
        assertFalse(nested.exists())
        val settingsStore = SettingsStore(nested, fixedClock)
        settingsStore.save(AppSettings.DEFAULT)
        assertTrue(File(nested, "settings.json").exists())
        assertNotNull(SettingsStore(nested, fixedClock).load())
    }
}
