package io.github.boulea7.spatialfiles.core.preview

import io.github.boulea7.spatialfiles.core.path.PathUtils

/**
 * 文件类型路由（SPEC §4.1-12~15 / F4、F6.3）：
 * 图片 / PDF / ZIP / 文本走 W2 内置预览；视频 / 音频经 FileProvider 或 SAF
 * 持久 URI 交外部播放器（优先 OpenStereoPlayer，无匹配弹系统选择器）；
 * 其余类型「用其他应用打开」。SpatialFiles 不实现视频解码。
 */
enum class PreviewKind(val builtIn: Boolean) {
    IMAGE(true),
    PDF(true),
    ZIP(true),
    TEXT(true),
    VIDEO(false),
    AUDIO(false),
    EXTERNAL(false),
}

object TypeRouter {

    private val IMAGE_EXTENSIONS = setOf(
        "jpg", "jpeg", "png", "webp", "gif", "heic", "heif", "bmp", "avif",
    )

    private val PDF_EXTENSIONS = setOf("pdf")

    private val ZIP_EXTENSIONS = setOf("zip")

    private val TEXT_EXTENSIONS = setOf(
        "txt", "text", "md", "markdown", "log", "csv", "tsv", "json", "xml",
        "yaml", "yml", "ini", "conf", "config", "cfg", "properties", "env",
        "html", "htm", "css", "js", "mjs", "ts", "tsx", "jsx",
        "kt", "kts", "java", "py", "c", "h", "cpp", "cc", "cxx", "hpp", "hh",
        "cs", "go", "rs", "rb", "php", "swift", "m", "mm", "sh", "bash", "zsh",
        "bat", "cmd", "ps1", "sql", "gradle", "toml", "lock", "gitignore",
    )

    private val VIDEO_EXTENSIONS = setOf(
        "mp4", "mkv", "mov", "avi", "webm", "m4v", "3gp", "3g2", "ts", "mts",
        "m2ts", "flv", "wmv", "mpg", "mpeg",
    )

    private val AUDIO_EXTENSIONS = setOf(
        "mp3", "wav", "flac", "aac", "ogg", "oga", "m4a", "opus", "amr", "wma",
    )

    /** 非 `text/` 通配类型但按文本预览的 MIME（如 JSON / XML / 脚本）。 */
    private val TEXT_MIME_EXACT = setOf(
        "application/json",
        "application/xml",
        "application/javascript",
        "application/x-javascript",
        "application/typescript",
        "application/x-yaml",
        "application/yaml",
        "application/csv",
        "application/x-csv",
        "application/sql",
        "application/x-sh",
        "application/x-shellscript",
    )

    /**
     * 路由：MIME 提示能判定时优先（提供方可能给出准确类型），
     * 否则按扩展名；都无法识别归 [PreviewKind.EXTERNAL]。
     */
    fun route(fileName: String, mimeHint: String? = null): PreviewKind {
        routeByMime(mimeHint)?.let { return it }
        return routeByExtension(PathUtils.extensionOf(fileName)) ?: PreviewKind.EXTERNAL
    }

    fun isBuiltInPreview(fileName: String, mimeHint: String? = null): Boolean =
        route(fileName, mimeHint).builtIn

    fun routeByMime(mime: String?): PreviewKind? {
        if (mime.isNullOrBlank()) return null
        val normalized = mime.substringBefore(';').trim().lowercase()
        if (normalized.isEmpty() || normalized == "application/octet-stream") return null
        return when {
            normalized.startsWith("image/") -> PreviewKind.IMAGE
            normalized == "application/pdf" -> PreviewKind.PDF
            normalized in ZIP_MIME -> PreviewKind.ZIP
            normalized.startsWith("text/") || normalized in TEXT_MIME_EXACT -> PreviewKind.TEXT
            normalized.startsWith("video/") -> PreviewKind.VIDEO
            normalized.startsWith("audio/") -> PreviewKind.AUDIO
            else -> null
        }
    }

    fun routeByExtension(extension: String): PreviewKind? {
        val ext = extension.trim().lowercase().removePrefix(".")
        if (ext.isEmpty()) return null
        return when (ext) {
            in IMAGE_EXTENSIONS -> PreviewKind.IMAGE
            in PDF_EXTENSIONS -> PreviewKind.PDF
            in ZIP_EXTENSIONS -> PreviewKind.ZIP
            in TEXT_EXTENSIONS -> PreviewKind.TEXT
            in VIDEO_EXTENSIONS -> PreviewKind.VIDEO
            in AUDIO_EXTENSIONS -> PreviewKind.AUDIO
            else -> null
        }
    }

    private val ZIP_MIME = setOf(
        "application/zip",
        "application/x-zip",
        "application/x-zip-compressed",
        "multipart/x-zip",
    )
}
