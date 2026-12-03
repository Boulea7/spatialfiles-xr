package io.github.boulea7.spatialfiles.core.smb

import io.github.boulea7.spatialfiles.core.i18n.CoreCopy
import io.github.boulea7.spatialfiles.core.i18n.CoreI18n
import io.github.boulea7.spatialfiles.core.model.AppLocale

/**
 * SMB 连接失败的稳定错误分类（SPEC §4.1-8 / F3.5）。
 * 连接按 TCP 连通 → SMB2/3 协商 → 认证 → 列共享/根目录 四步推进，
 * 每步的底层异常（smbj 异常类型在 Android 数据层捕获）经 [SmbErrorClassifier]
 * 归并到这里的六类，再由 [SmbErrorAdvisor] 映射为中文可执行建议。
 */
enum class SmbConnectError(val code: String) {
    NETWORK_UNAVAILABLE("SMB_NETWORK_UNAVAILABLE"),
    TCP_UNREACHABLE_OR_TIMEOUT("SMB_TCP_TIMEOUT"),
    NEGOTIATION_FAILED("SMB_NEGOTIATION_FAILED"),
    AUTH_FAILED("SMB_AUTH_FAILED"),
    SHARE_NOT_FOUND("SMB_SHARE_NOT_FOUND"),
    UNKNOWN("SMB_UNKNOWN"),
}

/** 连接分步（与 W1 内联分步状态一一对应）。 */
enum class SmbConnectStage { TCP_CONNECT, NEGOTIATE, AUTHENTICATE, LIST_SHARES }

/** 数据层从异常/超时中识别出的失败信号。 */
enum class SmbFailureSignal {
    NO_NETWORK,
    TIMEOUT,
    UNREACHABLE,
    PROTOCOL_MISMATCH,
    AUTH_REJECTED,
    SHARE_MISSING,
    OTHER,
}

/** 一条可展示的诊断建议：标题 + 有序下一步 + 是否可重试 + 稳定错误码。 */
data class SmbAdvice(
    val error: SmbConnectError,
    val code: String,
    val headline: String,
    val steps: List<String>,
    val retryable: Boolean,
)

/**
 * 错误码 → 中文/English 可执行建议映射表。纯 Kotlin、无 Android 依赖，
 * `SmbErrorAdvisorTest` 覆盖全映射与关键中文短语。
 */
object SmbErrorAdvisor {

    fun advise(error: SmbConnectError, locale: AppLocale = AppLocale.ZH_CN): SmbAdvice {
        val copy = CoreI18n.forLocale(locale)
        return when (error) {
            SmbConnectError.NETWORK_UNAVAILABLE -> SmbAdvice(
                error = error,
                code = error.code,
                headline = copy.smbNetworkTitle,
                steps = listOf(copy.smbNetworkStep1, copy.smbNetworkStep2),
                retryable = true,
            )

            SmbConnectError.TCP_UNREACHABLE_OR_TIMEOUT -> SmbAdvice(
                error = error,
                code = error.code,
                headline = copy.smbTcpTitle,
                steps = listOf(
                    copy.smbTcpStep1,
                    copy.smbTcpStep2,
                    copy.smbTcpStep3,
                    copy.smbTcpStep4,
                ),
                retryable = true,
            )

            SmbConnectError.NEGOTIATION_FAILED -> SmbAdvice(
                error = error,
                code = error.code,
                headline = copy.smbNegotiationTitle,
                steps = listOf(
                    copy.smbNegotiationStep1,
                    copy.smbNegotiationStep2,
                    copy.smbNegotiationStep3,
                ),
                retryable = true,
            )

            SmbConnectError.AUTH_FAILED -> SmbAdvice(
                error = error,
                code = error.code,
                headline = copy.smbAuthTitle,
                steps = listOf(
                    copy.smbAuthStep1,
                    copy.smbAuthStep2,
                    copy.smbAuthStep3,
                ),
                retryable = true,
            )

            SmbConnectError.SHARE_NOT_FOUND -> SmbAdvice(
                error = error,
                code = error.code,
                headline = copy.smbShareTitle,
                steps = listOf(
                    copy.smbShareStep1,
                    copy.smbShareStep2,
                    copy.smbShareStep3,
                ),
                retryable = true,
            )

            SmbConnectError.UNKNOWN -> SmbAdvice(
                error = error,
                code = error.code,
                headline = copy.smbUnknownTitle,
                steps = listOf(copy.smbUnknownStep1, copy.smbUnknownStep2),
                retryable = true,
            )
        }
    }

    fun adviseByCode(code: String, locale: AppLocale = AppLocale.ZH_CN): SmbAdvice =
        advise(SmbConnectError.entries.firstOrNull { it.code == code } ?: SmbConnectError.UNKNOWN, locale)
}

/**
 * 把「连接阶段 + 失败信号」归并为 [SmbConnectError]。阶段优先：
 * 认证阶段的拒绝一定是 AUTH_FAILED；列共享阶段的缺失是 SHARE_NOT_FOUND；
 * 协商阶段的协议不匹配是 NEGOTIATION_FAILED；TCP 阶段的超时/不可达合并为
 * 「关机/超时」一类（SPEC 要求两类离线演示情形共用中文建议）。
 */
object SmbErrorClassifier {

    fun classify(stage: SmbConnectStage, signal: SmbFailureSignal): SmbConnectError = when (signal) {
        SmbFailureSignal.NO_NETWORK -> SmbConnectError.NETWORK_UNAVAILABLE

        SmbFailureSignal.AUTH_REJECTED -> SmbConnectError.AUTH_FAILED

        SmbFailureSignal.SHARE_MISSING -> SmbConnectError.SHARE_NOT_FOUND

        SmbFailureSignal.PROTOCOL_MISMATCH -> SmbConnectError.NEGOTIATION_FAILED

        SmbFailureSignal.TIMEOUT, SmbFailureSignal.UNREACHABLE ->
            when (stage) {
                SmbConnectStage.TCP_CONNECT -> SmbConnectError.TCP_UNREACHABLE_OR_TIMEOUT
                SmbConnectStage.NEGOTIATE -> SmbConnectError.NEGOTIATION_FAILED
                SmbConnectStage.AUTHENTICATE -> SmbConnectError.AUTH_FAILED
                SmbConnectStage.LIST_SHARES -> SmbConnectError.UNKNOWN
            }

        SmbFailureSignal.OTHER -> when (stage) {
            SmbConnectStage.TCP_CONNECT -> SmbConnectError.TCP_UNREACHABLE_OR_TIMEOUT
            SmbConnectStage.NEGOTIATE -> SmbConnectError.NEGOTIATION_FAILED
            SmbConnectStage.AUTHENTICATE -> SmbConnectError.AUTH_FAILED
            SmbConnectStage.LIST_SHARES -> SmbConnectError.SHARE_NOT_FOUND
        }
    }
}
