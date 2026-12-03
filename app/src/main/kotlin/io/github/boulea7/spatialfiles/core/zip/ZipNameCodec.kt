package io.github.boulea7.spatialfiles.core.zip

import java.nio.charset.Charset
import java.nio.charset.StandardCharsets

/** ZIP 条目路径安全检查结果。 */
sealed interface ZipEntryPathCheck {
    data object Safe : ZipEntryPathCheck

    /** 不安全（路径穿越 / 绝对路径 / 盘符 / NUL）；[reason] 为稳定机器码。 */
    data class Unsafe(val reason: String) : ZipEntryPathCheck
}

/**
 * ZIP 条目名编码与路径安全纯规则（SPEC §4.1-11 / §12）。
 *
 * 编码规则：ZIP 通用位标志 bit 11（UTF-8 标志，[UTF8_FLAG_BIT]）置位时条目名
 * 按 UTF-8 解码；未置位的中文 ZIP（Windows 中文区 WinRAR/资源管理器常见）
 * 按 GBK 回退，避免 ≥500 条目乱码。实际解压由 Apache Commons Compress 承担
 * （读取流时对未置标志条目指定 GBK charset，置标志时库自身走 UTF-8），
 * 本类把同一套判定与解码逻辑做成可 JVM 单测的纯函数。
 */
object ZipNameCodec {

    /** General purpose bit flag 的 UTF-8（EFS）位。 */
    const val UTF8_FLAG_BIT: Int = 0x800

    /** 无 UTF-8 标志时的中文回退字符集（Android 与桌面 JDK 均内置 GBK）。 */
    val LEGACY_CHARSET: Charset = Charset.forName("GBK")

    fun hasUtf8Flag(generalPurposeBitFlag: Int): Boolean =
        generalPurposeBitFlag and UTF8_FLAG_BIT != 0

    /** 从原始字节解码条目名：[utf8Flag] 为 true 走 UTF-8，否则 GBK 回退。 */
    fun decodeEntryName(rawBytes: ByteArray, utf8Flag: Boolean): String =
        if (utf8Flag) {
            String(rawBytes, StandardCharsets.UTF_8)
        } else {
            String(rawBytes, LEGACY_CHARSET)
        }

    /**
     * 库已按标志/配置解码出的条目名原样返回（Commons Compress 在 EFS 置位时
     * 强制 UTF-8，否则使用构造时传入的 GBK 编码）。保留此入口便于测试与
     * 未来其它 ZIP 读取器复用同一语义。
     */
    fun decodeEntryName(nameFromLibrary: String, utf8Flag: Boolean): String =
        nameFromLibrary

    /** 检查条目路径是否安全；拒绝 `..` 穿越、绝对路径、Windows 盘符与 NUL。 */
    fun checkEntryPath(name: String): ZipEntryPathCheck {
        if (name.isEmpty()) return ZipEntryPathCheck.Unsafe("empty")
        if (name.contains('\u0000')) return ZipEntryPathCheck.Unsafe("nul-byte")

        val normalized = name.replace('\\', '/')
        if (normalized.startsWith('/')) return ZipEntryPathCheck.Unsafe("absolute-path")
        if (DRIVE_PREFIX.containsMatchIn(normalized)) return ZipEntryPathCheck.Unsafe("drive-prefix")

        val segments = normalized.split('/')
        if (segments.any { it == ".." }) return ZipEntryPathCheck.Unsafe("parent-traversal")
        return ZipEntryPathCheck.Safe
    }

    fun isUnsafeEntryName(name: String): Boolean =
        checkEntryPath(name) is ZipEntryPathCheck.Unsafe

    /** 返回不安全原因码；安全返回 null。 */
    fun unsafeReason(name: String): String? =
        (checkEntryPath(name) as? ZipEntryPathCheck.Unsafe)?.reason

    private val DRIVE_PREFIX = Regex("""^[A-Za-z]:[\\/]""")
}
