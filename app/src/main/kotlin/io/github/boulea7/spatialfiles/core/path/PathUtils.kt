package io.github.boulea7.spatialfiles.core.path

/**
 * 源内相对路径值对象。路径统一使用 `/` 分隔的 POSIX 风格（SAF DocumentId、
 * ZIP 条目、SMB 相对路径在领域层都归一到这里）；Android `content://` URI
 * 与 SMB `\\host\share` 端点由各自的 `FileSource` 适配器负责转换。
 */
data class FilePath(val value: String) {
    val segments: List<String> get() = PathUtils.splitPath(value)

    val name: String get() = PathUtils.baseName(value)

    fun child(name: String): FilePath = FilePath(PathUtils.joinPath(segments + name))

    fun parent(): FilePath? = PathUtils.parentPath(value)?.let(::FilePath)

    override fun toString(): String = value

    companion object {
        val ROOT: FilePath = FilePath("")
    }
}

/** 文件名校验结果（前端拦截 + 后端规则共用，SPEC F2.4 / §12 验收）。 */
sealed interface FileNameValidation {
    data object Valid : FileNameValidation

    /** 空白或空文件名。 */
    data object Blank : FileNameValidation

    /** 含 `/ \ : * ? " < > |` 或控制字符；[chars] 为去重后的非法字符。 */
    data class IllegalChars(val chars: List<Char>) : FileNameValidation

    /** Windows/FAT/SMB 保留设备名（CON、PRN、AUX、NUL、COM1–9、LPT1–9）。 */
    data class Reserved(val name: String) : FileNameValidation

    /** FAT32/exFAT 与 Windows 不允许文件名以空格或句点结尾。 */
    data object TrailingDotOrSpace : FileNameValidation
}

class InvalidFileNameException(val validation: FileNameValidation) :
    IllegalArgumentException("Invalid file name: $validation")

/**
 * 路径与文件名纯规则：非法字符、保留名、全角句点检测/替换、路径分段与扩展名。
 * 不依赖 Android，可直接 JVM 单测。
 */
object PathUtils {

    const val SEPARATOR: Char = '/'

    /** SPEC F2.4 列明的非法文件名字符（含路径分隔符与 Windows 保留标点）。 */
    val ILLEGAL_FILE_NAME_CHARS: Set<Char> =
        setOf('/', '\\', ':', '*', '?', '"', '<', '>', '|')

    /** 全角句点 `。`（U+3002）与全角半角句点 `．`（U+FF0E）——中文 IME 常见误输入。 */
    const val FULL_WIDTH_PERIOD_IDEOGRAPHIC: Char = '。'
    const val FULL_WIDTH_PERIOD_FULLWIDTH: Char = '．'

    private val RESERVED_WINDOWS_BASE_NAMES: Set<String> =
        setOf("CON", "PRN", "AUX", "NUL") +
            (1..9).flatMap { n -> listOf("COM$n", "LPT$n") }

    fun isControlChar(c: Char): Boolean = c.code in 0x00..0x1F

    /** 返回名称中出现的非法字符（去重、保持出现顺序）。 */
    fun illegalCharsIn(name: String): List<Char> =
        name.toList().filter { it in ILLEGAL_FILE_NAME_CHARS || isControlChar(it) }.distinct()

    /** 是否为 Windows/FAT 保留设备名（忽略扩展名与大小写，如 `CON.txt` 仍算保留）。 */
    fun isReservedName(name: String): Boolean {
        val base = baseName(name).substringBefore('.').uppercase()
        return base in RESERVED_WINDOWS_BASE_NAMES
    }

    /**
     * 校验文件名。顺序：空 → 非法字符 → 结尾空格/句点 → 保留名。
     * 调用方（重命名对话框）据结果给出中文提示并阻止提交。
     */
    fun validateFileName(name: String): FileNameValidation {
        if (name.isBlank()) return FileNameValidation.Blank
        val illegal = illegalCharsIn(name)
        if (illegal.isNotEmpty()) return FileNameValidation.IllegalChars(illegal)
        if (name.last() == ' ' || name.last() == '.') {
            return FileNameValidation.TrailingDotOrSpace
        }
        if (isReservedName(name)) return FileNameValidation.Reserved(name)
        return FileNameValidation.Valid
    }

    /** 校验通过返回原名，否则抛 [InvalidFileNameException]（IO 层兜底）。 */
    fun requireValidFileName(name: String): String {
        val result = validateFileName(name)
        if (result !is FileNameValidation.Valid) throw InvalidFileNameException(result)
        return name
    }

    /** 地址/主机输入中是否含全角句点（SPEC F3.2：即时提示且不发起连接）。 */
    fun hasFullWidthPeriod(text: String): Boolean =
        text.any { it == FULL_WIDTH_PERIOD_IDEOGRAPHIC || it == FULL_WIDTH_PERIOD_FULLWIDTH }

    /** 把全角句点一键替换为英文半角 `.`。 */
    fun replaceFullWidthPeriod(text: String): String =
        text.replace(FULL_WIDTH_PERIOD_IDEOGRAPHIC, '.')
            .replace(FULL_WIDTH_PERIOD_FULLWIDTH, '.')

    /** 按 `/` 与 `\` 分段并丢弃空段（同时兼容 POSIX 与 Windows/SMB 风格路径）。 */
    fun splitPath(path: String): List<String> =
        path.split('/', '\\').filter { it.isNotEmpty() }

    fun joinPath(segments: List<String>): String = segments.joinToString(separator = "/")

    /** 父路径；根下一级（无父）返回 null。 */
    fun parentPath(path: String): String? {
        val segments = splitPath(path)
        if (segments.size <= 1) return null
        return joinPath(segments.dropLast(1))
    }

    /** 路径最后一段（文件名/目录名）；空路径或纯分隔符返回空串。 */
    fun baseName(path: String): String {
        val trimmed = path.trimEnd('/', '\\')
        val separatorIndex = maxOf(trimmed.lastIndexOf('/'), trimmed.lastIndexOf('\\'))
        return if (separatorIndex < 0) trimmed else trimmed.substring(separatorIndex + 1)
    }

    /** 去掉最后一个扩展名（`报告.最终.pdf` → `报告.最终`；`.gitignore` → `.gitignore`）。 */
    fun fileNameWithoutExtension(name: String): String {
        val base = baseName(name)
        val dot = base.lastIndexOf('.')
        return if (dot <= 0) base else base.substring(0, dot)
    }

    /** 小写扩展名（不含点）；无扩展名返回空串。 */
    fun extensionOf(name: String): String {
        val base = baseName(name)
        val dot = base.lastIndexOf('.')
        return if (dot < 0 || dot == base.length - 1) "" else base.substring(dot + 1).lowercase()
    }

    /** 把反斜杠统一为正斜杠。 */
    fun normalizeSlashes(path: String): String = path.replace('\\', '/')
}
