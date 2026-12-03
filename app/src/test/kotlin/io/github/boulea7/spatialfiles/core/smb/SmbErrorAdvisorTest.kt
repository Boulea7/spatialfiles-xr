package io.github.boulea7.spatialfiles.core.smb

import io.github.boulea7.spatialfiles.core.model.AppLocale
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SmbErrorAdvisorTest {

    private val allErrors = SmbConnectError.entries

    @Test
    fun everyErrorHasCompleteChineseAdviceWithActionableSteps() {
        for (error in allErrors) {
            val advice = SmbErrorAdvisor.advise(error, AppLocale.ZH_CN)
            assertEquals(error.code, advice.code)
            assertTrue("${error} headline blank", advice.headline.isNotBlank())
            assertTrue("${error} needs at least 2 steps", advice.steps.size >= 2)
            assertTrue("${error} steps must be non-blank", advice.steps.all { it.isNotBlank() })
            assertTrue("${error} should be retryable", advice.retryable)
        }
    }

    @Test
    fun chineseMappingCoversTheFourDemoScenariosFromSpec() {
        // 关机/超时 → 同 Wi-Fi / AP 隔离 / 防火墙 / NetSight 清单。
        val tcp = SmbErrorAdvisor.advise(SmbConnectError.TCP_UNREACHABLE_OR_TIMEOUT, AppLocale.ZH_CN)
        assertTrue(tcp.headline.contains("关机") || tcp.headline.contains("超时"))
        val tcpText = tcp.steps.joinToString()
        assertTrue(tcpText.contains("同一个 Wi-Fi") || tcpText.contains("同一 Wi-Fi"))
        assertTrue(tcpText.contains("AP 隔离"))
        assertTrue(tcpText.contains("445"))
        assertTrue(tcpText.contains("NetSight"))

        // 认证失败 → 用户名密码 / 大小写 / 全角字符。
        val auth = SmbErrorAdvisor.advise(SmbConnectError.AUTH_FAILED, AppLocale.ZH_CN)
        assertTrue(auth.headline.contains("密码") || auth.headline.contains("认证"))
        assertTrue(auth.steps.joinToString().contains("全角"))

        // 共享不存在 → 共享名大小写 / 示例 share、公共。
        val share = SmbErrorAdvisor.advise(SmbConnectError.SHARE_NOT_FOUND, AppLocale.ZH_CN)
        assertTrue(share.headline.contains("共享名"))
        val shareText = share.steps.joinToString()
        assertTrue(shareText.contains("share"))
        assertTrue(shareText.contains("公共"))

        // 协商失败 → SMB2/3、不支持 SMB1。
        val nego = SmbErrorAdvisor.advise(SmbConnectError.NEGOTIATION_FAILED, AppLocale.ZH_CN)
        val negoText = nego.steps.joinToString() + nego.headline
        assertTrue(negoText.contains("SMB2") && negoText.contains("SMB3"))
        assertTrue(negoText.contains("SMB1"))

        // 无网络（飞行模式验收）。
        val net = SmbErrorAdvisor.advise(SmbConnectError.NETWORK_UNAVAILABLE, AppLocale.ZH_CN)
        assertTrue(net.steps.joinToString().contains("飞行模式"))
        assertTrue(net.steps.joinToString().contains("离线"))
    }

    @Test
    fun englishAdviceIsCompleteAndContainsKeyTerms() {
        val tcp = SmbErrorAdvisor.advise(SmbConnectError.TCP_UNREACHABLE_OR_TIMEOUT, AppLocale.EN)
        assertTrue(tcp.headline.contains("timed out") || tcp.headline.contains("off"))
        val tcpText = tcp.steps.joinToString()
        assertTrue(tcpText.contains("same Wi-Fi") || tcpText.contains("same LAN"))
        assertTrue(tcpText.contains("AP/client isolation") || tcpText.contains("isolation"))
        assertTrue(tcpText.contains("445"))

        val auth = SmbErrorAdvisor.advise(SmbConnectError.AUTH_FAILED, AppLocale.EN)
        assertTrue(auth.headline.contains("Authentication failed"))
        assertTrue(auth.steps.joinToString().contains("full-width"))

        val share = SmbErrorAdvisor.advise(SmbConnectError.SHARE_NOT_FOUND, AppLocale.EN)
        assertTrue(share.headline.contains("share was not found"))
        assertTrue(share.steps.joinToString().contains("Public"))

        val nego = SmbErrorAdvisor.advise(SmbConnectError.NEGOTIATION_FAILED, AppLocale.EN)
        val text = nego.headline + nego.steps.joinToString()
        assertTrue(text.contains("SMB2") && text.contains("SMB3") && text.contains("SMB1"))

        val net = SmbErrorAdvisor.advise(SmbConnectError.NETWORK_UNAVAILABLE, AppLocale.EN)
        assertTrue(net.steps.joinToString().contains("Airplane mode"))
    }

    @Test
    fun adviseByCodeFallsBackToUnknown() {
        assertEquals(
            SmbConnectError.AUTH_FAILED,
            SmbErrorAdvisor.adviseByCode("SMB_AUTH_FAILED").error,
        )
        assertEquals(
            SmbConnectError.UNKNOWN,
            SmbErrorAdvisor.adviseByCode("not-a-code").error,
        )
    }

    @Test
    fun classifierMapsStageAndSignalAccordingToSpecPipeline() {
        // TCP 阶段超时/不可达 → 关机/超时类。
        assertEquals(
            SmbConnectError.TCP_UNREACHABLE_OR_TIMEOUT,
            SmbErrorClassifier.classify(SmbConnectStage.TCP_CONNECT, SmbFailureSignal.TIMEOUT),
        )
        assertEquals(
            SmbConnectError.TCP_UNREACHABLE_OR_TIMEOUT,
            SmbErrorClassifier.classify(SmbConnectStage.TCP_CONNECT, SmbFailureSignal.UNREACHABLE),
        )
        // 无网络优先于阶段。
        assertEquals(
            SmbConnectError.NETWORK_UNAVAILABLE,
            SmbErrorClassifier.classify(SmbConnectStage.TCP_CONNECT, SmbFailureSignal.NO_NETWORK),
        )
        // 协商阶段协议不匹配。
        assertEquals(
            SmbConnectError.NEGOTIATION_FAILED,
            SmbErrorClassifier.classify(SmbConnectStage.NEGOTIATE, SmbFailureSignal.PROTOCOL_MISMATCH),
        )
        // 认证拒绝。
        assertEquals(
            SmbConnectError.AUTH_FAILED,
            SmbErrorClassifier.classify(SmbConnectStage.AUTHENTICATE, SmbFailureSignal.AUTH_REJECTED),
        )
        // 列共享阶段缺失。
        assertEquals(
            SmbConnectError.SHARE_NOT_FOUND,
            SmbErrorClassifier.classify(SmbConnectStage.LIST_SHARES, SmbFailureSignal.SHARE_MISSING),
        )
        // 认证阶段超时归认证类。
        assertEquals(
            SmbConnectError.AUTH_FAILED,
            SmbErrorClassifier.classify(SmbConnectStage.AUTHENTICATE, SmbFailureSignal.TIMEOUT),
        )
    }
}
