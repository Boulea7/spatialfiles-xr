package io.github.boulea7.spatialfiles.core

/**
 * 可注入时钟：领域核心不直接调用 `System.currentTimeMillis()`，
 * 生产环境用 [SystemClock]，JVM 单测注入固定时钟或直接传 `nowMs`。
 */
interface Clock {
    fun nowMillis(): Long
}

object SystemClock : Clock {
    override fun nowMillis(): Long = System.currentTimeMillis()
}
