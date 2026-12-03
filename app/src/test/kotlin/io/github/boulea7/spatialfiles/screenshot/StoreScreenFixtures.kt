package io.github.boulea7.spatialfiles.screenshot

import io.github.boulea7.spatialfiles.state.HelloRoute
import io.github.boulea7.spatialfiles.state.HelloStarterController

/**
 * Sample-state builders for the JVM store screenshots of the Hello Space
 * template.
 *
 * Every screen is driven through the template's own [HelloStarterController]
 * public API — the same singleton the production main window, second window and
 * inspector share. The controller is never bootstrapped with an Android
 * Context / SharedPreferences, so appearance persistence is a safe no-op while
 * the in-memory locale, route, counters and surface state are the real ones.
 * UI action callbacks in the test hosts are empty lambdas; the fixtures only
 * arrange the state the store frames need to show.
 */
object StoreScreenFixtures {

    enum class Locale { ZH_CN, EN_US }

    /**
     * Main-window controller with a lively sample session: default Simplified
     * Chinese (or the live English toggle), the requested route, a few greeting
     * and sound counts so the big counter and the status pill show real state.
     */
    fun mainController(
        locale: Locale = Locale.ZH_CN,
        route: HelloRoute = HelloRoute.HELLO,
        greetings: Int = 3,
        audioCues: Int = 1,
        opaqueSurfaces: Boolean = false,
        secondWindowOpened: Boolean = false,
        inspectorOpen: Boolean = false,
    ): HelloStarterController {
        val controller = HelloStarterController()
        if (locale == Locale.EN_US) controller.toggleLocale()
        controller.selectRoute(route)
        // Sound counts first so the status line left by the greeting taps matches
        // the big counter shown on the HELLO hero frame ("已打招呼 N 次").
        repeat(audioCues) { controller.recordAudioCue() }
        repeat(greetings) { controller.recordGreeting() }
        // chooseOpaqueSurfaces only persists when restoreAppearance() attached
        // SharedPreferences; on the bare JVM controller the preference write is
        // a no-op and the in-memory switch state is still applied.
        if (opaqueSurfaces) controller.chooseOpaqueSurfaces(true)
        if (secondWindowOpened) controller.markSecondWindowOpened()
        if (inspectorOpen) controller.openInspector()
        return controller
    }

    /** Second independent window: it renders the same synced greeting count. */
    fun secondWindowController(greetings: Int = 3): HelloStarterController =
        mainController(greetings = greetings)

    // Panel default sizes from AndroidManifest metadata / Main.kt window
    // containers, at xhdpi (density 2.0 -> e.g. 1120x680dp renders 2240x1360 px).
    const val MAIN_QUALIFIERS = "w1120dp-h680dp-xhdpi"
    const val SECOND_WINDOW_QUALIFIERS = "w760dp-h560dp-xhdpi"
    const val INSPECTOR_QUALIFIERS = "w440dp-h760dp-xhdpi"
}
