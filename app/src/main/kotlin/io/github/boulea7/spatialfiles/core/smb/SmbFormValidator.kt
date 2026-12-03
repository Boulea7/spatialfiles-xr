package io.github.boulea7.spatialfiles.core.smb

import io.github.boulea7.spatialfiles.core.path.PathUtils

/**
 * SMB 中文连接表单（SPEC §4.1-7 / F3.2）。端口在表单中是文本字段，
 * 以便拦截 `abc`、全角数字等输入；[port] 为解析后的可空整数。
 */
data class SmbForm(
    val host: String = "",
    val portText: String = "",
    val share: String = "",
    val username: String = "",
    val password: String = "",
    val domain: String = "",
    val remark: String = "",
) {
    val port: Int? get() = portText.trim().toIntOrNull()
}

enum class SmbField { HOST, PORT, SHARE, USERNAME, PASSWORD, DOMAIN, REMARK }

enum class SmbIssueCode {
    HOST_REQUIRED,
    /** 含全角句点 `。`/`．`：即时提示且不发起连接，提供一键替换。 */
    HOST_FULL_WIDTH_PERIOD,
    HOST_INVALID,
    PORT_INVALID,
    PORT_OUT_OF_RANGE,
    SHARE_REQUIRED,
    SHARE_INVALID,
}

data class FieldIssue(
    val field: SmbField,
    val code: SmbIssueCode,
    val detail: String? = null,
)

/**
 * SMB 表单纯校验规则（JVM 单测覆盖）。只做语法/必填/全角拦截，
 * 网络可达性与认证由 [SmbErrorAdvisor] 映射连接阶段错误。
 */
object SmbFormValidator {

    const val DEFAULT_PORT: Int = 445
    const val MIN_PORT: Int = 1
    const val MAX_PORT: Int = 65535

    private val IPV4 = Regex("""^(\d{1,3})\.(\d{1,3})\.(\d{1,3})\.(\d{1,3})$""")

    /** 主机名标签：字母数字开头结尾，中间可含连字符，单标签 1–63 字符。 */
    private val HOSTNAME_LABEL = Regex("""^[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?$""")

    fun validate(form: SmbForm): List<FieldIssue> {
        val issues = ArrayList<FieldIssue>()

        val host = form.host.trim()
        when {
            host.isEmpty() -> issues += FieldIssue(SmbField.HOST, SmbIssueCode.HOST_REQUIRED)
            PathUtils.hasFullWidthPeriod(host) ->
                issues += FieldIssue(SmbField.HOST, SmbIssueCode.HOST_FULL_WIDTH_PERIOD)
            !isValidHostSyntax(host) ->
                issues += FieldIssue(SmbField.HOST, SmbIssueCode.HOST_INVALID)
        }

        val portText = form.portText.trim()
        if (portText.isNotEmpty()) {
            val port = portText.toIntOrNull()
            when {
                port == null -> issues += FieldIssue(SmbField.PORT, SmbIssueCode.PORT_INVALID)
                port !in MIN_PORT..MAX_PORT ->
                    issues += FieldIssue(SmbField.PORT, SmbIssueCode.PORT_OUT_OF_RANGE, port.toString())
            }
        }

        val share = form.share.trim()
        when {
            share.isEmpty() -> issues += FieldIssue(SmbField.SHARE, SmbIssueCode.SHARE_REQUIRED)
            share.any { it in PathUtils.ILLEGAL_FILE_NAME_CHARS || PathUtils.isControlChar(it) } ->
                issues += FieldIssue(SmbField.SHARE, SmbIssueCode.SHARE_INVALID)
        }

        return issues
    }

    fun isValid(form: SmbForm): Boolean = validate(form).isEmpty()

    /** 端口为空或非法时回退默认 445（仅在校验通过后调用）。 */
    fun effectivePort(form: SmbForm): Int =
        form.portText.trim().toIntOrNull()?.takeIf { it in MIN_PORT..MAX_PORT } ?: DEFAULT_PORT

    /** 一键替换全角句点并 trim 后的半角地址。 */
    fun halfWidthHost(form: SmbForm): String =
        PathUtils.replaceFullWidthPeriod(form.host.trim())

    /**
     * 主机语法：严格 IPv4（每段 0–255 且不允许前导零，避免 `010` 被当作八进制）
     * 或 DNS/NetBIOS 风格主机名（点分标签，总长 ≤253；允许 `localhost`、
     * `nas.local`）。纯数字点分但不是合法 IPv4（如 `1.2.3`）判为非法。
     * v1 表单不接受 IPv6 与带端口的 host（端口走独立字段）。
     */
    fun isValidHostSyntax(host: String): Boolean {
        val normalized = PathUtils.replaceFullWidthPeriod(host.trim())
        if (normalized.isEmpty() || normalized.length > 253) return false

        IPV4.matchEntire(normalized)?.let { match ->
            return match.groupValues.drop(1).all { segment ->
                segment.toInt() in 0..255 && (segment.length == 1 || !segment.startsWith("0"))
            }
        }

        // 纯数字与点组成的地址必须是上面的严格 IPv4。
        if (NUMERIC_DOTTED.matches(normalized)) return false

        // IPv6 / 冒号形式不在 v1 表单范围。
        if (normalized.contains(':')) return false

        val labels = normalized.split('.')
        return labels.all { label ->
            label.isNotEmpty() && label.length <= 63 && HOSTNAME_LABEL.matches(label)
        }
    }

    private val NUMERIC_DOTTED = Regex("""^[0-9.]+$""")
}
