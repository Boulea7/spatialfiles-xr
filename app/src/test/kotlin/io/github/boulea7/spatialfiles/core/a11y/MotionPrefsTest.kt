package io.github.boulea7.spatialfiles.core.a11y

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * [motionDurationMs] 的纯 JVM 断言：减弱动效开启时所有令牌时长归零，
 * 关闭时保持设计时长（Item 2 / SPEC §9 减弱动效口径）。
 */
class MotionPrefsTest {

    @Test
    fun motionDurationIsZeroWhenReduceMotionEnabled() {
        // 覆盖仓库实际使用的 DurPressMs(90) / DurFastMs(150) / DurBaseMs(260) / DurSlowMs(460)。
        assertEquals(0, motionDurationMs(90, reduceMotion = true))
        assertEquals(0, motionDurationMs(150, reduceMotion = true))
        assertEquals(0, motionDurationMs(260, reduceMotion = true))
        assertEquals(0, motionDurationMs(460, reduceMotion = true))
    }

    @Test
    fun motionDurationKeepsBaseWhenReduceMotionDisabled() {
        assertEquals(90, motionDurationMs(90, reduceMotion = false))
        assertEquals(150, motionDurationMs(150, reduceMotion = false))
        assertEquals(260, motionDurationMs(260, reduceMotion = false))
        assertEquals(460, motionDurationMs(460, reduceMotion = false))
    }

    @Test
    fun zeroBaseStaysZeroInBothModes() {
        assertEquals(0, motionDurationMs(0, reduceMotion = false))
        assertEquals(0, motionDurationMs(0, reduceMotion = true))
    }
}
