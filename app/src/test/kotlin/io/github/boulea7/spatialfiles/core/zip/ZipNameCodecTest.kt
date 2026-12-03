package io.github.boulea7.spatialfiles.core.zip

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.charset.Charset

class ZipNameCodecTest {

    private val gbk: Charset = Charset.forName("GBK")

    @Test
    fun utf8FlagDecodesUtf8ChineseNames() {
        val name = "毕业设计/资料/第三章 系统设计.pdf"
        val bytes = name.toByteArray(Charsets.UTF_8)
        assertTrue(ZipNameCodec.hasUtf8Flag(ZipNameCodec.UTF8_FLAG_BIT))
        assertFalse(ZipNameCodec.hasUtf8Flag(0))
        assertEquals(name, ZipNameCodec.decodeEntryName(bytes, utf8Flag = true))
    }

    @Test
    fun missingUtf8FlagFallsBackToGbkForLegacyChineseZip() {
        // 模拟 Windows 中文区压缩工具：无 EFS 标志，条目名按 GBK 编码。
        val name = "毕设资料/参考文献/中文论文清单.txt"
        val gbkBytes = name.toByteArray(gbk)
        // GBK 字节与 UTF-8 字节确实不同，证明回退路径被走到。
        assertFalse(gbkBytes.contentEquals(name.toByteArray(Charsets.UTF_8)))
        assertEquals(name, ZipNameCodec.decodeEntryName(gbkBytes, utf8Flag = false))
    }

    @Test
    fun asciiNamesDecodeIdenticallyInBothModes() {
        val name = "photos/2026/IMG_0001.JPG"
        val bytes = name.toByteArray(Charsets.US_ASCII)
        assertEquals(name, ZipNameCodec.decodeEntryName(bytes, true))
        assertEquals(name, ZipNameCodec.decodeEntryName(bytes, false))
        assertEquals(name, ZipNameCodec.decodeEntryName(name, utf8Flag = false))
    }

    @Test
    fun traversalAndAbsolutePathsAreUnsafe() {
        val unsafe = listOf(
            "../evil.txt",
            "foo/../../etc/passwd",
            "a/b/../../../x",
            "/etc/passwd",
            "\\Windows\\system32\\x",
            "C:/Windows/x",
            "C:\\Windows\\x",
            "dir/\u0000file",
            "",
        )
        for (name in unsafe) {
            assertTrue("'$name' must be unsafe", ZipNameCodec.isUnsafeEntryName(name))
            assertTrue(ZipNameCodec.checkEntryPath(name) is ZipEntryPathCheck.Unsafe)
        }
        assertEquals("parent-traversal", ZipNameCodec.unsafeReason("../x"))
        assertEquals("absolute-path", ZipNameCodec.unsafeReason("/x"))
        assertEquals("drive-prefix", ZipNameCodec.unsafeReason("C:/x"))
    }

    @Test
    fun normalChineseAndNestedPathsAreSafe() {
        val safe = listOf(
            "毕业设计/论文.pdf",
            "photos/2026/旅行/IMG_0001.jpg",
            "archive/readme.txt",
            "a/b/c/d/e",
            "报告（最终版）.docx",
        )
        for (name in safe) {
            assertEquals("'$name' should be safe", ZipEntryPathCheck.Safe, ZipNameCodec.checkEntryPath(name))
            assertFalse(ZipNameCodec.isUnsafeEntryName(name))
        }
    }
}

class ZipTreeBuilderTest {

    private fun entry(
        name: String,
        isDirectory: Boolean = name.endsWith("/"),
        size: Long = 0L,
        encrypted: Boolean = false,
    ) = ZipEntryInfo(name = name, isDirectory = isDirectory, sizeBytes = size, encrypted = encrypted)

    @Test
    fun buildsHierarchyFromFlatEntriesWithChineseNames() {
        val entries = listOf(
            entry("毕业设计/"),
            entry("毕业设计/论文.pdf", size = 1_024),
            entry("毕业设计/数据/"),
            entry("毕业设计/数据/样本.csv", size = 2048),
            entry("毕业设计/数据/图表/"),
            entry("毕业设计/数据/图表/图1.png", size = 4096),
            entry("readme.txt", size = 10),
        )
        val result = ZipTreeBuilder.build(entries)

        assertEquals(7, result.acceptedEntries)
        assertEquals(4, result.fileCount)
        assertEquals(3, result.directoryCount)
        assertTrue(result.rejectedUnsafe.isEmpty())

        val root = result.root
        // 根下文件夹排在文件前。
        assertEquals("毕业设计", root.children[0].name)
        assertEquals("readme.txt", root.children[1].name)

        val thesis = root.findChild("毕业设计")!!
        assertEquals(true, thesis.isDirectory)
        // 文件夹节点与文件节点按目录优先排序。
        assertEquals("数据", thesis.children[0].name)
        assertEquals("论文.pdf", thesis.children[1].name)
        assertEquals(1_024L, thesis.findChild("论文.pdf")!!.entry!!.sizeBytes)

        val data = thesis.findChild("数据")!!
        val charts = data.findChild("图表")!!
        assertEquals("图1.png", charts.findChild("图1.png")!!.name)

        val flattened = ZipTreeBuilder.flatten(root)
        assertEquals(7, flattened.size) // 除根外：3 个目录节点 + 4 个文件节点
    }

    @Test
    fun implicitParentDirectoriesAreCreatedForFileOnlyLists() {
        val result = ZipTreeBuilder.build(
            listOf(entry("a/b/c/file.txt", isDirectory = false, size = 1)),
        )
        val a = result.root.findChild("a")!!
        val b = a.findChild("b")!!
        val c = b.findChild("c")!!
        val file = c.findChild("file.txt")!!
        assertFalse(file.isDirectory)
        assertEquals("a/b/c/file.txt", file.path)
    }

    @Test
    fun fiveHundredChineseEntriesBuildWithoutLossOrGarbling() {
        val entries = (1..500).map { i ->
            val dir = "资料/第${(i % 20) + 1}组/"
            entry("${dir}中文文件_${i}.pdf", isDirectory = false, size = i.toLong() * 1024)
        }
        val result = ZipTreeBuilder.build(entries)
        assertEquals(500, result.fileCount)
        assertEquals(500, result.acceptedEntries)
        assertEquals(20, result.root.findChild("资料")!!.children.size)
        val allFiles = ZipTreeBuilder.flatten(result.root).filter { !it.isDirectory }
        assertEquals(500, allFiles.size)
        // 中文名完整保留（无乱码替换符）。
        assertTrue(allFiles.any { it.name == "中文文件_250.pdf" })
        assertFalse(allFiles.any { it.name.contains('�') })
    }

    @Test
    fun unsafeEntriesAreRejectedAndReportedButDoNotBreakPackage() {
        val entries = listOf(
            entry("ok/a.txt", isDirectory = false),
            entry("../evil.sh", isDirectory = false),
            entry("/abs/x.txt", isDirectory = false),
            entry("ok/b.txt", isDirectory = false),
        )
        val result = ZipTreeBuilder.build(entries)
        assertEquals(2, result.acceptedEntries)
        assertEquals(listOf("../evil.sh", "/abs/x.txt"), result.rejectedUnsafe)
        assertEquals(2, result.root.findChild("ok")!!.children.size)
    }

    @Test
    fun encryptedSummaryDetectsEncryptedEntries() {
        val summary = ZipTreeBuilder.summarize(
            listOf(
                entry("a.pdf", encrypted = false),
                entry("secret.zip", encrypted = true),
                entry("dir/", encrypted = false),
            ),
        )
        assertEquals(3, summary.totalEntries)
        assertEquals(2, summary.fileCount)
        assertEquals(1, summary.directoryCount)
        assertEquals(1, summary.encryptedCount)
        assertTrue(summary.hasEncrypted)

        val build = ZipTreeBuilder.build(
            listOf(entry("locked.pdf", encrypted = true, size = 100)),
        )
        assertEquals(1, build.encryptedCount)
    }
}
