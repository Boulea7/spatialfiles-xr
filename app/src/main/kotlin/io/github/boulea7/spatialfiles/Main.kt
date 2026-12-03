package io.github.boulea7.spatialfiles

import android.os.Bundle
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.github.boulea7.spatialfiles.i18n.HelloCopy
import io.github.boulea7.spatialfiles.spatial.ZeroHoverBuzzHapticConfiguration
import io.github.boulea7.spatialfiles.spatial.rememberSpatialAudioCuePlayer
import io.github.boulea7.spatialfiles.spatial.rememberSpatialHapticFeedback
import io.github.boulea7.spatialfiles.state.HelloRoute
import io.github.boulea7.spatialfiles.state.HelloStarterController
import io.github.boulea7.spatialfiles.tokens.SpatialTokens
import io.github.boulea7.spatialfiles.tokens.spatialGlassSurface
import io.github.boulea7.spatialfiles.tokens.spatialHitTarget
import com.pico.spatial.ui.design.Button
import com.pico.spatial.ui.design.ButtonDefaults
import com.pico.spatial.ui.design.Icon
import com.pico.spatial.ui.design.LocalContentColor
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Switch
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.design.icons.PicoIcons
import com.pico.spatial.ui.design.icons.filled.Cube
import com.pico.spatial.ui.design.icons.filled.Gear
import com.pico.spatial.ui.design.icons.filled.Grid
import com.pico.spatial.ui.design.windows.Subwindow
import com.pico.spatial.ui.design.windows.SubwindowPlacement
import com.pico.spatial.ui.design.windows.TabBar
import com.pico.spatial.ui.foundation.dsl.DefaultWindowContainer
import com.pico.spatial.ui.foundation.dsl.Form
import com.pico.spatial.ui.foundation.dsl.SpatialAppScope
import com.pico.spatial.ui.foundation.dsl.WindowContainer
import com.pico.spatial.ui.foundation.dsl.WindowContainerSize
import com.pico.spatial.ui.foundation.dsl.WorldScale
import com.pico.spatial.ui.foundation.geometry.DpOffset3D
import com.pico.spatial.ui.foundation.geometry.NormalizedPoint3D
import com.pico.spatial.ui.foundation.window.Augment
import com.pico.spatial.ui.foundation.window.AugmentContentAlignment
import com.pico.spatial.ui.platform.LocalControllerHapticConfiguration
import com.pico.spatial.ui.platform.ViewPoint
import com.pico.spatial.ui.platform.containers.LocalSpatialNavigator
import com.pico.spatial.ui.platform.resize.ContainerResizeType

/** Stable container id for the independent second planar window (multi-window demo). */
const val SECOND_WINDOW_ID = "HelloSpaceCompanion"

fun mainApp(scope: SpatialAppScope) =
    with(scope) {
        DefaultWindowContainer {
            PicoTheme {
                CompositionLocalProvider(
                    LocalControllerHapticConfiguration provides ZeroHoverBuzzHapticConfiguration,
                ) {
                    HelloWorkspaceRoot(controller = HelloStarterController.shared)
                }
            }
        }

        // Independent second WindowContainer: a real sibling spatial window that the
        // main screen opens through LocalSpatialNavigator.openWindowContainer(...).
        // It shares the singleton controller, so the greeting count stays in sync.
        WindowContainer(
            id = SECOND_WINDOW_ID,
            resizeType = ContainerResizeType.Automatic,
            defaultSize = WindowContainerSize(width = 760.dp, height = 560.dp, depth = 0.dp),
            form = Form.Planar,
            worldScale = WorldScale.Dynamic,
            enableMaterialBackground = true,
        ) {
            PicoTheme {
                // Read the Spatial navigator in the same WindowContainer composition
                // scope as before; the extracted content composable stays free of
                // Spatial-only CompositionLocals so it can be rendered on the JVM.
                val navigator = LocalSpatialNavigator.current
                SecondWindowContent(
                    controller = HelloStarterController.shared,
                    onClose = {
                        runCatching {
                            navigator.closeWindowContainer(SECOND_WINDOW_ID, SECOND_WINDOW_ID)
                        }
                        HelloStarterController.shared.markSecondWindowClosed()
                    },
                )
            }
        }
    }

@Composable
private fun HelloWorkspaceRoot(
    controller: HelloStarterController,
) {
    val copy = controller.copy
    val haptic = rememberSpatialHapticFeedback()
    val audioCue = rememberSpatialAudioCuePlayer()
    val navigator = LocalSpatialNavigator.current

    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val followPoints = remember(isRtl) {
        setOf(ViewPoint.Front, if (isRtl) ViewPoint.Right else ViewPoint.Left)
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // 1. Primary clean white liquid-glass content surface. The exact panel
        // content tree is extracted into [HelloWorkspaceContent] so the JVM
        // screenshot tests render the real UI without the Spatial window hosts.
        HelloWorkspaceContent(
            controller = controller,
            copy = copy,
            onGreet = {
                haptic.commitPinch()
                audioCue.playCommitCue()
                controller.recordGreeting()
            },
            onPlaySound = {
                haptic.confirmSelection()
                audioCue.playCommitCue()
                controller.recordAudioCue()
            },
            onChooseOpaque = controller::chooseOpaqueSurfaces,
            onOpenSecondWindow = {
                haptic.confirmSelection()
                audioCue.playSelectionCue()
                controller.markSecondWindowOpened()
                runCatching {
                    navigator.openWindowContainer(
                        SECOND_WINDOW_ID,
                        SECOND_WINDOW_ID,
                        Bundle(),
                    )
                }
            },
            onOpenInspector = {
                haptic.confirmSelection()
                audioCue.playClickCue()
                controller.openInspector()
            },
        )

        // 2. Native PICO Spatial Compose leading vertical TabBar.
        TabBar(followViewpoints = followPoints) {
            item(
                selected = controller.activeRoute == HelloRoute.HELLO,
                onClick = {
                    haptic.confirmSelection()
                    audioCue.playSelectionCue()
                    controller.selectRoute(HelloRoute.HELLO)
                },
                mainContent = {
                    Icon(
                        imageVector = PicoIcons.Filled.Grid,
                        contentDescription = copy.tabLabels[HelloRoute.HELLO].orEmpty(),
                        tint = LocalContentColor.current,
                    )
                },
                supportContent = {
                    Text(text = copy.tabLabels[HelloRoute.HELLO].orEmpty())
                },
            )
            item(
                selected = controller.activeRoute == HelloRoute.CRAFT,
                onClick = {
                    haptic.confirmSelection()
                    audioCue.playSelectionCue()
                    controller.selectRoute(HelloRoute.CRAFT)
                },
                mainContent = {
                    Icon(
                        imageVector = PicoIcons.Filled.Gear,
                        contentDescription = copy.tabLabels[HelloRoute.CRAFT].orEmpty(),
                        tint = LocalContentColor.current,
                    )
                },
                supportContent = {
                    Text(text = copy.tabLabels[HelloRoute.CRAFT].orEmpty())
                },
            )
            item(
                selected = controller.activeRoute == HelloRoute.WINDOWS,
                onClick = {
                    haptic.confirmSelection()
                    audioCue.playSelectionCue()
                    controller.selectRoute(HelloRoute.WINDOWS)
                },
                mainContent = {
                    Icon(
                        imageVector = PicoIcons.Filled.Cube,
                        contentDescription = copy.tabLabels[HelloRoute.WINDOWS].orEmpty(),
                        tint = LocalContentColor.current,
                    )
                },
                supportContent = {
                    Text(text = copy.tabLabels[HelloRoute.WINDOWS].orEmpty())
                },
            )
        }

        // 3. Native PICO 6.3.4 bottom Augment pill ornament.
        Augment(
            anchor = NormalizedPoint3D.Bottom,
            alignment = AugmentContentAlignment.TopCenter,
            offset = DpOffset3D(x = 0.dp, y = (-24).dp, z = 24.dp),
            followViewpoints = followPoints,
            cornerRadius = SpatialTokens.RadiusPill,
            enableMaterialBackground = !controller.opaqueSurfaces,
        ) {
            // The exact ornament content tree is extracted as [HelloStatusPill]
            // so the JVM screenshot tests can render the real action bar without
            // the Spatial-only Augment host and haptic/audio CompositionLocals.
            HelloStatusPill(
                statusText = controller.statusText,
                inspectorLabel = copy.ornamentInspector,
                localeToggleLabel = copy.ornamentLangToggle,
                opaque = controller.opaqueSurfaces,
                onToggleInspector = {
                    haptic.confirmSelection()
                    audioCue.playClickCue()
                    controller.toggleInspector()
                },
                onToggleLocale = {
                    haptic.confirmSelection()
                    audioCue.playSelectionCue()
                    controller.toggleLocale()
                },
            )
        }

        // 4. Native PICO 6.3.4 right Subwindow inspector (lifecycle + back dismiss).
        if (controller.inspectorOpen) {
            Subwindow(
                followViewpoints = followPoints,
                placement = SubwindowPlacement.Right,
                focusable = true,
            ) {
                InspectorSubwindowContent(
                    copy = copy,
                    opaqueSurfaces = controller.opaqueSurfaces,
                    count = controller.greetingCount,
                    audioCueCount = controller.audioCueCount,
                    audioResourceLoaded = audioCue.isAudioResourceLoaded,
                    onReset = {
                        haptic.destructiveConfirm()
                        audioCue.playCloseCue()
                        controller.resetSession()
                    },
                    onDismissRequest = {
                        haptic.confirmSelection()
                        audioCue.playCloseCue()
                        controller.closeInspector()
                    },
                )
            }
        }
    }
}

/**
 * Exact content tree of the main `MainPlanarWindow` panel: the brand header,
 * the route heading and the animated HELLO / CRAFT / WINDOWS cards inside the
 * white liquid-glass surface.
 *
 * Extracted from [HelloWorkspaceRoot] so the Roborazzi/Robolectric JVM screenshot
 * tests render the real UI (same cards, tokens and copy) without the Spatial-only
 * `DefaultWindowContainer` / `TabBar` hosts and the haptic/audio/navigator
 * CompositionLocals, which do not exist on the JVM. Production behavior is
 * unchanged: [HelloWorkspaceRoot] wires the same callbacks to the same lambdas.
 */
@Composable
internal fun HelloWorkspaceContent(
    controller: HelloStarterController,
    copy: HelloCopy,
    onGreet: () -> Unit,
    onPlaySound: () -> Unit,
    onChooseOpaque: (Boolean) -> Unit,
    onOpenSecondWindow: () -> Unit,
    onOpenInspector: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(SpatialTokens.WindowPadding)
            .spatialGlassSurface(
                shape = RoundedCornerShape(SpatialTokens.RadiusWindow),
                fill = SpatialTokens.GlassWindow,
                opaque = controller.opaqueSurfaces,
            )
            .padding(SpatialTokens.WindowPadding),
        verticalArrangement = Arrangement.spacedBy(SpatialTokens.SectionGap),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = PicoIcons.Filled.Cube,
                    contentDescription = null,
                    tint = SpatialTokens.AccentSurface,
                    modifier = Modifier.size(28.dp),
                )
                Text(
                    text = copy.brandWordmark,
                    fontSize = SpatialTokens.MetaSize,
                    fontWeight = SpatialTokens.StrongWeight,
                    color = SpatialTokens.TextMuted,
                )
            }
            Text(
                text = copy.headings[controller.activeRoute].orEmpty(),
                fontSize = SpatialTokens.DisplaySize,
                fontWeight = SpatialTokens.StrongWeight,
                color = SpatialTokens.TextPrimary,
            )
        }

        AnimatedContent(
            targetState = controller.activeRoute,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            transitionSpec = {
                fadeIn(SpatialTokens.contentSpring()) togetherWith
                    fadeOut(SpatialTokens.contentSpring())
            },
            label = "helloRouteTransition",
        ) { route ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(SpatialTokens.GapMin),
            ) {
                when (route) {
                    HelloRoute.HELLO -> HelloGreetingCard(
                        copy = copy,
                        count = controller.greetingCount,
                        onGreet = onGreet,
                        onPlaySound = onPlaySound,
                    )

                    HelloRoute.CRAFT -> CraftCard(
                        copy = copy,
                        opaqueSurfaces = controller.opaqueSurfaces,
                        onChooseOpaque = onChooseOpaque,
                    )

                    HelloRoute.WINDOWS -> WindowsCard(
                        copy = copy,
                        onOpenSecondWindow = onOpenSecondWindow,
                        onOpenInspector = onOpenInspector,
                    )
                }
            }
        }
    }
}

/**
 * Exact content tree of the native PICO bottom [Augment] ornament: the live
 * status line plus the inspector and locale toggle actions. Extracted for the
 * JVM screenshot pipeline; [HelloWorkspaceRoot] hosts it inside the real
 * [Augment] with the same callbacks.
 */
@Composable
internal fun HelloStatusPill(
    statusText: String,
    inspectorLabel: String,
    localeToggleLabel: String,
    opaque: Boolean,
    onToggleInspector: () -> Unit,
    onToggleLocale: () -> Unit,
) {
    Row(
        modifier = Modifier
            .spatialGlassSurface(
                shape = RoundedCornerShape(SpatialTokens.RadiusPill),
                fill = SpatialTokens.GlassPill,
                opaque = opaque,
            )
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SpatialTokens.GapMin),
    ) {
        Text(
            text = statusText,
            fontSize = SpatialTokens.MetaSize,
            fontWeight = SpatialTokens.BodyWeight,
            color = SpatialTokens.TextSecondary,
        )
        Button(
            onClick = onToggleInspector,
            modifier = Modifier.spatialHitTarget(),
            colors = ButtonDefaults.buttonColors(
                containerColor = SpatialTokens.GlassSurface,
                contentColor = SpatialTokens.TextPrimary,
            ),
        ) {
            Text(
                text = inspectorLabel,
                fontSize = SpatialTokens.MetaSize,
                fontWeight = SpatialTokens.StrongWeight,
            )
        }
        Button(
            onClick = onToggleLocale,
            modifier = Modifier.spatialHitTarget(),
            colors = ButtonDefaults.buttonColors(
                containerColor = SpatialTokens.AccentSurface,
                contentColor = SpatialTokens.AccentInk,
            ),
        ) {
            Text(
                text = localeToggleLabel,
                fontSize = SpatialTokens.MetaSize,
                fontWeight = SpatialTokens.StrongWeight,
            )
        }
    }
}

@Composable
private fun HelloGreetingCard(
    copy: HelloCopy,
    count: Int,
    onGreet: () -> Unit,
    onPlaySound: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = SpatialTokens.CardPadding),
        verticalArrangement = Arrangement.spacedBy(SpatialTokens.GapMin),
    ) {
        Text(
            text = copy.helloBody,
            fontSize = SpatialTokens.BodySize,
            fontWeight = SpatialTokens.BodyWeight,
            color = SpatialTokens.TextSecondary,
        )
        Text(
            text = copy.counterLabel,
            fontSize = SpatialTokens.TitleSize,
            fontWeight = SpatialTokens.StrongWeight,
            color = SpatialTokens.TextPrimary,
        )
        Text(
            text = count.toString(),
            fontSize = 64.sp,
            fontWeight = SpatialTokens.BodyWeight,
            color = SpatialTokens.AccentSurface,
        )
        Text(
            text = copy.counterHint,
            fontSize = SpatialTokens.MetaSize,
            fontWeight = SpatialTokens.BodyWeight,
            color = SpatialTokens.TextMuted,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(SpatialTokens.GapMin)) {
            Button(
                onClick = onGreet,
                modifier = Modifier.spatialHitTarget(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = SpatialTokens.AccentSurface,
                    contentColor = SpatialTokens.AccentInk,
                ),
            ) {
                Text(
                    text = copy.countButton,
                    fontSize = SpatialTokens.BodySize,
                    fontWeight = SpatialTokens.StrongWeight,
                )
            }
            Button(
                onClick = onPlaySound,
                modifier = Modifier.spatialHitTarget(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = SpatialTokens.GlassSurface,
                    contentColor = SpatialTokens.TextPrimary,
                ),
            ) {
                Text(
                    text = copy.soundButton,
                    fontSize = SpatialTokens.BodySize,
                    fontWeight = SpatialTokens.BodyWeight,
                )
            }
        }
    }
}

@Composable
private fun CraftCard(
    copy: HelloCopy,
    opaqueSurfaces: Boolean,
    onChooseOpaque: (Boolean) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = SpatialTokens.CardPadding),
        verticalArrangement = Arrangement.spacedBy(SpatialTokens.GapMin),
    ) {
        Text(
            text = copy.craftTitle,
            fontSize = SpatialTokens.TitleSize,
            fontWeight = SpatialTokens.StrongWeight,
            color = SpatialTokens.TextPrimary,
        )
        Text(
            text = copy.craftBody,
            fontSize = SpatialTokens.BodySize,
            fontWeight = SpatialTokens.BodyWeight,
            color = SpatialTokens.TextSecondary,
        )
        Text(
            text = copy.craftNote,
            fontSize = SpatialTokens.MetaSize,
            fontWeight = SpatialTokens.BodyWeight,
            color = SpatialTokens.TextMuted,
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(copy.reduceTransparency, fontSize = SpatialTokens.BodySize, color = SpatialTokens.TextPrimary)
            Switch(
                checked = opaqueSurfaces,
                onCheckedChange = onChooseOpaque,
                modifier = Modifier.spatialHitTarget().semantics { contentDescription = copy.reduceTransparency },
            )
        }
    }
}

@Composable
private fun WindowsCard(
    copy: HelloCopy,
    onOpenSecondWindow: () -> Unit,
    onOpenInspector: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = SpatialTokens.CardPadding),
        verticalArrangement = Arrangement.spacedBy(SpatialTokens.GapMin),
    ) {
        Text(
            text = copy.windowsTitle,
            fontSize = SpatialTokens.TitleSize,
            fontWeight = SpatialTokens.StrongWeight,
            color = SpatialTokens.TextPrimary,
        )
        Text(
            text = copy.windowsBody,
            fontSize = SpatialTokens.BodySize,
            fontWeight = SpatialTokens.BodyWeight,
            color = SpatialTokens.TextSecondary,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(SpatialTokens.GapMin)) {
            Button(
                onClick = onOpenSecondWindow,
                modifier = Modifier.spatialHitTarget(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = SpatialTokens.AccentSurface,
                    contentColor = SpatialTokens.AccentInk,
                ),
            ) {
                Text(
                    text = copy.openSecondWindowButton,
                    fontSize = SpatialTokens.BodySize,
                    fontWeight = SpatialTokens.StrongWeight,
                )
            }
            Button(
                onClick = onOpenInspector,
                modifier = Modifier.spatialHitTarget(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = SpatialTokens.GlassSurface,
                    contentColor = SpatialTokens.TextPrimary,
                ),
            ) {
                Text(
                    text = copy.openInspectorButton,
                    fontSize = SpatialTokens.BodySize,
                    fontWeight = SpatialTokens.BodyWeight,
                )
            }
        }
    }
}

@Composable
internal fun SecondWindowContent(
    controller: HelloStarterController,
    onClose: () -> Unit,
) {
    val copy = controller.copy
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(SpatialTokens.WindowPadding)
            .spatialGlassSurface(
                shape = RoundedCornerShape(SpatialTokens.RadiusWindow),
                fill = SpatialTokens.GlassWindow,
                opaque = controller.opaqueSurfaces,
            )
            .padding(SpatialTokens.CardPadding),
        verticalArrangement = Arrangement.spacedBy(SpatialTokens.GapMin),
    ) {
        Text(
            text = copy.secondWindowTitle,
            fontSize = SpatialTokens.TitleSize,
            fontWeight = SpatialTokens.StrongWeight,
            color = SpatialTokens.TextPrimary,
        )
        Text(
            text = copy.secondWindowBody,
            fontSize = SpatialTokens.BodySize,
            fontWeight = SpatialTokens.BodyWeight,
            color = SpatialTokens.TextSecondary,
        )
        Text(
            text = copy.secondWindowSync(controller.greetingCount),
            fontSize = 40.sp,
            fontWeight = SpatialTokens.StrongWeight,
            color = SpatialTokens.AccentSurface,
        )
        Button(
            onClick = onClose,
            modifier = Modifier.spatialHitTarget(),
            colors = ButtonDefaults.buttonColors(
                containerColor = SpatialTokens.AccentSurface,
                contentColor = SpatialTokens.AccentInk,
            ),
        ) {
            Text(
                text = copy.secondWindowClose,
                fontSize = SpatialTokens.BodySize,
                fontWeight = SpatialTokens.StrongWeight,
            )
        }
    }
}

@Composable
internal fun InspectorSubwindowContent(
    copy: HelloCopy,
    opaqueSurfaces: Boolean,
    count: Int,
    audioCueCount: Int,
    audioResourceLoaded: Boolean,
    onReset: () -> Unit,
    onDismissRequest: () -> Unit,
) {
    Column(
        modifier = Modifier
            .width(SpatialTokens.SubwindowWidth)
            .spatialGlassSurface(
                shape = RoundedCornerShape(SpatialTokens.RadiusWindow),
                fill = SpatialTokens.GlassElevated,
                opaque = opaqueSurfaces,
            )
            .padding(SpatialTokens.WindowPadding),
        verticalArrangement = Arrangement.spacedBy(SpatialTokens.GapMin),
    ) {
        Text(
            text = copy.inspectorTitle,
            fontSize = SpatialTokens.TitleSize,
            fontWeight = SpatialTokens.StrongWeight,
            color = SpatialTokens.TextPrimary,
        )
        Text(
            text = copy.inspectorSubtitle,
            fontSize = SpatialTokens.MetaSize,
            fontWeight = SpatialTokens.BodyWeight,
            color = SpatialTokens.TextSecondary,
        )
        Text(
            text = copy.inspectorMetrics(count, audioCueCount, audioResourceLoaded),
            fontSize = SpatialTokens.BodySize,
            fontWeight = SpatialTokens.BodyWeight,
            color = SpatialTokens.TextPrimary,
        )
        Text(
            text = copy.inspectorBackHint,
            fontSize = SpatialTokens.MetaSize,
            fontWeight = SpatialTokens.BodyWeight,
            color = SpatialTokens.TextMuted,
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(SpatialTokens.DestructiveGap),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Button(
                onClick = onReset,
                modifier = Modifier.spatialHitTarget(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = SpatialTokens.DangerSurface,
                    contentColor = SpatialTokens.DangerInk,
                ),
            ) {
                Text(
                    text = copy.resetCounter,
                    fontSize = SpatialTokens.MetaSize,
                    fontWeight = SpatialTokens.StrongWeight,
                )
            }
            Button(
                onClick = onDismissRequest,
                modifier = Modifier.spatialHitTarget(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = SpatialTokens.AccentSurface,
                    contentColor = SpatialTokens.AccentInk,
                ),
            ) {
                Text(
                    text = copy.closeInspector,
                    fontSize = SpatialTokens.MetaSize,
                    fontWeight = SpatialTokens.StrongWeight,
                )
            }
        }
    }
}
