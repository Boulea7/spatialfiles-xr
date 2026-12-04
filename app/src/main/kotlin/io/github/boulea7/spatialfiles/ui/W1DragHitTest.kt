package io.github.boulea7.spatialfiles.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect

/**
 * W1 长按拖拽整理（交互 Q1+C2，依据 docs/SPEC.md F6.2 / F2.3）的纯函数命中测试：
 * 拖拽阴影锚点 [point]（与 [rects] 同为根布局坐标系，来自各来源行
 * `onGloballyPositioned { it.boundsInRoot() }`）落在哪个来源行矩形内。
 *
 * 来源行矩形互不重叠且按 SourceRail 自上而下记录；命中矩形即返回其 sourceId，
 * 落在行间隙 / 栏外 / 空表时返回 null（UI 不显示落点高亮，松手也不建复制任务）。
 *
 * 纯 Kotlin + Compose geometry 值类型，无 Android 框架依赖，由 W1DragHitTestTest 覆盖。
 */
fun hitTestSource(rects: Map<String, Rect>, point: Offset): String? =
    rects.entries.firstOrNull { (_, rect) -> rect.contains(point) }?.key
