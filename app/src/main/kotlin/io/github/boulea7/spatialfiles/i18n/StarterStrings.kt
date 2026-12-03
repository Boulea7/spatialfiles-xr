package io.github.boulea7.spatialfiles.i18n

import io.github.boulea7.spatialfiles.state.HelloRoute

enum class HelloLocale {
    ZH_CN,
    EN_US,
}

/**
 * All user-facing copy for the Hello Space starter.
 *
 * The in-app language defaults to Simplified Chinese ([HelloLocale.ZH_CN]) and can
 * be toggled at runtime; the Android resource strings under `res/values*` cover the
 * launcher label and system-level locales. Keep every string short enough for the
 * calibrated spatial typography scale (body >= 17 sp).
 */
data class HelloCopy(
    val brandWordmark: String,
    val tabLabels: Map<HelloRoute, String>,
    val headings: Map<HelloRoute, String>,
    val helloEyebrow: String,
    val helloTitle: String,
    val helloBody: String,
    val counterLabel: String,
    val counterHint: String,
    val countButton: String,
    val soundButton: String,
    val craftTitle: String,
    val craftBody: String,
    val craftNote: String,
    val reduceTransparency: String,
    val windowsTitle: String,
    val windowsBody: String,
    val openSecondWindowButton: String,
    val openInspectorButton: String,
    val ornamentInspector: String,
    val ornamentLangToggle: String,
    val statusReady: String,
    val statusSwitchedTab: (label: String) -> String,
    val statusCounted: (count: Int) -> String,
    val statusSound: (count: Int) -> String,
    val statusSecondOpened: String,
    val statusSecondClosed: String,
    val statusInspectorOpened: String,
    val statusInspectorClosed: String,
    val statusReset: String,
    val statusLocaleSwitched: String,
    val secondWindowTitle: String,
    val secondWindowBody: String,
    val secondWindowSync: (count: Int) -> String,
    val secondWindowClose: String,
    val inspectorTitle: String,
    val inspectorSubtitle: String,
    val inspectorMetrics: (count: Int, cues: Int, audioLoaded: Boolean) -> String,
    val inspectorBackHint: String,
    val resetCounter: String,
    val closeInspector: String,
)

object HelloStrings {
    private val zhCn = HelloCopy(
        brandWordmark = "VibeLab Starter",
        tabLabels = mapOf(
            HelloRoute.HELLO to "问候",
            HelloRoute.CRAFT to "规格",
            HelloRoute.WINDOWS to "多窗",
        ),
        headings = mapOf(
            HelloRoute.HELLO to "你好，空间",
            HelloRoute.CRAFT to "干净的白色液态玻璃",
            HelloRoute.WINDOWS to "一个主窗口，多个空间窗口",
        ),
        helloEyebrow = "PICO Spatial Compose · 模板",
        helloTitle = "你好，空间",
        helloBody = "这是 VibeLab Starter：一个可直接 Fork、通过云打包规则的最小高质量空间应用。注视按钮后捏合，或按下手柄扳机即可交互。",
        counterLabel = "本次问候计数",
        counterHint = "每次点击都会在主窗口与第二窗口之间同步。",
        countButton = "打个招呼 +1",
        soundButton = "试听提示音",
        craftTitle = "人因与视觉规格",
        craftBody = "所有可点区域不小于 60 dp，相邻控件间距 16 dp，重置类操作间距 24 dp；正文 17 sp、说明 15 sp。",
        craftNote = "默认使用高不透明度白色液态玻璃；打开「减少透明度」后所有表面切换为纯白实底，并记住选择。",
        reduceTransparency = "减少透明度",
        windowsTitle = "多窗口是空间应用的基本要求",
        windowsBody = "点击下方按钮打开独立的第二窗口，它与主窗口共享同一份状态；也可以打开右侧检视窗体验 Subwindow 生命周期与返回手势。",
        openSecondWindowButton = "打开第二窗口",
        openInspectorButton = "打开右侧检视窗",
        ornamentInspector = "计数详情",
        ornamentLangToggle = "English",
        statusReady = "准备就绪 · Hello Space",
        statusSwitchedTab = { label -> "已切换到「$label」" },
        statusCounted = { count -> "已打招呼 $count 次" },
        statusSound = { count -> "已请求提示音 $count 次" },
        statusSecondOpened = "第二窗口已打开",
        statusSecondClosed = "第二窗口已关闭",
        statusInspectorOpened = "右侧检视窗已打开",
        statusInspectorClosed = "右侧检视窗已关闭",
        statusReset = "计数已归零",
        statusLocaleSwitched = "已切换为简体中文",
        secondWindowTitle = "第二窗口",
        secondWindowBody = "这是与主窗口并列的独立空间窗口，状态实时同步。",
        secondWindowSync = { count -> "主窗口问候计数：$count" },
        secondWindowClose = "关闭第二窗口",
        inspectorTitle = "计数详情",
        inspectorSubtitle = "Subwindow · 与主窗口同步",
        inspectorMetrics = { count, cues, loaded ->
            "问候计数  $count\n试听次数  $cues\n声音文件  ${if (loaded) "已加载" else "未加载"}"
        },
        inspectorBackHint = "重置会清空计数和试听次数；手柄 Y/B 返回会先关闭检视窗。",
        resetCounter = "重置计数",
        closeInspector = "关闭",
    )

    private val enUs = HelloCopy(
        brandWordmark = "VibeLab Starter",
        tabLabels = mapOf(
            HelloRoute.HELLO to "Hello",
            HelloRoute.CRAFT to "Craft",
            HelloRoute.WINDOWS to "Windows",
        ),
        headings = mapOf(
            HelloRoute.HELLO to "Hello Space",
            HelloRoute.CRAFT to "Clean white liquid glass",
            HelloRoute.WINDOWS to "One main window, many spatial windows",
        ),
        helloEyebrow = "PICO Spatial Compose · Starter",
        helloTitle = "Hello Space",
        helloBody = "This is VibeLab Starter: the smallest high-quality spatial app you can fork and take through the Vibe Lab cloud build. Look at a button and pinch, or press the controller trigger.",
        counterLabel = "Greeting count",
        counterHint = "Every tap syncs between the main window and the second window.",
        countButton = "Say hello +1",
        soundButton = "Preview sound",
        craftTitle = "Ergonomics and visual tokens",
        craftBody = "Every interactive target is at least 60 dp, controls are 16 dp apart, and destructive actions are 24 dp away. Body text is 17 sp and captions 15 sp.",
        craftNote = "The default surface is near-opaque white liquid glass. Turn on Reduce transparency to switch every surface to solid white; the choice is remembered.",
        reduceTransparency = "Reduce transparency",
        windowsTitle = "Multiple windows are the baseline",
        windowsBody = "Open the independent second window below; it shares state with the main window. You can also open the right-side inspector to try the Subwindow lifecycle and back gesture.",
        openSecondWindowButton = "Open second window",
        openInspectorButton = "Open right inspector",
        ornamentInspector = "Count details",
        ornamentLangToggle = "中文",
        statusReady = "Ready · Hello Space",
        statusSwitchedTab = { label -> "Switched to $label" },
        statusCounted = { count -> "Greetings: $count" },
        statusSound = { count -> "Sound requests: $count" },
        statusSecondOpened = "Second window opened",
        statusSecondClosed = "Second window closed",
        statusInspectorOpened = "Inspector opened",
        statusInspectorClosed = "Inspector closed",
        statusReset = "Count reset",
        statusLocaleSwitched = "Switched to English",
        secondWindowTitle = "Second window",
        secondWindowBody = "An independent spatial window beside the main one, with live synced state.",
        secondWindowSync = { count -> "Main-window greeting count: $count" },
        secondWindowClose = "Close second window",
        inspectorTitle = "Count details",
        inspectorSubtitle = "Subwindow · synced with the main window",
        inspectorMetrics = { count, cues, loaded ->
            "Greeting count  $count\nSound previews  $cues\nAudio file  ${if (loaded) "Loaded" else "Unavailable"}"
        },
        inspectorBackHint = "Reset clears the count and sound total. Controller Y/B back dismisses the inspector first.",
        resetCounter = "Reset count",
        closeInspector = "Close",
    )

    fun forLocale(locale: HelloLocale): HelloCopy = when (locale) {
        HelloLocale.ZH_CN -> zhCn
        HelloLocale.EN_US -> enUs
    }
}
