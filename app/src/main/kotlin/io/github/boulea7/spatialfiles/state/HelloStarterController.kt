package io.github.boulea7.spatialfiles.state

import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.boulea7.spatialfiles.i18n.HelloLocale
import io.github.boulea7.spatialfiles.i18n.HelloStrings

enum class HelloRoute {
    HELLO,
    CRAFT,
    WINDOWS,
}

/**
 * Shared state holder bridging the PICO Spatial Compose windows and the
 * LaunchActivity OnBackInvokedCallback.
 *
 * Defaults to Simplified Chinese ([HelloLocale.ZH_CN]) with a live English toggle.
 * The same singleton backs the main window, the right Subwindow inspector and the
 * independent second WindowContainer, so the counter stays in sync across windows.
 */
class HelloStarterController {
    var locale by mutableStateOf(HelloLocale.ZH_CN)
        private set

    var activeRoute by mutableStateOf(HelloRoute.HELLO)
        private set

    var greetingCount by mutableIntStateOf(0)
        private set

    var audioCueCount by mutableIntStateOf(0)
        private set

    var inspectorOpen by mutableStateOf(false)
        private set

    /** True while the independent second WindowContainer is hosted. */
    var secondWindowOpen by mutableStateOf(false)
        private set

    private var appearance: SharedPreferences? = null
    var opaqueSurfaces by mutableStateOf(false)
        private set

    var statusText by mutableStateOf(HelloStrings.forLocale(HelloLocale.ZH_CN).statusReady)
        private set

    val copy
        get() = HelloStrings.forLocale(locale)

    fun restoreAppearance(preferences: SharedPreferences) {
        appearance = preferences
        opaqueSurfaces = preferences.getBoolean(KEY_OPAQUE_SURFACES, false)
    }

    fun chooseOpaqueSurfaces(opaque: Boolean) {
        opaqueSurfaces = opaque
        appearance?.edit()?.putBoolean(KEY_OPAQUE_SURFACES, opaque)?.apply()
    }

    fun selectRoute(route: HelloRoute) {
        activeRoute = route
        statusText = copy.statusSwitchedTab(copy.tabLabels[route].orEmpty())
    }

    fun recordGreeting() {
        greetingCount += 1
        statusText = copy.statusCounted(greetingCount)
    }

    fun recordAudioCue() {
        audioCueCount += 1
        statusText = copy.statusSound(audioCueCount)
    }

    fun openInspector() {
        inspectorOpen = true
        statusText = copy.statusInspectorOpened
    }

    fun closeInspector() {
        if (!inspectorOpen) return
        inspectorOpen = false
        statusText = copy.statusInspectorClosed
    }

    fun toggleInspector() {
        if (inspectorOpen) closeInspector() else openInspector()
    }

    fun markSecondWindowOpened() {
        secondWindowOpen = true
        statusText = copy.statusSecondOpened
    }

    fun markSecondWindowClosed() {
        secondWindowOpen = false
        statusText = copy.statusSecondClosed
    }

    fun resetSession() {
        greetingCount = 0
        audioCueCount = 0
        inspectorOpen = false
        statusText = copy.statusReset
    }

    fun toggleLocale() {
        locale = if (locale == HelloLocale.ZH_CN) HelloLocale.EN_US else HelloLocale.ZH_CN
        statusText = copy.statusLocaleSwitched
    }

    /**
     * Handles Android 13+/16 & PICO 6DoF controller Y/B back gesture in the main
     * activity:
     * 1) Dismiss the open Subwindow inspector first
     * 2) Return from a secondary tab to the HELLO tab
     * 3) Return false at root so the system closes the activity cleanly
     *
     * The independent second WindowContainer has its own close button and system
     * window affordance.
     */
    fun handleSpatialBackNavigation(): Boolean {
        if (inspectorOpen) {
            closeInspector()
            return true
        }
        if (activeRoute != HelloRoute.HELLO) {
            selectRoute(HelloRoute.HELLO)
            return true
        }
        return false
    }

    companion object {
        const val PREFS_NAME = "vibelab_starter_appearance"
        private const val KEY_OPAQUE_SURFACES = "opaqueSurfaces"

        val shared: HelloStarterController = HelloStarterController()
    }
}
