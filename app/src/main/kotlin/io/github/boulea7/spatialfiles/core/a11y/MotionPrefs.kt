package io.github.boulea7.spatialfiles.core.a11y

/**
 * 「减弱动效」时长映射（docs/SPEC.md §9 交互口径：开启减弱动效时关闭弹簧 / 缩放 /
 * 颜色过渡，保留状态变化本身）。
 *
 * 纯 Kotlin 函数，不依赖 Compose 或 Android，可在 JVM 单测中直接断言；UI 层把
 * `SpatialTokens.DurFastMs` 等令牌时长与 `LocalReduceMotion.current` 传入即可。
 * Compose 的 `tween(durationMillis = 0)` 会在一帧内落到目标值，等价于「无过渡」。
 *
 * @param baseMs 设计令牌定义的常规过渡时长（毫秒，正数）。
 * @param reduceMotion 设置中的减弱动效开关（`AppSettings.reduceMotion`）。
 * @return 开启减弱动效时恒为 `0`；否则原样返回 [baseMs]（含调用方传入的 0）。
 */
fun motionDurationMs(baseMs: Int, reduceMotion: Boolean): Int =
    if (reduceMotion) 0 else baseMs
