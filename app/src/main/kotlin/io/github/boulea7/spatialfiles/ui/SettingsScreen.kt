package io.github.boulea7.spatialfiles.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.pico.spatial.ui.design.Text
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
 * 隐私 / 素材说明。所有项即时生效并经 SettingsStore 原子持久化（Application 接线）。
 */
@Composable
internal fun SettingsScreen(controller: FileCabinetController, actions: FilesActions) {
    val copy = controller.copy
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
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

        SettingsSection(copy.settingsSectionGeneral) {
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

        SettingsSection(copy.settingsSectionDisplay) {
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

        SettingsSection(copy.settingsSectionFeedback) {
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

        SettingsSection(copy.settingsSectionAbout) {
            AboutCard(
                title = copy.settingsLicense,
                body = copy.settingsPrivacyBody,
            )
            AboutCard(
                title = copy.settingsCredits,
                body = copy.settingsCreditsBody,
            )
        }
    }
}

@Composable
private fun SettingsSection(title: String, content: @Composable () -> Unit) {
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
                    opaque = false,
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
private fun AboutCard(title: String, body: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .spatialGlassSurface(
                shape = RoundedCornerShape(SpatialTokens.RadiusPanel),
                fill = SpatialTokens.GlassCard,
            )
            .padding(SpatialTokens.CardPadding),
        verticalArrangement = Arrangement.spacedBy(SpatialTokens.Space2),
    ) {
        Text(title, fontSize = SpatialTokens.BodySize, fontWeight = SpatialTokens.StrongWeight, color = SpatialTokens.TextPrimary)
        Text(body, fontSize = SpatialTokens.BodySmSize, fontWeight = SpatialTokens.RegularWeight, color = SpatialTokens.TextSecondary)
    }
}
