package io.github.boulea7.spatialfiles.core.i18n

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 核心双语文案键齐全性守卫（SPEC §9 / §12 `I18nCompletenessTest`）：
 * [CoreCopy] 是 zh/en 一一对应的数据类，这里用 Java 反射遍历全部 String 字段，
 * 断言两语都非空、占位符集合一致，并锁定关键中文短语，防止后续规则改动
 * 只补一种语言或破坏 `{0}` 占位符。
 */
class CoreI18nCompletenessTest {

    private val zh = CoreI18n.ZH_CN
    private val en = CoreI18n.EN

    @Test
    fun everyCopyFieldIsNonBlankInBothLocales() {
        val fields = CoreCopy::class.java.declaredFields
            .filter { java.lang.reflect.Modifier.isPrivate(it.modifiers) && it.type == String::class.java }
        assertTrue("CoreCopy should declare many string keys, was ${fields.size}", fields.size >= 45)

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
        val fields = CoreCopy::class.java.declaredFields
            .filter { it.type == String::class.java }
        for (field in fields) {
            field.isAccessible = true
            val zhPlaceholders = placeholder.findAll(field.get(zh) as String)
                .map { it.groupValues[1] }.toSet()
            val enPlaceholders = placeholder.findAll(field.get(en) as String)
                .map { it.groupValues[1] }.toSet()
            assertEquals(
                "Placeholder mismatch on ${field.name}: zh=$zhPlaceholders en=$enPlaceholders",
                zhPlaceholders,
                enPlaceholders,
            )
        }
    }

    @Test
    fun keyChinesePhrasesAreLockedForAcceptanceScenarios() {
        // 全角句点提示。
        assertTrue(zh.hostFullWidthPeriod.contains("全角句点"))
        // 四类 SMB 错误建议的关键可执行词。
        assertTrue(zh.smbTcpStep3.contains("AP 隔离"))
        assertTrue(zh.smbAuthStep1.contains("全角"))
        assertTrue(zh.smbShareStep1.contains("公共"))
        assertTrue(zh.smbNegotiationTitle.contains("协商"))
        assertTrue(zh.smbNegotiationStep1.contains("SMB2") && zh.smbNegotiationStep1.contains("SMB3"))
        assertTrue(zh.smbNetworkStep1.contains("飞行模式"))
        // 文件名非法字符模板带占位符。
        assertTrue(zh.nameIllegalChars.contains("{0}"))
        // ZIP 加密与穿越提示。
        assertTrue(zh.zipEncryptedUnsupported.contains("加密压缩包"))
        assertTrue(zh.zipUnsafeEntrySkipped.contains("{0}"))
        // 默认语言是中文。
        assertEquals("简体中文", zh.localeZhName)
    }

    @Test
    fun formatReplacesIndexedPlaceholders() {
        assertEquals("文件名包含非法字符：/ \\", CoreI18n.format(zh.nameIllegalChars, "/ \\"))
        assertEquals("3 个文件", CoreI18n.format(zh.statFileCountPattern, 3))
        assertEquals("Skipped an unsafe archive entry: ../x", CoreI18n.format(en.zipUnsafeEntrySkipped, "../x"))
        // 无占位符模板原样返回。
        assertEquals("今天", CoreI18n.format(zh.dayToday))
    }

    @Test
    fun localeSelectionDefaultsToChinese() {
        assertEquals(zh, CoreI18n.forLocale(io.github.boulea7.spatialfiles.core.model.AppLocale.ZH_CN))
        assertEquals(en, CoreI18n.forLocale(io.github.boulea7.spatialfiles.core.model.AppLocale.EN))
    }
}
