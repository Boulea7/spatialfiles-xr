package io.github.boulea7.spatialfiles.i18n

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [FilesCopy] 中英键齐全性守卫（SPEC §9 / §12 `I18nCompletenessTest`）：
 * 反射遍历全部 String 字段，断言两语非空、`{n}` 占位符集合一致，并锁定
 * 关键验收短语（默认中文、全角拦截、SMB 建议、无障碍开关）。
 */
class FilesI18nCompletenessTest {

    private val zh = FilesI18n.ZH_CN
    private val en = FilesI18n.EN

    @Test
    fun everyCopyFieldIsNonBlankInBothLocales() {
        val fields = FilesCopy::class.java.declaredFields
            .filter { java.lang.reflect.Modifier.isPrivate(it.modifiers) && it.type == String::class.java }
        assertTrue("FilesCopy should declare many string keys, was ${fields.size}", fields.size >= 120)
        for (field in fields) {
            field.isAccessible = true
            val zhValue = field.get(zh) as String
            val enValue = field.get(en) as String
            assertTrue("ZH key ${field.name} must be non-blank", zhValue.isNotBlank())
            assertTrue("EN key ${field.name} must be non-blank", enValue.isNotBlank())
        }
    }

    @Test
    fun placeholderSetsMatchBetweenLocales() {
        val placeholder = Regex("""\{(\d+)\}""")
        val fields = FilesCopy::class.java.declaredFields.filter { it.type == String::class.java }
        for (field in fields) {
            field.isAccessible = true
            val zhPlaceholders = placeholder.findAll(field.get(zh) as String).map { it.groupValues[1] }.toSet()
            val enPlaceholders = placeholder.findAll(field.get(en) as String).map { it.groupValues[1] }.toSet()
            assertEquals(
                "Placeholder mismatch on ${field.name}: zh=$zhPlaceholders en=$enPlaceholders",
                zhPlaceholders,
                enPlaceholders,
            )
        }
    }

    @Test
    fun keyChinesePhrasesAreLockedForAcceptanceScenarios() {
        assertEquals("空间文件柜", zh.brandName)
        assertEquals("SpatialFiles", en.brandName)
        assertTrue(zh.langToggleShort == "EN" && en.langToggleShort == "中")
        // F1 授权引导不申请所有文件权限。
        assertTrue(zh.guideBody.contains("所有文件访问"))
        // 降低透明度 / 大字号 / 减弱动效 / 触觉 / 音效设置项。
        assertTrue(zh.settingsReduceTransparency.contains("降低透明度"))
        assertTrue(zh.settingsFontXLarge == "特大")
        assertTrue(zh.settingsReduceMotion.contains("减弱动效"))
        assertTrue(zh.settingsHaptics.contains("捏合触觉"))
        assertTrue(zh.settingsAudio.contains("确认音效"))
        // SMB 中文表单与四类建议入口。
        assertTrue(zh.smbFieldHost == "服务器地址")
        assertTrue(zh.smbReplaceFullWidth.contains("半角句点"))
        assertTrue(zh.smbAdviceRetry == "重新测试")
        assertTrue(zh.smbAdviceNetSight.contains("NetSight"))
        // W2 传输与预览。
        assertTrue(zh.w2TransfersSection == "传输任务")
        assertTrue(zh.previewPagePattern.contains("{0}") && zh.previewPagePattern.contains("{1}"))
        assertTrue(zh.transferPercentPattern == "{0}%")
        // 隐私说明覆盖无统计 / 无广告。
        assertTrue(zh.settingsPrivacyBody.contains("无统计") && zh.settingsPrivacyBody.contains("无广告"))
    }

    @Test
    fun englishCopyUsesCurlyQuotesInsteadOfMarkdownBackticks() {
        // 商店截图与头显 UI 直接渲染文案：反引号是 Markdown 代码标记，不是界面标点
        // （onboarding 文案成稿把 SMB 共享名示例改为 “share” / “Public” 引号）。
        val fields = FilesCopy::class.java.declaredFields.filter { it.type == String::class.java }
        val offenders = fields.mapNotNull { field ->
            field.isAccessible = true
            val enValue = field.get(en) as String
            if (enValue.contains('`')) field.name to enValue else null
        }
        assertTrue("EN FilesCopy values must not contain backticks: $offenders", offenders.isEmpty())
        // 关键成稿短语锁定：SMB 共享名示例使用弯引号。
        assertTrue(en.smbStep2Body.contains("“share”") && en.smbStep2Body.contains("“Public”"))
        assertFalse(en.smbStep2Body.contains('`'))
    }

    @Test
    fun formatReplacesIndexedPlaceholders() {
        assertEquals("3 个文件", FilesI18n.format(zh.sourceFileCountPattern, 3))
        assertEquals("Page 2 / 12", FilesI18n.format(en.previewPagePattern, 2, 12))
        assertEquals("100%", FilesI18n.format(zh.transferPercentPattern, 100))
    }
}
