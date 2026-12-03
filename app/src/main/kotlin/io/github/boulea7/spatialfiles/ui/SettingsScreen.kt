package io.github.boulea7.spatialfiles.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.pico.spatial.ui.design.Icon
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.design.icons.PicoIcons
import com.pico.spatial.ui.design.icons.outlined.*
import com.pico.spatial.ui.foundation.hover.spatialHoverEffect
import io.github.boulea7.spatialfiles.core.model.AppLocale
import io.github.boulea7.spatialfiles.core.model.FontScale
import io.github.boulea7.spatialfiles.i18n.FilesI18n
import io.github.boulea7.spatialfiles.icons.FilesIcons
import io.github.boulea7.spatialfiles.state.FileCabinetController
import io.github.boulea7.spatialfiles.state.FilesActions
import io.github.boulea7.spatialfiles.tokens.SpatialTokens
import io.github.boulea7.spatialfiles.tokens.spatialGlassSurface

/**
 * W1 内设置路由（SPEC §9 / §7 settings.json）：语言即时切换、降低透明度实底、
 * 三档字号（LocalDensity.fontScale）、减弱动效、触觉 / 音效开关，以及关于与
 * 隐私说明（可打开完整隐私弹窗，正文与 docs/PRIVACY.md 一致）。所有项即时生效并经
 * SettingsStore 原子持久化（Application 接线）。
 *
 * @param initialScroll 截图专用初始滚动偏移（dp 像素由 ScrollState 按 px 处理）；生产为 0。
 */
@Composable
internal fun SettingsScreen(
    controller: FileCabinetController,
    actions: FilesActions,
    initialScroll: Int = 0,
) {
    val copy = controller.copy
    var showPrivacy by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState(initial = initialScroll)),
        verticalArrangement = Arrangement.spacedBy(SpatialTokens.GapMin),
    ) {
        SubRouteHeader(
            title = copy.settingsTitle,
            subtitle = FilesI18nFormat(copy.settingsVersionPattern, FilesI18n.APP_VERSION),
            backLabel = copy.backToCabinet,
            onBack = {
                actions.close()
                controller.backToBrowse()
            },
        )

        SettingsSection(copy.settingsSectionGeneral, opaque = controller.opaqueSurfaces) {
            SettingLabel(copy.settingsLanguage)
            FilesSegmented(
                options = listOf(AppLocale.ZH_CN, AppLocale.EN),
                selected = controller.locale,
                label = { locale ->
                    when (locale) {
                        AppLocale.ZH_CN -> copy.settingsLanguageZh
                        AppLocale.EN -> copy.settingsLanguageEn
                    }
                },
                onSelect = { locale ->
                    actions.select()
                    controller.setLocale(locale)
                },
            )
        }

        SettingsSection(copy.settingsSectionDisplay, opaque = controller.opaqueSurfaces) {
            FilesSwitchRow(
                title = copy.settingsReduceTransparency,
                description = copy.settingsReduceTransparencyDesc,
                checked = controller.settings.reduceTransparency,
                onCheckedChange = { enabled ->
                    actions.select()
                    controller.setReduceTransparency(enabled)
                },
                icon = FilesIcons.Contrast,
            )
            SettingLabel(copy.settingsFontSize)
            FilesSegmented(
                options = listOf(FontScale.STANDARD, FontScale.LARGE, FontScale.XLARGE),
                selected = controller.settings.fontScale,
                label = { scale ->
                    when (scale) {
                        FontScale.STANDARD -> copy.settingsFontStandard
                        FontScale.LARGE -> copy.settingsFontLarge
                        FontScale.XLARGE -> copy.settingsFontXLarge
                    }
                },
                onSelect = { scale ->
                    actions.select()
                    controller.setFontScale(scale)
                },
            )
            FilesSwitchRow(
                title = copy.settingsReduceMotion,
                description = copy.settingsReduceMotionDesc,
                checked = controller.settings.reduceMotion,
                onCheckedChange = { enabled ->
                    actions.select()
                    controller.setReduceMotion(enabled)
                },
                icon = FilesIcons.ReduceMotion,
            )
        }

        SettingsSection(copy.settingsSectionFeedback, opaque = controller.opaqueSurfaces) {
            FilesSwitchRow(
                title = copy.settingsHaptics,
                description = copy.settingsHapticsDesc,
                checked = controller.settings.hapticsEnabled,
                onCheckedChange = { enabled ->
                    actions.select()
                    controller.setHapticsEnabled(enabled)
                },
                icon = FilesIcons.Haptic,
            )
            FilesSwitchRow(
                title = copy.settingsAudio,
                description = copy.settingsAudioDesc,
                checked = controller.settings.audioEnabled,
                onCheckedChange = { enabled ->
                    actions.select()
                    controller.setAudioEnabled(enabled)
                },
                icon = FilesIcons.Sound,
            )
        }

        SettingsSection(copy.settingsSectionAbout, opaque = controller.opaqueSurfaces) {
            AboutCard(
                title = copy.settingsLicense,
                body = copy.settingsCreditsBody,
                opaque = controller.opaqueSurfaces,
            )
            PrivacyCard(
                title = copy.settingsPrivacy,
                body = copy.settingsPrivacyBody,
                hint = copy.privacyCardHint,
                opaque = controller.opaqueSurfaces,
                onClick = {
                    actions.select()
                    showPrivacy = true
                },
            )
        }
    }

    if (showPrivacy) {
        ModalGlassDialog(
            title = copy.privacyDialogTitle,
            onDismiss = { showPrivacy = false },
            content = {
                Text(
                    text = copy.privacyDialogBody,
                    fontSize = SpatialTokens.BodySmSize,
                    fontWeight = SpatialTokens.RegularWeight,
                    color = SpatialTokens.TextPrimary,
                )
            },
            actions = {
                FilesButton(copy.done, { showPrivacy = false }, tone = FilesTone.PRIMARY)
            },
        )
    }
}

@Composable
private fun SettingsSection(title: String, opaque: Boolean, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(SpatialTokens.Space3)) {
        Text(
            text = title,
            modifier = Modifier.padding(horizontal = SpatialTokens.Space4),
            fontSize = SpatialTokens.TitleSmSize,
            fontWeight = SpatialTokens.StrongWeight,
            color = SpatialTokens.TextSecondary,
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .spatialGlassSurface(
                    shape = RoundedCornerShape(SpatialTokens.RadiusWindow),
                    fill = SpatialTokens.GlassWindow,
                    opaque = opaque,
                )
                .padding(SpatialTokens.SectionGap),
            verticalArrangement = Arrangement.spacedBy(SpatialTokens.GapMin),
        ) {
            content()
        }
    }
}

@Composable
private fun SettingLabel(text: String) {
    Text(
        text = text,
        fontSize = SpatialTokens.BodySize,
        fontWeight = SpatialTokens.StrongWeight,
        color = SpatialTokens.TextPrimary,
    )
}

@Composable
private fun AboutCard(title: String, body: String, opaque: Boolean) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .spatialGlassSurface(
                shape = RoundedCornerShape(SpatialTokens.RadiusPanel),
                fill = SpatialTokens.GlassCard,
                opaque = opaque,
            )
            .padding(SpatialTokens.CardPadding),
        verticalArrangement = Arrangement.spacedBy(SpatialTokens.Space2),
    ) {
        Text(title, fontSize = SpatialTokens.BodySize, fontWeight = SpatialTokens.StrongWeight, color = SpatialTokens.TextPrimary)
        Text(body, fontSize = SpatialTokens.BodySmSize, fontWeight = SpatialTokens.RegularWeight, color = SpatialTokens.TextSecondary)
    }
}

/** 隐私说明卡片：可点打开完整隐私弹窗（评审 docs/PRIVACY 入口要求）。 */
@Composable
private fun PrivacyCard(
    title: String,
    body: String,
    hint: String,
    opaque: Boolean,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .spatialGlassSurface(
                shape = RoundedCornerShape(SpatialTokens.RadiusPanel),
                fill = SpatialTokens.GlassCard,
                opaque = opaque,
            )
            .spatialHoverEffect()
            .clickable(role = Role.Button, onClickLabel = title, onClick = onClick)
            .padding(SpatialTokens.CardPadding),
        verticalArrangement = Arrangement.spacedBy(SpatialTokens.Space2),
    ) {
        Text(title, fontSize = SpatialTokens.BodySize, fontWeight = SpatialTokens.StrongWeight, color = SpatialTokens.TextPrimary)
        Text(body, fontSize = SpatialTokens.BodySmSize, fontWeight = SpatialTokens.RegularWeight, color = SpatialTokens.TextSecondary)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SpatialTokens.Space2),
        ) {
            Text(
                hint,
                fontSize = SpatialTokens.CaptionSize,
                fontWeight = SpatialTokens.StrongWeight,
                color = SpatialTokens.AccentSurface,
            )
            Icon(
                FilesIcons.ChevronRight,
                contentDescription = null,
                tint = SpatialTokens.AccentSurface,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
