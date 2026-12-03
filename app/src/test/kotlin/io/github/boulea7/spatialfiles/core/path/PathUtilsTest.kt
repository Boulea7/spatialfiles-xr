package io.github.boulea7.spatialfiles.core.path

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PathUtilsTest {

    @Test
    fun validChineseAndPlainNamesPass() {
        assertEquals(FileNameValidation.Valid, PathUtils.validateFileName("毕业设计资料.pdf"))
        assertEquals(FileNameValidation.Valid, PathUtils.validateFileName("report-final_v2 (1).docx"))
        assertEquals(FileNameValidation.Valid, PathUtils.validateFileName("a"))
    }

    @Test
    fun blankAndEmptyNamesRejected() {
        assertEquals(FileNameValidation.Blank, PathUtils.validateFileName(""))
        assertEquals(FileNameValidation.Blank, PathUtils.validateFileName("   "))
        assertEquals(FileNameValidation.Blank, PathUtils.validateFileName("\t\n"))
    }

    @Test
    fun everyIllegalCharacterIsDetected() {
        // SPEC F2.4 列明的非法字符逐字符覆盖。
        val chars = listOf('/', '\\', ':', '*', '?', '"', '<', '>', '|')
        for (c in chars) {
            val result = PathUtils.validateFileName("bad${c}name")
            assertTrue("char '$c' should be illegal, got $result", result is FileNameValidation.IllegalChars)
            val found = (result as FileNameValidation.IllegalChars).chars
            assertTrue("char '$c' missing from $found", c in found)
        }
        // 控制字符（如换行、NUL）同样拦截。
        assertTrue(PathUtils.validateFileName("a\nb") is FileNameValidation.IllegalChars)
        assertTrue(PathUtils.validateFileName("a\u0000b") is FileNameValidation.IllegalChars)
    }

    @Test
    fun illegalCharsAreDeduplicatedAndOrdered() {
        val chars = PathUtils.illegalCharsIn("a/b\\c:d/")
        assertEquals(listOf('/', '\\', ':'), chars)
    }

    @Test
    fun reservedWindowsNamesRejectedWithOrWithoutExtension() {
        for (reserved in listOf("CON", "con", "Con", "PRN", "AUX", "NUL", "COM1", "com9", "LPT1", "LPT9")) {
            assertTrue("$reserved should be reserved", PathUtils.isReservedName(reserved))
            val result = PathUtils.validateFileName("$reserved.txt")
            assertTrue("$reserved.txt should be Reserved, got $result", result is FileNameValidation.Reserved)
        }
        // 普通名字与含保留子串的名字不误伤。
        assertFalse(PathUtils.isReservedName("CONNECTION"))
        assertEquals(FileNameValidation.Valid, PathUtils.validateFileName("CONNECTION.docx"))
        assertFalse(PathUtils.isReservedName("myCOM10"))
    }

    @Test
    fun trailingDotOrSpaceRejectedForFatCompatibility() {
        assertEquals(FileNameValidation.TrailingDotOrSpace, PathUtils.validateFileName("report."))
        assertEquals(FileNameValidation.TrailingDotOrSpace, PathUtils.validateFileName("report "))
        assertEquals(FileNameValidation.TrailingDotOrSpace, PathUtils.validateFileName("报告 ."))
        // 扩展名中的点不在结尾，合法。
        assertEquals(FileNameValidation.Valid, PathUtils.validateFileName("report.pdf"))
    }

    @Test
    fun fullWidthPeriodDetectedAndReplaced() {
        assertTrue(PathUtils.hasFullWidthPeriod("192。168。1。1"))
        assertTrue(PathUtils.hasFullWidthPeriod("nas．local"))
        assertFalse(PathUtils.hasFullWidthPeriod("192.168.1.1"))
        assertEquals(
            "192.168.1.1",
            PathUtils.replaceFullWidthPeriod("192。168。1。1"),
        )
        assertEquals("nas.local", PathUtils.replaceFullWidthPeriod("nas．local"))
        assertEquals("ok", PathUtils.replaceFullWidthPeriod("ok"))
    }

    @Test
    fun pathSegmentAndParentOperations() {
        assertEquals(listOf("Download", "GazeDrop", "photo.jpg"), PathUtils.splitPath("Download/GazeDrop/photo.jpg"))
        // 反斜杠与重复分隔符归一。
        assertEquals(listOf("a", "b", "c"), PathUtils.splitPath("a\\b//c\\"))
        assertEquals("a/b", PathUtils.parentPath("a/b/c"))
        assertEquals("Download/GazeDrop", PathUtils.parentPath("Download/GazeDrop/x.pdf"))
        assertEquals(null, PathUtils.parentPath("root.txt"))
        assertEquals("photo.jpg", PathUtils.baseName("Download/GazeDrop/photo.jpg"))
        assertEquals("报告.pdf", PathUtils.baseName("报告.pdf"))
        assertEquals("a.tar", PathUtils.fileNameWithoutExtension("a.tar.gz"))
        assertEquals("报告.最终", PathUtils.fileNameWithoutExtension("报告.最终.pdf"))
        assertEquals(".gitignore", PathUtils.fileNameWithoutExtension(".gitignore"))
        assertEquals("pdf", PathUtils.extensionOf("报告.PDF"))
        assertEquals("gz", PathUtils.extensionOf("a.tar.gz"))
        assertEquals("", PathUtils.extensionOf("README"))
        assertEquals("", PathUtils.extensionOf("trailing."))
        assertEquals("a/b/c", PathUtils.joinPath(listOf("a", "b", "c")))
        assertEquals("a/b", PathUtils.normalizeSlashes("a\\b"))
    }

    @Test
    fun filePathValueObjectHelpers() {
        val root = FilePath.ROOT
        val dir = root.child("Download").child("GazeDrop")
        assertEquals("Download/GazeDrop", dir.value)
        assertEquals("GazeDrop", dir.name)
        assertEquals(listOf("Download", "GazeDrop"), dir.segments)
        assertEquals(FilePath("Download"), dir.parent())
        assertEquals(null, FilePath("Download").parent())
    }

    @Test
    fun requireValidFileNameThrowsOnInvalid() {
        try {
            PathUtils.requireValidFileName("bad/name")
            throw AssertionError("expected InvalidFileNameException")
        } catch (e: InvalidFileNameException) {
            assertTrue(e.validation is FileNameValidation.IllegalChars)
        }
        assertEquals("ok.txt", PathUtils.requireValidFileName("ok.txt"))
    }
}
