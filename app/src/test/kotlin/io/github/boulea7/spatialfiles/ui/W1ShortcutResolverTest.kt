package io.github.boulea7.spatialfiles.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * [resolveW1Shortcut] 纯 JVM 映射测试：不依赖 Robolectric / Compose / Android
 * 运行时（键码常量在 [W1KeyCodes] 内与 android.view.KeyEvent 同值）。
 */
class W1ShortcutResolverTest {

    private fun input(
        keyCode: Int,
        ctrlOrMeta: Boolean = false,
        repeatCount: Int = 0,
        consumed: Boolean = false,
    ) = W1KeyInput(
        keyCode = keyCode,
        ctrlOrMeta = ctrlOrMeta,
        repeatCount = repeatCount,
        consumed = consumed,
    )

    @Test
    fun ctrlOrMetaFFocusesSearchOnlyWithModifier() {
        assertEquals(
            W1Shortcut.FocusSearch,
            resolveW1Shortcut(input(W1KeyCodes.F, ctrlOrMeta = true), hasDialog = false, hasContextMenu = false),
        )
        // 裸 F 不是快捷键（避免与未来的单键操作冲突）。
        assertNull(resolveW1Shortcut(input(W1KeyCodes.F), false, false))
        // Ctrl+F 的长按重复不触发。
        assertNull(
            resolveW1Shortcut(input(W1KeyCodes.F, ctrlOrMeta = true, repeatCount = 3), false, false),
        )
    }

    @Test
    fun functionAndDeleteKeysMapToRenameAndDelete() {
        assertEquals(W1Shortcut.RenameFocused, resolveW1Shortcut(input(W1KeyCodes.F2), false, false))
        assertEquals(W1Shortcut.DeleteFocused, resolveW1Shortcut(input(W1KeyCodes.DELETE), false, false))
    }

    @Test
    fun dpadAndPageKeysMapToScrollShortcuts() {
        assertEquals(W1Shortcut.ScrollUp, resolveW1Shortcut(input(W1KeyCodes.DPAD_UP), false, false))
        assertEquals(W1Shortcut.ScrollDown, resolveW1Shortcut(input(W1KeyCodes.DPAD_DOWN), false, false))
        assertEquals(W1Shortcut.PageUp, resolveW1Shortcut(input(W1KeyCodes.PAGE_UP), false, false))
        assertEquals(W1Shortcut.PageDown, resolveW1Shortcut(input(W1KeyCodes.PAGE_DOWN), false, false))
    }

    @Test
    fun backAndEscapeKeysMapToBack() {
        // 手柄 / 系统返回键 KEYCODE_BACK 与物理键盘 Esc(KEYCODE_ESCAPE) 同语义。
        assertEquals(W1Shortcut.Back, resolveW1Shortcut(input(W1KeyCodes.BACK), false, false))
        assertEquals(W1Shortcut.Back, resolveW1Shortcut(input(W1KeyCodes.ESCAPE), false, false))
    }

    @Test
    fun repeatEventsAreIgnoredForActionKeys() {
        // 长按重复：所有动作键只响应首次按下。
        assertNull(resolveW1Shortcut(input(W1KeyCodes.F2, repeatCount = 1), false, false))
        assertNull(resolveW1Shortcut(input(W1KeyCodes.DELETE, repeatCount = 2), false, false))
        assertNull(resolveW1Shortcut(input(W1KeyCodes.DPAD_UP, repeatCount = 5), false, false))
        assertNull(resolveW1Shortcut(input(W1KeyCodes.DPAD_DOWN, repeatCount = 5), false, false))
        assertNull(resolveW1Shortcut(input(W1KeyCodes.PAGE_UP, repeatCount = 1), false, false))
        assertNull(resolveW1Shortcut(input(W1KeyCodes.PAGE_DOWN, repeatCount = 1), false, false))
        // Back 的重复也不重复触发。
        assertNull(resolveW1Shortcut(input(W1KeyCodes.BACK, repeatCount = 1), false, false))
    }

    @Test
    fun consumedEventsAreBlockedExceptBack() {
        assertNull(resolveW1Shortcut(input(W1KeyCodes.F2, consumed = true), false, false))
        assertNull(resolveW1Shortcut(input(W1KeyCodes.DELETE, consumed = true), false, false))
        assertNull(resolveW1Shortcut(input(W1KeyCodes.DPAD_DOWN, consumed = true), false, false))
        assertNull(resolveW1Shortcut(input(W1KeyCodes.F, ctrlOrMeta = true, consumed = true), false, false))
        // 已消费的 Back 仍交给控制器裁决（与系统返回语义一致）。
        assertEquals(W1Shortcut.Back, resolveW1Shortcut(input(W1KeyCodes.BACK, consumed = true), false, false))
    }

    @Test
    fun openDialogBlocksAllShortcutsExceptBack() {
        val dialogOpen = true
        assertNull(resolveW1Shortcut(input(W1KeyCodes.F, ctrlOrMeta = true), dialogOpen, false))
        assertNull(resolveW1Shortcut(input(W1KeyCodes.F2), dialogOpen, false))
        assertNull(resolveW1Shortcut(input(W1KeyCodes.DELETE), dialogOpen, false))
        assertNull(resolveW1Shortcut(input(W1KeyCodes.DPAD_DOWN), dialogOpen, false))
        assertNull(resolveW1Shortcut(input(W1KeyCodes.PAGE_DOWN), dialogOpen, false))
        assertEquals(W1Shortcut.Back, resolveW1Shortcut(input(W1KeyCodes.BACK), dialogOpen, false))
        assertEquals(W1Shortcut.Back, resolveW1Shortcut(input(W1KeyCodes.ESCAPE), dialogOpen, false))
        // 对话框打开时 Back/Esc 长按重复不触发。
        assertNull(resolveW1Shortcut(input(W1KeyCodes.BACK, repeatCount = 1), dialogOpen, false))
        assertNull(resolveW1Shortcut(input(W1KeyCodes.ESCAPE, repeatCount = 1), dialogOpen, false))
    }

    @Test
    fun openContextMenuBlocksAllShortcutsExceptBack() {
        val menuOpen = true
        assertNull(resolveW1Shortcut(input(W1KeyCodes.F2), false, menuOpen))
        assertNull(resolveW1Shortcut(input(W1KeyCodes.DELETE), false, menuOpen))
        assertNull(resolveW1Shortcut(input(W1KeyCodes.DPAD_UP), false, menuOpen))
        assertEquals(W1Shortcut.Back, resolveW1Shortcut(input(W1KeyCodes.BACK), false, menuOpen))
    }

    @Test
    fun unknownKeyCodeReturnsNull() {
        assertNull(resolveW1Shortcut(input(999), false, false))
        // 裸 F（无 Ctrl/⌘）不是 FocusSearch。
        assertNull(resolveW1Shortcut(input(W1KeyCodes.F, ctrlOrMeta = false), false, false))
    }

    @Test
    fun functionKeysKeepMappingWithOrWithoutModifier() {
        // F2 / Delete 是专用功能键，修饰键不改变其映射（与任务锁定的映射一致）。
        assertEquals(
            W1Shortcut.RenameFocused,
            resolveW1Shortcut(input(W1KeyCodes.F2, ctrlOrMeta = true), false, false),
        )
        assertEquals(
            W1Shortcut.DeleteFocused,
            resolveW1Shortcut(input(W1KeyCodes.DELETE, ctrlOrMeta = true), false, false),
        )
    }
}
