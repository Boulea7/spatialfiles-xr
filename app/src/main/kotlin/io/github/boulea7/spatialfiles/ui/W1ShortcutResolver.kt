package io.github.boulea7.spatialfiles.ui

/**
 * W1 主窗键盘 / 手柄按键兜底（Item 4）：把 Compose [androidx.compose.ui.input.key.KeyEvent]
 * 映射成与设备无关的 [W1Shortcut]。本文件是纯 Kotlin（不 import android.view.KeyEvent），
 * 键码常量与 `android.view.KeyEvent` 对齐，因此映射规则可在纯 JUnit 下测试。
 *
 * 真机 / 键盘接线在 CabinetPane 的 `Modifier.onKeyEvent`：Compose 按键沿焦点链
 * 冒泡，子节点（如搜索框）已消费的事件不会到达根处理器；[W1KeyInput.consumed]
 * 仍保留给其他宿主 / 未来预览窗复用同一解析器。
 */
enum class W1Shortcut {
    /** Ctrl/⌘+F：聚焦搜索框。 */
    FocusSearch,

    /** F2：重命名键盘焦点条目（或上下文菜单条目）。 */
    RenameFocused,

    /** Delete：删除键盘焦点条目（走删除确认对话框）。 */
    DeleteFocused,

    /** DPAD 上：列表 / 网格向上滚动约 76dp。 */
    ScrollUp,

    /** DPAD 下：列表 / 网格向下滚动约 76dp。 */
    ScrollDown,

    /** PageUp：向上滚动约一个视口的 0.9。 */
    PageUp,

    /** PageDown：向下滚动约一个视口的 0.9。 */
    PageDown,

    /** Esc / BACK：应用内返回（对话框 / 菜单 / 路由 / 目录栈），根页交由宿主 finish。 */
    Back,
}

/**
 * 一次按键的归一化输入。
 *
 * @param keyCode Android 键码（取值见 [W1KeyCodes]，与 android.view.KeyEvent 一致）。
 * @param ctrlOrMeta Ctrl 或 ⌘（Meta）是否按下。
 * @param repeatCount Android KeyEvent repeatCount；>0 表示长按重复。
 * @param consumed 事件是否已被焦点链上的子节点消费。
 */
data class W1KeyInput(
    val keyCode: Int,
    val ctrlOrMeta: Boolean,
    val repeatCount: Int = 0,
    val consumed: Boolean = false,
)

/** 与 android.view.KeyEvent 常量同值的键码（编译期常量，纯 JVM 测试可直接引用）。 */
object W1KeyCodes {
    const val F: Int = 33 // KEYCODE_F
    const val F2: Int = 132 // KEYCODE_F2
    const val DELETE: Int = 67 // KEYCODE_DEL
    const val DPAD_UP: Int = 19 // KEYCODE_DPAD_UP
    const val DPAD_DOWN: Int = 20 // KEYCODE_DPAD_DOWN
    const val PAGE_UP: Int = 92 // KEYCODE_PAGE_UP
    const val PAGE_DOWN: Int = 93 // KEYCODE_PAGE_DOWN
    const val BACK: Int = 4 // KEYCODE_BACK（手柄 / 系统返回）
    const val ESCAPE: Int = 111 // KEYCODE_ESCAPE（物理键盘 Esc）
}

/** Back 语义同时覆盖系统返回键与物理键盘 Esc。 */
private fun isBackKeyCode(keyCode: Int): Boolean =
    keyCode == W1KeyCodes.BACK || keyCode == W1KeyCodes.ESCAPE

/**
 * 解析 W1 快捷键。
 *
 * 规则（任务 Item 4 锁定）：
 * - Ctrl/⌘+F → [W1Shortcut.FocusSearch]；
 * - F2 → [W1Shortcut.RenameFocused]；Delete → [W1Shortcut.DeleteFocused]；
 * - DPAD_UP/DOWN → [W1Shortcut.ScrollUp]/[W1Shortcut.ScrollDown]；
 * - PAGE_UP/DOWN → [W1Shortcut.PageUp]/[W1Shortcut.PageDown]；
 * - Esc/BACK → [W1Shortcut.Back]；
 * - 动作键的长按重复（[W1KeyInput.repeatCount] > 0）一律返回 null，避免连续重命名 / 删除 / 翻页；
 * - [W1KeyInput.consumed] 为 true，或模态对话框 / 上下文菜单打开时，除 [W1Shortcut.Back]
 *   （用于关闭最上层浮层）外全部让位给浮层自身的按键处理。
 */
fun resolveW1Shortcut(
    input: W1KeyInput,
    hasDialog: Boolean,
    hasContextMenu: Boolean,
): W1Shortcut? {
    // 已被下层（焦点子节点）消费：根快捷键不再重复处理。Back 例外——返回键语义
    // 由控制器 handleSpatialBack 统一裁决（关闭浮层 / 回退 / 退出）。
    if (input.consumed) {
        return if (isBackKeyCode(input.keyCode) && input.repeatCount == 0) {
            W1Shortcut.Back
        } else {
            null
        }
    }

    // 模态对话框或上下文菜单打开时，按键交给浮层；仅 Back/Esc 可关闭浮层。
    if (hasDialog || hasContextMenu) {
        return if (isBackKeyCode(input.keyCode) && input.repeatCount == 0) {
            W1Shortcut.Back
        } else {
            null
        }
    }

    // 长按重复只响应首次按下。
    if (input.repeatCount > 0) return null

    return when {
        input.keyCode == W1KeyCodes.F && input.ctrlOrMeta -> W1Shortcut.FocusSearch
        input.keyCode == W1KeyCodes.F2 -> W1Shortcut.RenameFocused
        input.keyCode == W1KeyCodes.DELETE -> W1Shortcut.DeleteFocused
        input.keyCode == W1KeyCodes.DPAD_UP -> W1Shortcut.ScrollUp
        input.keyCode == W1KeyCodes.DPAD_DOWN -> W1Shortcut.ScrollDown
        input.keyCode == W1KeyCodes.PAGE_UP -> W1Shortcut.PageUp
        input.keyCode == W1KeyCodes.PAGE_DOWN -> W1Shortcut.PageDown
        isBackKeyCode(input.keyCode) -> W1Shortcut.Back
        else -> null
    }
}
