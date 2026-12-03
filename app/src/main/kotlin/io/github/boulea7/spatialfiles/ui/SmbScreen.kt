package io.github.boulea7.spatialfiles.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import com.pico.spatial.ui.design.Icon
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.design.TextField
import com.pico.spatial.ui.design.icons.PicoIcons
import com.pico.spatial.ui.design.icons.outlined.*
import com.pico.spatial.ui.design.icons.filled.*
import io.github.boulea7.spatialfiles.core.i18n.CoreCopy
import io.github.boulea7.spatialfiles.core.i18n.CoreI18n
import io.github.boulea7.spatialfiles.core.model.SmbServerConfig
import io.github.boulea7.spatialfiles.core.smb.FieldIssue
import io.github.boulea7.spatialfiles.core.smb.SmbField
import io.github.boulea7.spatialfiles.core.smb.SmbIssueCode
import io.github.boulea7.spatialfiles.core.smb.SmbConnectStage
import io.github.boulea7.spatialfiles.core.smb.SmbFormValidator
import io.github.boulea7.spatialfiles.icons.FilesIcons
import io.github.boulea7.spatialfiles.state.FileCabinetController
import io.github.boulea7.spatialfiles.state.FilesActions
import io.github.boulea7.spatialfiles.tokens.SpatialTokens
import io.github.boulea7.spatialfiles.tokens.spatialGlassSurface
import com.pico.spatial.ui.foundation.hover.spatialHoverEffect

/**
 * W1 内 SMB 中文连接表单路由（SPEC F3 / §4.1-7~9）：三步图示、全字段中文、
 * 全角句点即时拦截与一键替换、四步连接状态、[SmbErrorAdvisor] 中文建议、
 * 成功共享勾选与已保存服务器列表。纯 Compose 路由，不是新窗口。
 */
@Composable
internal fun SmbFormScreen(
    controller: FileCabinetController,
    actions: FilesActions,
    initialScroll: Int = 0,
) {
    val copy = controller.copy
    val core = CoreI18n.forLocale(controller.locale)
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState(initial = initialScroll)),
        verticalArrangement = Arrangement.spacedBy(SpatialTokens.GapMin),
    ) {
        SubRouteHeader(title = copy.smbRouteTitle, subtitle = copy.smbRouteSubtitle, backLabel = copy.smbBack, onBack = {
            actions.close()
            controller.backToBrowse()
        })

        StepGuideRow(copy, opaque = controller.opaqueSurfaces)

        FormCard(controller, actions, core)

        StageAndResult(controller, actions, core)

        SavedServersCard(controller, actions)
    }
}

@Composable
private fun StepGuideRow(copy: io.github.boulea7.spatialfiles.i18n.FilesCopy, opaque: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(SpatialTokens.GapMin),
    ) {
        StepCard("1", copy.smbStep1Title, copy.smbStep1Body, Modifier.weight(1f), opaque)
        StepCard("2", copy.smbStep2Title, copy.smbStep2Body, Modifier.weight(1f), opaque)
        StepCard("3", copy.smbStep3Title, copy.smbStep3Body, Modifier.weight(1f), opaque)
    }
}

@Composable
private fun StepCard(number: String, title: String, body: String, modifier: Modifier = Modifier, opaque: Boolean) {
    Column(
        modifier = modifier
            .spatialGlassSurface(shape = RoundedCornerShape(SpatialTokens.RadiusPanel), fill = SpatialTokens.GlassCard, opaque = opaque)
            .padding(SpatialTokens.CardPadding),
        verticalArrangement = Arrangement.spacedBy(SpatialTokens.Space2),
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(SpatialTokens.RadiusPill))
                .background(SpatialTokens.AccentSurface),
            contentAlignment = Alignment.Center,
        ) {
            Text(number, fontSize = SpatialTokens.BodySmSize, fontWeight = SpatialTokens.BoldWeight, color = SpatialTokens.AccentInk)
        }
        Text(title, fontSize = SpatialTokens.BodySize, fontWeight = SpatialTokens.StrongWeight, color = SpatialTokens.TextPrimary)
        Text(body, fontSize = SpatialTokens.BodySmSize, fontWeight = SpatialTokens.RegularWeight, color = SpatialTokens.TextSecondary)
    }
}

@Composable
internal fun FormCard(controller: FileCabinetController, actions: FilesActions, core: CoreCopy) {
    val copy = controller.copy
    val form = controller.smbForm
    var passwordVisible by remember { mutableStateOf(false) }
    val hostIssues = controller.smbIssues.filter { it.field == SmbField.HOST }
    val portIssues = controller.smbIssues.filter { it.field == SmbField.PORT }
    val shareIssues = controller.smbIssues.filter { it.field == SmbField.SHARE }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .spatialGlassSurface(
                shape = RoundedCornerShape(SpatialTokens.RadiusWindow),
                fill = SpatialTokens.GlassWindow,
                opaque = controller.opaqueSurfaces,
            )
            .padding(SpatialTokens.CardPadding),
        // 表单字段组之间用 12dp 紧凑节奏（控件本身仍保持 60dp 热区），
        // 保证带行内校验 / 替换动作的最高状态在 W1 680dp 窗内也能完整呈现 CTA。
        verticalArrangement = Arrangement.spacedBy(SpatialTokens.Space3),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(SpatialTokens.GapMin), verticalAlignment = Alignment.Top) {
            SmbField(
                label = copy.smbFieldHost,
                value = form.host,
                onValueChange = { value -> controller.updateSmbForm { form -> form.copy(host = value) } },
                placeholder = copy.smbFieldHostHint,
                error = hostIssues.firstOrNull()?.let { smbIssueMessage(it, core) },
                modifier = Modifier.weight(1f),
                opaque = controller.opaqueSurfaces,
                errorAction = if (hostIssues.any { it.code == SmbIssueCode.HOST_FULL_WIDTH_PERIOD }) {
                    {
                        FilesButton(
                            text = copy.smbReplaceFullWidth,
                            onClick = { actions.select(); controller.replaceFullWidthPeriod() },
                            tone = FilesTone.WARN,
                        )
                    }
                } else null,
            )
            SmbField(
                label = copy.smbFieldPort,
                value = form.portText,
                onValueChange = { controller.updateSmbForm { f -> f.copy(portText = it.filter(Char::isDigit).take(5)) } },
                placeholder = "445",
                error = portIssues.firstOrNull()?.let { smbIssueMessage(it, core) },
                modifier = Modifier.width(150.dp),
                opaque = controller.opaqueSurfaces,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(SpatialTokens.GapMin), verticalAlignment = Alignment.Top) {
            SmbField(
                label = copy.smbFieldShare,
                value = form.share,
                onValueChange = { value -> controller.updateSmbForm { form -> form.copy(share = value) } },
                placeholder = copy.smbFieldShareHint,
                error = shareIssues.firstOrNull()?.let { smbIssueMessage(it, core) },
                modifier = Modifier.weight(1f),
                opaque = controller.opaqueSurfaces,
            )
            SmbField(
                label = copy.smbFieldRemark,
                value = form.remark,
                onValueChange = { value -> controller.updateSmbForm { form -> form.copy(remark = value) } },
                placeholder = copy.smbFieldRemarkHint,
                modifier = Modifier.weight(1f),
                opaque = controller.opaqueSurfaces,
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(SpatialTokens.GapMin), verticalAlignment = Alignment.Top) {
            SmbField(
                label = copy.smbFieldUsername,
                value = form.username,
                onValueChange = { value -> controller.updateSmbForm { form -> form.copy(username = value) } },
                placeholder = copy.smbFieldUsernameHint,
                modifier = Modifier.weight(1f),
                opaque = controller.opaqueSurfaces,
                leadingIcon = FilesIcons.User,
            )
            SmbField(
                label = copy.smbFieldDomain,
                value = form.domain,
                onValueChange = { value -> controller.updateSmbForm { form -> form.copy(domain = value) } },
                placeholder = copy.smbFieldDomainHint,
                modifier = Modifier.weight(1f),
                opaque = controller.opaqueSurfaces,
            )
        }
        SmbField(
            label = copy.smbFieldPassword,
            value = form.password,
            onValueChange = { value -> controller.updateSmbForm { form -> form.copy(password = value) } },
            placeholder = copy.smbFieldPasswordHint,
            modifier = Modifier.fillMaxWidth(),
            opaque = controller.opaqueSurfaces,
            leadingIcon = PicoIcons.Outlined.Lock,
            visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            trailing = {
                FilesIconButton(
                    icon = if (passwordVisible) PicoIcons.Outlined.EyeSlash else PicoIcons.Outlined.Eye,
                    contentDescription = if (passwordVisible) copy.smbHidePassword else copy.smbShowPassword,
                    onClick = { passwordVisible = !passwordVisible },
                    iconSize = 22,
                )
            },
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(SpatialTokens.GapMin),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // busy 时主按钮禁用并在按钮内显示 spinner + 「正在测试连接…」；
            // 取消语义只属于独立的「取消测试」按钮，避免注视误触把主操作变成取消（评审 #6）。
            FilesButton(
                text = if (controller.smbBusy) copy.smbTesting else copy.smbTest,
                onClick = {
                    actions.commit()
                    controller.startSmbTest()
                },
                tone = FilesTone.PRIMARY,
                enabled = !controller.smbBusy,
                leadingIcon = if (controller.smbBusy) null else PicoIcons.Outlined.Wifi,
                leadingContent = if (controller.smbBusy) {
                    { BusySpinner(reduceMotion = controller.reduceMotion, sizeDp = 22) }
                } else null,
                modifier = Modifier.widthIn(min = 220.dp),
            )
            if (controller.smbBusy) {
                FilesButton(
                    text = copy.smbCancelTest,
                    onClick = { actions.close(); controller.cancelSmbTest() },
                    tone = FilesTone.SECONDARY,
                    leadingIcon = FilesIcons.Close,
                )
            }
            Spacer(Modifier.weight(1f))
            FilesButton(
                text = copy.smbSave,
                onClick = {
                    actions.commit()
                    controller.saveSmbServer()
                },
                tone = FilesTone.OK,
                leadingIcon = PicoIcons.Outlined.Check,
                enabled = !controller.smbBusy && SmbFormValidator.validate(form).isEmpty(),
            )
        }
        if (controller.smbIssues.isNotEmpty() && !controller.smbBusy) {
            Text(copy.smbFormInvalidHint, fontSize = SpatialTokens.BodySmSize, color = SpatialTokens.DangerInk)
        }
    }
}

@Composable
private fun SmbField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    error: String? = null,
    leadingIcon: ImageVector? = null,
    trailing: @Composable (() -> Unit)? = null,
    errorAction: @Composable (() -> Unit)? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    opaque: Boolean = false,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, fontSize = SpatialTokens.BodySmSize, fontWeight = SpatialTokens.StrongWeight, color = SpatialTokens.TextSecondary)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = SpatialTokens.InputMinHeight)
                .spatialGlassSurface(
                    shape = RoundedCornerShape(SpatialTokens.RadiusControl),
                    fill = SpatialTokens.GlassInput,
                    opaque = opaque,
                )
                // 垂直内边距 + 占位符显式行高：保证 17sp 中文占位（如「仅加密保存在本机」）
                // 的下行笔画完整，不被文本框装饰层裁掉底部。
                .padding(horizontal = SpatialTokens.Space4, vertical = SpatialTokens.Space2),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(SpatialTokens.Space2),
        ) {
            if (leadingIcon != null) {
                Icon(leadingIcon, contentDescription = null, tint = SpatialTokens.TextMuted, modifier = Modifier.size(20.dp))
            }
            TextField(
                value = value,
                onValueChange = onValueChange,
                modifier = Modifier.weight(1f),
                colors = brandedTextFieldColors(),
                placeholder = placeholder?.let {
                    {
                        Text(
                            it,
                            fontSize = SpatialTokens.BodySize,
                            lineHeight = SpatialTokens.BodySize * 1.35f,
                            color = SpatialTokens.TextPlaceholder,
                        )
                    }
                },
                singleLine = true,
                isError = error != null,
                keyboardOptions = keyboardOptions,
                visualTransformation = visualTransformation,
            )
            trailing?.invoke()
        }
        if (error != null) {
            Text(error, fontSize = SpatialTokens.CaptionSize, fontWeight = SpatialTokens.BodyWeight, color = SpatialTokens.DangerInk)
        }
        errorAction?.invoke()
    }
}

/**
 * 连接中旋转指示。「减弱动效」开启时停用无限旋转，渲染静态图标（设置开关不再是空操作，
 * 评审 Settings #3）；其余过渡动画在本仓只有该无限动画与系统按钮内部按压态。
 */
@Composable
private fun BusySpinner(reduceMotion: Boolean, sizeDp: Int = 28) {
    if (reduceMotion) {
        Icon(
            FilesIcons.CircularArrow,
            contentDescription = null,
            tint = SpatialTokens.AccentSurface,
            modifier = Modifier.size(sizeDp.dp),
        )
        return
    }
    val transition = rememberInfiniteTransition(label = "smbStageSpin")
    val rotation by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing), RepeatMode.Restart),
        label = "spin",
    )
    Icon(
        FilesIcons.CircularArrow,
        contentDescription = null,
        tint = SpatialTokens.AccentSurface,
        modifier = Modifier.size(sizeDp.dp).rotate(rotation),
    )
}

@Composable
internal fun StageAndResult(controller: FileCabinetController, actions: FilesActions, core: CoreCopy) {
    val copy = controller.copy
    val stage = controller.smbStage
    if (stage != null || controller.smbBusy) {
        val endpoint = "${controller.smbForm.host.trim().ifBlank { "<private-ip>" }}:${SmbFormValidator.effectivePort(controller.smbForm)}"
        val stages = listOf(
            SmbConnectStage.TCP_CONNECT to FilesI18nFormat(copy.smbStageTcpPattern, endpoint),
            SmbConnectStage.NEGOTIATE to copy.smbStageNegotiate,
            SmbConnectStage.AUTHENTICATE to copy.smbStageAuth,
            SmbConnectStage.LIST_SHARES to copy.smbStageShares,
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .spatialGlassSurface(
                    shape = RoundedCornerShape(SpatialTokens.RadiusPanel),
                    fill = SpatialTokens.GlassCard,
                    opaque = controller.opaqueSurfaces,
                )
                .padding(SpatialTokens.CardPadding),
            verticalArrangement = Arrangement.spacedBy(SpatialTokens.Space2),
        ) {
            stages.forEach { (stageEnum, label) ->
                val stateIndex = stages.indexOfFirst { it.first == stage }
                val thisIndex = stages.indexOfFirst { it.first == stageEnum }
                val done = controller.smbBusy && thisIndex < stateIndex
                val active = stage == stageEnum
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(SpatialTokens.Space3)) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .clip(RoundedCornerShape(SpatialTokens.RadiusPill))
                            .background(
                                when {
                                    done -> SpatialTokens.OkSurface
                                    active -> SpatialTokens.AccentSoft
                                    else -> SpatialTokens.Track
                                },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (done) {
                            Icon(PicoIcons.Outlined.Check, contentDescription = null, tint = SpatialTokens.OkInk, modifier = Modifier.size(18.dp))
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(RoundedCornerShape(5.dp))
                                    .background(if (active) SpatialTokens.AccentSurface else SpatialTokens.TextMuted),
                            )
                        }
                    }
                    Text(
                        label,
                        fontSize = SpatialTokens.BodySmSize,
                        fontWeight = if (active) SpatialTokens.StrongWeight else SpatialTokens.BodyWeight,
                        color = if (active) SpatialTokens.TextPrimary else SpatialTokens.TextSecondary,
                    )
                }
            }
        }
    }

    val advice = controller.smbAdvice
    if (advice != null) {
        // 稳定错误码默认收起在「诊断详情」里，面向评委 / 用户只展示完整中文建议（评审 #18）。
        var showDiagnostics by remember(advice) { mutableStateOf(false) }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .spatialGlassSurface(
                    shape = RoundedCornerShape(SpatialTokens.RadiusWindow),
                    fill = SpatialTokens.DangerSurface,
                    opaque = controller.opaqueSurfaces,
                )
                .padding(SpatialTokens.SectionGap),
            verticalArrangement = Arrangement.spacedBy(SpatialTokens.Space3),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(SpatialTokens.Space3)) {
                Icon(FilesIcons.Warning, contentDescription = null, tint = SpatialTokens.DangerInk, modifier = Modifier.size(28.dp))
                Text(advice.headline, modifier = Modifier.weight(1f), fontSize = SpatialTokens.TitleSmSize, fontWeight = SpatialTokens.StrongWeight, color = SpatialTokens.DangerInk)
            }
            advice.steps.forEachIndexed { index, step ->
                Row(horizontalArrangement = Arrangement.spacedBy(SpatialTokens.Space3)) {
                    Text("${index + 1}.", fontSize = SpatialTokens.BodySmSize, fontWeight = SpatialTokens.StrongWeight, color = SpatialTokens.DangerInk)
                    Text(step, modifier = Modifier.weight(1f), fontSize = SpatialTokens.BodySmSize, fontWeight = SpatialTokens.RegularWeight, color = SpatialTokens.TextPrimary)
                }
            }
            Row(
                modifier = Modifier
                    .heightIn(min = SpatialTokens.HitMin)
                    .clip(RoundedCornerShape(SpatialTokens.RadiusControl))
                    .spatialHoverEffect()
                    .clickable(role = Role.Button, onClickLabel = copy.smbDiagnosticDetails) {
                        showDiagnostics = !showDiagnostics
                    }
                    .padding(horizontal = SpatialTokens.Space2),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(SpatialTokens.Space2),
            ) {
                Text(
                    copy.smbDiagnosticDetails,
                    fontSize = SpatialTokens.BodySmSize,
                    fontWeight = SpatialTokens.StrongWeight,
                    color = SpatialTokens.DangerInk,
                )
                Icon(
                    if (showDiagnostics) FilesIcons.ChevronDown else FilesIcons.ChevronRight,
                    contentDescription = null,
                    tint = SpatialTokens.DangerInk,
                    modifier = Modifier.size(18.dp),
                )
                if (showDiagnostics) {
                    Text(
                        FilesI18nFormat(copy.smbDiagnosticCodePattern, advice.code),
                        fontSize = SpatialTokens.CaptionSize,
                        color = SpatialTokens.DangerInk,
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(SpatialTokens.GapMin)) {
                FilesButton(
                    text = copy.smbAdviceRetry,
                    onClick = { actions.commit(); controller.startSmbTest() },
                    tone = FilesTone.DANGER,
                    leadingIcon = FilesIcons.CircularArrow,
                )
                FilesButton(
                    text = copy.smbAdviceNetSight,
                    onClick = { actions.select(); actions.diagnoseNetSight() },
                    tone = FilesTone.SECONDARY,
                    leadingIcon = PicoIcons.Outlined.Wifi,
                )
            }
        }
    }

    val shares = controller.smbSuccessShares
    if (shares != null) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .spatialGlassSurface(
                    shape = RoundedCornerShape(SpatialTokens.RadiusWindow),
                    fill = SpatialTokens.OkSurface,
                    opaque = controller.opaqueSurfaces,
                )
                .padding(SpatialTokens.SectionGap),
            verticalArrangement = Arrangement.spacedBy(SpatialTokens.GapMin),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(SpatialTokens.Space3)) {
                Icon(PicoIcons.Outlined.CheckCircle, contentDescription = null, tint = SpatialTokens.OkInk, modifier = Modifier.size(28.dp))
                Text(FilesI18nFormat(copy.smbSuccessTitlePattern, shares.size), fontSize = SpatialTokens.TitleSmSize, fontWeight = SpatialTokens.StrongWeight, color = SpatialTokens.OkInk)
            }
            Text(copy.smbSuccessPickShare, fontSize = SpatialTokens.BodySmSize, color = SpatialTokens.TextSecondary)
            Row(horizontalArrangement = Arrangement.spacedBy(SpatialTokens.Space2)) {
                shares.forEach { share ->
                    val selected = controller.smbShareChoice == share
                    Box(
                        modifier = Modifier
                            .heightIn(min = SpatialTokens.HitMin)
                            .spatialGlassSurface(
                                shape = RoundedCornerShape(SpatialTokens.RadiusPill),
                                fill = if (selected) SpatialTokens.OkStrong else SpatialTokens.GlassCard,
                                opaque = controller.opaqueSurfaces,
                            )
                            .clip(RoundedCornerShape(SpatialTokens.RadiusPill))
                            .spatialHoverEffect()
                            .clickable(role = Role.Button) { controller.chooseSmbShare(share) }
                            .padding(horizontal = SpatialTokens.Space5),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(share, fontSize = SpatialTokens.BodySmSize, fontWeight = SpatialTokens.StrongWeight,
                            color = if (selected) SpatialTokens.AccentInk else SpatialTokens.TextPrimary)
                    }
                }
            }
        }
    }
}

@Composable
internal fun SavedServersCard(controller: FileCabinetController, actions: FilesActions) {
    val copy = controller.copy
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .spatialGlassSurface(
                shape = RoundedCornerShape(SpatialTokens.RadiusWindow),
                fill = SpatialTokens.GlassWindow,
                opaque = controller.opaqueSurfaces,
            )
            .padding(SpatialTokens.SectionGap),
        verticalArrangement = Arrangement.spacedBy(SpatialTokens.GapMin),
    ) {
        Text(copy.smbSavedTitle, fontSize = SpatialTokens.TitleSmSize, fontWeight = SpatialTokens.StrongWeight, color = SpatialTokens.TextPrimary)
        if (controller.smbSavedServers.isEmpty()) {
            Text(copy.smbSavedEmpty, fontSize = SpatialTokens.BodySmSize, color = SpatialTokens.TextMuted)
        }
        controller.smbSavedServers.forEach { server ->
            SavedServerRow(server, controller, actions)
        }
    }
}

@Composable
private fun SavedServerRow(server: SmbServerConfig, controller: FileCabinetController, actions: FilesActions) {
    val copy = controller.copy
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .spatialGlassSurface(
                shape = RoundedCornerShape(SpatialTokens.RadiusPanel),
                fill = SpatialTokens.GlassCard,
                opaque = controller.opaqueSurfaces,
            )
            .padding(SpatialTokens.Space4),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(SpatialTokens.GapMin),
    ) {
        Box(
            modifier = Modifier
                .size(52.dp)
                .clip(RoundedCornerShape(SpatialTokens.RadiusTile))
                .background(SpatialTokens.TileBlueBg),
            contentAlignment = Alignment.Center,
        ) {
            Icon(FilesIcons.Server, contentDescription = null, tint = SpatialTokens.TileBlueInk, modifier = Modifier.size(28.dp))
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(server.displayName, fontSize = SpatialTokens.BodySize, fontWeight = SpatialTokens.StrongWeight, color = SpatialTokens.TextPrimary, maxLines = 1)
            Text("${server.endpoint} · ${server.share}", fontSize = SpatialTokens.CaptionSize, color = SpatialTokens.TextMuted, maxLines = 1)
        }
        FilesButton(
            text = copy.smbConnect,
            onClick = { actions.commit(); controller.connectSavedServer(server); controller.backToBrowse() },
            tone = FilesTone.PRIMARY,
        )
        FilesIconButton(
            icon = PicoIcons.Outlined.Edit,
            contentDescription = copy.smbEdit,
            onClick = { actions.select(); controller.editSmbServer(server) },
            iconSize = 22,
        )
        FilesIconButton(
            icon = PicoIcons.Outlined.Delete,
            contentDescription = copy.smbDelete,
            onClick = { actions.destructive(); controller.requestDeleteSmbServer(server) },
            tone = FilesTone.DANGER,
            iconSize = 22,
        )
    }
}

/** 校验错误码 → 核心双语文案（与 SmbFormValidator 测试同一映射）。 */
private fun smbIssueMessage(issue: FieldIssue, core: CoreCopy): String = when (issue.code) {
    SmbIssueCode.HOST_REQUIRED -> core.hostRequired
    SmbIssueCode.HOST_INVALID -> core.hostInvalid
    SmbIssueCode.HOST_FULL_WIDTH_PERIOD -> core.hostFullWidthPeriod
    SmbIssueCode.PORT_INVALID -> core.portInvalid
    SmbIssueCode.PORT_OUT_OF_RANGE -> core.portOutOfRange
    SmbIssueCode.SHARE_REQUIRED -> core.shareRequired
    SmbIssueCode.SHARE_INVALID -> core.shareInvalid
}
