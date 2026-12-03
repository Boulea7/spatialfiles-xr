package io.github.boulea7.spatialfiles.core.smb

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SmbFormValidatorTest {

    private fun validForm(
        host: String = "192.168.1.10",
        portText: String = "",
        share: String = "share",
        username: String = "demo",
        password: String = "demo-pass",
    ) = SmbForm(host = host, portText = portText, share = share, username = username, password = password)

    @Test
    fun defaultFormWithIpv4AndBlankPortIsValidAndDefaultsTo445() {
        val form = validForm()
        assertTrue(SmbFormValidator.isValid(form))
        assertEquals(445, SmbFormValidator.effectivePort(form))
    }

    @Test
    fun hostnameAndChineseShareAreValid() {
        assertTrue(SmbFormValidator.isValid(validForm(host = "nas.local", share = "公共")))
        assertTrue(SmbFormValidator.isValid(validForm(host = "My-NAS", portText = "445", share = "media")))
        assertTrue(SmbFormValidator.isValid(validForm(host = "localhost", portText = "8445")))
        assertEquals(8445, SmbFormValidator.effectivePort(validForm(portText = "8445")))
    }

    @Test
    fun portBoundariesAccepted() {
        assertTrue(SmbFormValidator.isValid(validForm(portText = "1")))
        assertTrue(SmbFormValidator.isValid(validForm(portText = "65535")))
    }

    @Test
    fun missingHostAndShareReported() {
        val issues = SmbFormValidator.validate(SmbForm(host = "  ", share = ""))
        assertTrue(issues.any { it.field == SmbField.HOST && it.code == SmbIssueCode.HOST_REQUIRED })
        assertTrue(issues.any { it.field == SmbField.SHARE && it.code == SmbIssueCode.SHARE_REQUIRED })
    }

    @Test
    fun malformedIpv4Rejected() {
        for (bad in listOf("999.1.1.1", "1.2.3", "1.2.3.4.5", "256.0.0.1", "192.168.01.1")) {
            val issues = SmbFormValidator.validate(validForm(host = bad))
            assertTrue("host '$bad' should be HOST_INVALID, got $issues",
                issues.any { it.code == SmbIssueCode.HOST_INVALID })
            assertFalse(SmbFormValidator.isValid(validForm(host = bad)))
        }
    }

    @Test
    fun hostnameWithSpacesOrBadCharsRejected() {
        for (bad in listOf("nas .local", "nas/local", "nas:445", "bad host!", "-nas", "nas-")) {
            val issues = SmbFormValidator.validate(validForm(host = bad))
            assertTrue("host '$bad' should be invalid, got $issues",
                issues.any { it.code == SmbIssueCode.HOST_INVALID })
        }
    }

    @Test
    fun fullWidthPeriodIsSpecificIssueAndCanBeReplacedToValid() {
        val form = validForm(host = "192。168。1。10")
        val issues = SmbFormValidator.validate(form)
        assertEquals(1, issues.size)
        assertEquals(SmbIssueCode.HOST_FULL_WIDTH_PERIOD, issues.single().code)
        // 全角拦截优先于语法错误，且表单不允许发起连接。
        assertFalse(SmbFormValidator.isValid(form))

        val fixed = form.copy(host = SmbFormValidator.halfWidthHost(form))
        assertEquals("192.168.1.10", fixed.host)
        assertTrue(SmbFormValidator.isValid(fixed))

        // 全角全角句点 U+FF0E 同样拦截与替换。
        val fw = validForm(host = "nas．local")
        assertTrue(SmbFormValidator.validate(fw).any { it.code == SmbIssueCode.HOST_FULL_WIDTH_PERIOD })
        assertEquals("nas.local", SmbFormValidator.halfWidthHost(fw))
    }

    @Test
    fun invalidPortsReportedWithDistinctCodes() {
        val nonNumeric = SmbFormValidator.validate(validForm(portText = "abc"))
        assertTrue(nonNumeric.any { it.field == SmbField.PORT && it.code == SmbIssueCode.PORT_INVALID })

        val zero = SmbFormValidator.validate(validForm(portText = "0"))
        assertTrue(zero.any { it.code == SmbIssueCode.PORT_OUT_OF_RANGE })

        val tooBig = SmbFormValidator.validate(validForm(portText = "70000"))
        assertTrue(tooBig.any { it.code == SmbIssueCode.PORT_OUT_OF_RANGE })

        val negative = SmbFormValidator.validate(validForm(portText = "-1"))
        // toIntOrNull 接受负号，但范围校验拦截。
        assertTrue(negative.any { it.code == SmbIssueCode.PORT_OUT_OF_RANGE })
    }

    @Test
    fun illegalShareCharactersRejected() {
        for (badShare in listOf("a/b", "a\\b", "share:name", "a*b", "a?b", "a\"b", "a<b>c|d")) {
            val issues = SmbFormValidator.validate(validForm(share = badShare))
            assertTrue("share '$badShare' should be SHARE_INVALID, got $issues",
                issues.any { it.code == SmbIssueCode.SHARE_INVALID })
        }
    }

    @Test
    fun blankUsernameAllowedForGuestStyleForms() {
        // 用户名留空不产生校验错误（是否允许访客由连接阶段决定）。
        val form = validForm(username = "", password = "")
        assertTrue(SmbFormValidator.isValid(form))
    }

    @Test
    fun hostSyntaxHelperDirectChecks() {
        assertTrue(SmbFormValidator.isValidHostSyntax("10.0.0.1"))
        assertTrue(SmbFormValidator.isValidHostSyntax("router"))
        assertTrue(SmbFormValidator.isValidHostSyntax("NAS-01.home"))
        assertFalse(SmbFormValidator.isValidHostSyntax(""))
        assertFalse(SmbFormValidator.isValidHostSyntax("192.168.1"))
        assertFalse(SmbFormValidator.isValidHostSyntax("2001:db8::1"))
    }
}
