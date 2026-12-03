package io.github.boulea7.spatialfiles.screenshot

import android.app.Application
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.github.takahirom.roborazzi.captureRoboImage
import io.github.boulea7.spatialfiles.HelloStatusPill
import io.github.boulea7.spatialfiles.HelloWorkspaceContent
import io.github.boulea7.spatialfiles.InspectorSubwindowContent
import io.github.boulea7.spatialfiles.SecondWindowContent
import io.github.boulea7.spatialfiles.state.HelloRoute
import io.github.boulea7.spatialfiles.state.HelloStarterController
import io.github.boulea7.spatialfiles.screenshot.StoreScreenFixtures.Locale
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.DataInputStream
import java.io.File
import java.io.FileInputStream

/**
 * Renders the template's REAL Compose window content on the JVM (Robolectric
 * NATIVE graphics + Roborazzi) and writes the store screenshots to the
 * directory in the `store.screens.dir` system property (set by the Gradle test
 * tasks):
 *
 *   real-hello-zh.png          main window HELLO tab, Chinese default, greeting
 *                              count 3 with the live status/action pill
 *   real-hello-en.png          same main window in English locale
 *   real-craft-zh.png          CRAFT tab with the Reduce transparency switch on
 *                              (solid white surfaces)
 *   real-windows-zh.png        WINDOWS tab with the second-window state active
 *   real-inspector-zh.png      the right Subwindow inspector content with
 *                              synced metrics
 *   real-second-window-zh.png  the independent 760x560dp second WindowContainer
 *
 * The Spatial SDK panel/scene hosts (`DefaultWindowContainer`,
 * `WindowContainer`, native `TabBar`, `Augment`, `Subwindow`, navigator/haptic/
 * audio CompositionLocals) are intentionally not rendered: the tests target the
 * extracted inner content composables ([HelloWorkspaceContent] +
 * [HelloStatusPill], [InspectorSubwindowContent], [SecondWindowContent]) which
 * are the exact trees inside the Spatial panels. State comes from the template's
 * own [HelloStarterController] public API and every action callback is an empty
 * lambda. Run via `./gradlew :app:recordStoreScreens` to write directly into
 * store/screens/.
 */
@RunWith(RobolectricTestRunner::class)
class StoreScreenScreenshotTest {

    @Test
    @Config(qualifiers = StoreScreenFixtures.MAIN_QUALIFIERS, application = Application::class)
    fun realHelloChinese() {
        val controller = StoreScreenFixtures.mainController(locale = Locale.ZH_CN)
        captureStorePng("real-hello-zh.png") { MainWindowCaptureHost(controller) }
    }

    @Test
    @Config(qualifiers = StoreScreenFixtures.MAIN_QUALIFIERS, application = Application::class)
    fun realHelloEnglish() {
        val controller = StoreScreenFixtures.mainController(locale = Locale.EN_US)
        captureStorePng("real-hello-en.png") { MainWindowCaptureHost(controller) }
    }

    @Test
    @Config(qualifiers = StoreScreenFixtures.MAIN_QUALIFIERS, application = Application::class)
    fun realCraftOpaqueChinese() {
        val controller = StoreScreenFixtures.mainController(
            route = HelloRoute.CRAFT,
            opaqueSurfaces = true,
        )
        captureStorePng("real-craft-zh.png") { MainWindowCaptureHost(controller) }
    }

    @Test
    @Config(qualifiers = StoreScreenFixtures.MAIN_QUALIFIERS, application = Application::class)
    fun realWindowsMultiWindowChinese() {
        val controller = StoreScreenFixtures.mainController(
            route = HelloRoute.WINDOWS,
            secondWindowOpened = true,
        )
        captureStorePng("real-windows-zh.png") { MainWindowCaptureHost(controller) }
    }

    @Test
    @Config(qualifiers = StoreScreenFixtures.INSPECTOR_QUALIFIERS, application = Application::class)
    fun realInspectorChinese() {
        val controller = StoreScreenFixtures.mainController(
            greetings = 3,
            audioCues = 1,
            inspectorOpen = true,
        )
        captureStorePng("real-inspector-zh.png") { InspectorCaptureHost(controller) }
    }

    @Test
    @Config(qualifiers = StoreScreenFixtures.SECOND_WINDOW_QUALIFIERS, application = Application::class)
    fun realSecondWindowChinese() {
        val controller = StoreScreenFixtures.secondWindowController(greetings = 3)
        captureStorePng("real-second-window-zh.png") { SecondWindowCaptureHost(controller) }
    }

    private fun captureStorePng(fileName: String, content: @Composable () -> Unit) {
        val dir = File(System.getProperty("store.screens.dir") ?: "build/store-screens")
        dir.mkdirs()
        val out = File(dir, fileName)
        // roborazzi.test.record=true is set by the Gradle Test tasks; without
        // it Roborazzi defaults to task type None and silently no-ops.
        captureRoboImage(out.absolutePath) { content() }

        assertTrue("screenshot was not written: ${out.absolutePath}", out.exists())
        assertTrue("screenshot too small: ${out.absolutePath} (${out.length()} bytes)", out.length() > 30_000)
        // Read dimensions straight from the PNG IHDR chunk. BitmapFactory.decodeFile
        // trips Robolectric's FileDescriptor interceptor on JDK 21 module access.
        val (width, height) = readPngDimensions(out)
        assertTrue("screenshot has no decodable dimensions: ${out.absolutePath}", width > 0 && height > 0)
        println("STORE_SCREEN $fileName ${width}x${height} ${out.length()}B -> ${out.absolutePath}")
    }

    /** Parses the PNG IHDR width/height (big-endian uint32 at bytes 16..23). */
    private fun readPngDimensions(png: File): Pair<Int, Int> {
        DataInputStream(FileInputStream(png)).use { input ->
            val signature = ByteArray(8)
            input.readFully(signature)
            check(signature.contentEquals(
                byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A),
            )) {
                "not a PNG: ${png.absolutePath}"
            }
            input.readInt() // IHDR chunk length
            val type = ByteArray(4)
            input.readFully(type)
            check(type.contentEquals("IHDR".toByteArray())) { "missing IHDR: ${png.absolutePath}" }
            val width = input.readInt()
            val height = input.readInt()
            return width to height
        }
    }

    /**
     * Host for the 1120x680dp main panel: the extracted glass content fills the
     * window, and the extracted Augment status pill is overlaid in the bottom
     * strip exactly where the native ornament sits in production. The opaque
     * cool backdrop stands in for the Spatial window material background.
     */
    @Composable
    private fun MainWindowCaptureHost(controller: HelloStarterController) {
        val copy = controller.copy
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(CaptureBackdrop),
        ) {
            HelloWorkspaceContent(
                controller = controller,
                copy = copy,
                onGreet = { },
                onPlaySound = { },
                onChooseOpaque = { },
                onOpenSecondWindow = { },
                onOpenInspector = { },
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 14.dp),
            ) {
                HelloStatusPill(
                    statusText = controller.statusText,
                    inspectorLabel = copy.ornamentInspector,
                    localeToggleLabel = copy.ornamentLangToggle,
                    opaque = controller.opaqueSurfaces,
                    onToggleInspector = { },
                    onToggleLocale = { },
                )
            }
        }
    }

    /** Host for the 360dp-wide right Subwindow inspector content. */
    @Composable
    private fun InspectorCaptureHost(controller: HelloStarterController) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(CaptureBackdrop),
            contentAlignment = Alignment.Center,
        ) {
            InspectorSubwindowContent(
                copy = controller.copy,
                opaqueSurfaces = false,
                count = controller.greetingCount,
                audioCueCount = controller.audioCueCount,
                // The production player preloads bundled assets/audio/spatial_commit_cue.wav
                // on device; the JVM render targets the content composable with the
                // same loaded-state sample value.
                audioResourceLoaded = true,
                onReset = { },
                onDismissRequest = { },
            )
        }
    }

    /** Host for the independent 760x560dp second WindowContainer content. */
    @Composable
    private fun SecondWindowCaptureHost(controller: HelloStarterController) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(CaptureBackdrop),
        ) {
            SecondWindowContent(
                controller = controller,
                onClose = { },
            )
        }
    }

    private companion object {
        // Cool near-white window-material backdrop matching make_poster's light
        // gradient family so the white liquid-glass panels read on the JVM render.
        val CaptureBackdrop = Color(0xFFE9F0FF)
    }
}
