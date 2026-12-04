package io.github.boulea7.spatialfiles.core.i18n

import io.github.boulea7.spatialfiles.core.model.AppLocale

/**
 * 领域核心自身的双语文案表（SPEC §9：全部用户可见文案集中管理，zh/en 一一对应）。
 *
 * 应用层完整 UI 字符串表 `i18n/FilesCopy` 在 Day3 UI 切片建立；这里只收录
 * 核心规则引擎直接产出的文案：文件名/表单校验、SMB 错误建议、传输状态、
 * 类型路由、ZIP 与持久化恢复提示、按天分组标签。参数占位符统一 `{0}` 形式，
 * 由 [CoreI18n.format] 替换；`CoreI18nCompletenessTest` 用反射保证两语键齐全、
 * 非空且占位符集合一致。
 */
data class CoreCopy(
    // 语言名
    val localeZhName: String,
    val localeEnName: String,

    // 按天分组（跨天）
    val dayToday: String,
    val dayYesterday: String,
    val datePattern: String,

    // 文件名校验（PathUtils）
    val nameEmpty: String,
    val nameIllegalChars: String,
    val nameReserved: String,
    val nameTrailingDotOrSpace: String,

    // SMB 表单校验（SmbFormValidator）
    val hostRequired: String,
    val hostInvalid: String,
    val hostFullWidthPeriod: String,
    val portInvalid: String,
    val portOutOfRange: String,
    val shareRequired: String,
    val shareInvalid: String,

    // SMB 错误建议（SmbErrorAdvisor）：标题 + 分步建议
    val smbNetworkTitle: String,
    val smbNetworkStep1: String,
    val smbNetworkStep2: String,

    val smbTcpTitle: String,
    val smbTcpStep1: String,
    val smbTcpStep2: String,
    val smbTcpStep3: String,
    val smbTcpStep4: String,

    val smbAuthTitle: String,
    val smbAuthStep1: String,
    val smbAuthStep2: String,
    val smbAuthStep3: String,

    val smbShareTitle: String,
    val smbShareStep1: String,
    val smbShareStep2: String,
    val smbShareStep3: String,

    val smbNegotiationTitle: String,
    val smbNegotiationStep1: String,
    val smbNegotiationStep2: String,
    val smbNegotiationStep3: String,

    val smbUnknownTitle: String,
    val smbUnknownStep1: String,
    val smbUnknownStep2: String,

    // 传输状态与方向
    val transferStateQueued: String,
    val transferStateRunning: String,
    val transferStateCompleted: String,
    val transferStateFailed: String,
    val transferStateCancelled: String,
    val transferDirectionDownload: String,
    val transferDirectionUpload: String,
    val transferDirectionCopy: String,

    // 类型路由
    val kindImage: String,
    val kindPdf: String,
    val kindZip: String,
    val kindText: String,
    val kindVideo: String,
    val kindAudio: String,
    val kindExternal: String,

    // ZIP
    val zipEncryptedUnsupported: String,
    val zipUnsafeEntrySkipped: String,

    // 统计
    val statFileCountPattern: String,
    val statFolderCountPattern: String,
    val statTotalSize: String,

    // 持久化恢复
    val recoveryRestoredFromBackup: String,
    val recoveryResetCorrupt: String,
)

object CoreI18n {

    const val DEFAULT_LOCALE_CODE: String = "zh-CN"

    val ZH_CN: CoreCopy = CoreCopy(
        localeZhName = "简体中文",
        localeEnName = "English",

        dayToday = "今天",
        dayYesterday = "昨天",
        datePattern = "yyyy年M月d日",

        nameEmpty = "文件名不能为空",
        nameIllegalChars = "文件名包含非法字符：{0}",
        nameReserved = "「{0}」是系统保留名称，请更换文件名",
        nameTrailingDotOrSpace = "文件名不能以空格或句点结尾",

        hostRequired = "请填写服务器地址",
        hostInvalid = "服务器地址格式不正确，请输入 IPv4 地址或主机名",
        hostFullWidthPeriod = "地址里的句点应为英文半角 \".\"，检测到全角句点「。」，可一键替换",
        portInvalid = "端口必须是数字",
        portOutOfRange = "端口范围为 1–65535（SMB 默认 445）",
        shareRequired = "请填写共享名",
        shareInvalid = "共享名包含非法字符（不能含 / \\ : * ? \" < > |）",

        smbNetworkTitle = "当前没有可用网络，无法连接 NAS",
        smbNetworkStep1 = "请关闭飞行模式并连接 Wi-Fi（SMB 只在局域网内连接你填写的服务器）",
        smbNetworkStep2 = "本地文件、GazeDrop 与 ZIP/图片/PDF 预览在离线时仍可正常使用",

        smbTcpTitle = "无法连接服务器：主机已关机或连接超时",
        smbTcpStep1 = "确认 NAS 已开机，且头显与 NAS 连接同一个 Wi-Fi / 局域网",
        smbTcpStep2 = "核对地址与端口（默认 445），地址可在 NAS 管理页或路由器客户端列表中查看",
        smbTcpStep3 = "检查路由器是否开启了 AP 隔离 / 客户端隔离，或防火墙是否放行 TCP 445",
        smbTcpStep4 = "若已安装 NetSight，可用它诊断网络；否则按以上清单逐项自查后重试",

        smbAuthTitle = "账号或密码不正确，认证失败",
        smbAuthStep1 = "核对用户名与密码，注意大小写以及中文输入法可能带入的全角字符",
        smbAuthStep2 = "确认该账号已被授权访问目标 SMB 共享",
        smbAuthStep3 = "密码含特殊字符时，切换到英文输入法或使用物理键盘重新输入",

        smbShareTitle = "找不到指定的共享名",
        smbShareStep1 = "核对共享名的大小写与拼写，例如 share 或「公共」",
        smbShareStep2 = "在 NAS 管理界面确认该共享已启用，且名称与表单中完全一致",
        smbShareStep3 = "也可以先连接服务器，再从返回的共享列表中勾选默认进入的共享",

        smbNegotiationTitle = "SMB 协议协商失败",
        smbNegotiationStep1 = "请确认服务器启用了 SMB2 或 SMB3（SpatialFiles 不支持老旧的 SMB1）",
        smbNegotiationStep2 = "在 NAS 的文件共享设置中开启 SMB2/SMB3 并保存",
        smbNegotiationStep3 = "若服务器仅支持 SMB1，请升级 NAS 固件或更换支持 SMB2/3 的共享服务",

        smbUnknownTitle = "连接失败，请检查表单与网络后重试",
        smbUnknownStep1 = "依次确认地址、端口、共享名、用户名与密码填写正确",
        smbUnknownStep2 = "若问题持续，可先用电脑访问同一共享验证服务器状态",

        transferStateQueued = "排队中",
        transferStateRunning = "进行中",
        transferStateCompleted = "已完成",
        transferStateFailed = "失败",
        transferStateCancelled = "已取消",
        transferDirectionDownload = "下载",
        transferDirectionUpload = "上传",
        transferDirectionCopy = "复制 / 移动",

        kindImage = "图片",
        kindPdf = "PDF 文档",
        kindZip = "ZIP 压缩包",
        kindText = "文本",
        kindVideo = "视频",
        kindAudio = "音频",
        kindExternal = "其他应用",

        zipEncryptedUnsupported = "加密压缩包暂不支持预览，请在电脑上解密后再打开",
        zipUnsafeEntrySkipped = "已跳过不安全的压缩条目：{0}",

        statFileCountPattern = "{0} 个文件",
        statFolderCountPattern = "{0} 个文件夹",
        statTotalSize = "总大小",

        recoveryRestoredFromBackup = "主数据文件损坏，已从备份恢复",
        recoveryResetCorrupt = "数据文件损坏且无可用备份，已隔离坏文件并以默认状态启动",
    )

    val EN: CoreCopy = CoreCopy(
        localeZhName = "Chinese (Simplified)",
        localeEnName = "English",

        dayToday = "Today",
        dayYesterday = "Yesterday",
        datePattern = "MMM d, yyyy",

        nameEmpty = "File name cannot be empty",
        nameIllegalChars = "File name contains illegal characters: {0}",
        nameReserved = "\"{0}\" is a reserved system name; please choose another",
        nameTrailingDotOrSpace = "File name must not end with a space or a period",

        hostRequired = "Server address is required",
        hostInvalid = "Invalid server address: enter an IPv4 address or a host name",
        hostFullWidthPeriod = "Periods in the address must be half-width \".\"; a full-width \"。\" was found and can be replaced",
        portInvalid = "Port must be a number",
        portOutOfRange = "Port must be between 1 and 65535 (SMB default 445)",
        shareRequired = "Share name is required",
        shareInvalid = "Share name contains illegal characters (no / \\ : * ? \" < > |)",

        smbNetworkTitle = "No network available; cannot reach the NAS",
        smbNetworkStep1 = "Turn off Airplane mode and connect to Wi-Fi (SMB only reaches the server you entered on your LAN)",
        smbNetworkStep2 = "Local files, GazeDrop inbox and ZIP/image/PDF/text previews keep working offline",

        smbTcpTitle = "Cannot connect: the host is off or the connection timed out",
        smbTcpStep1 = "Make sure the NAS is powered on and the headset is on the same Wi-Fi / LAN",
        smbTcpStep2 = "Check the address and port (default 445); find the address in the NAS admin page or router client list",
        smbTcpStep3 = "Check whether the router enables AP/client isolation or a firewall blocking TCP 445",
        smbTcpStep4 = "If NetSight is installed, run its network diagnosis; otherwise follow the checklist and retry",

        smbAuthTitle = "Authentication failed: wrong user name or password",
        smbAuthStep1 = "Check the user name and password, including case and full-width characters from a Chinese IME",
        smbAuthStep2 = "Make sure the account is authorized to access the target SMB share",
        smbAuthStep3 = "For special characters in the password, switch to an English input method or a physical keyboard",

        smbShareTitle = "The specified share was not found",
        smbShareStep1 = "Check the share name spelling and case, for example “share” or “Public”",
        smbShareStep2 = "Confirm the share is enabled in the NAS admin UI and the name matches exactly",
        smbShareStep3 = "Alternatively connect first and pick the default share from the returned share list",

        smbNegotiationTitle = "SMB protocol negotiation failed",
        smbNegotiationStep1 = "Make sure the server enables SMB2 or SMB3 (SpatialFiles does not support legacy SMB1)",
        smbNegotiationStep2 = "Enable SMB2/SMB3 in the NAS file-sharing settings and save",
        smbNegotiationStep3 = "If the server only supports SMB1, upgrade the NAS firmware or use an SMB2/3 share service",

        smbUnknownTitle = "Connection failed; check the form and network and retry",
        smbUnknownStep1 = "Verify address, port, share name, user name and password in order",
        smbUnknownStep2 = "If it persists, open the same share from a computer to verify the server",

        transferStateQueued = "Queued",
        transferStateRunning = "In progress",
        transferStateCompleted = "Completed",
        transferStateFailed = "Failed",
        transferStateCancelled = "Cancelled",
        transferDirectionDownload = "Download",
        transferDirectionUpload = "Upload",
        transferDirectionCopy = "Copy / Move",

        kindImage = "Image",
        kindPdf = "PDF document",
        kindZip = "ZIP archive",
        kindText = "Text",
        kindVideo = "Video",
        kindAudio = "Audio",
        kindExternal = "Open with other app",

        zipEncryptedUnsupported = "Encrypted ZIP archives are not supported yet; decrypt it on a computer first",
        zipUnsafeEntrySkipped = "Skipped an unsafe archive entry: {0}",

        statFileCountPattern = "{0} files",
        statFolderCountPattern = "{0} folders",
        statTotalSize = "Total size",

        recoveryRestoredFromBackup = "The main data file was damaged; restored from backup",
        recoveryResetCorrupt = "Data files are damaged with no usable backup; corrupt files were quarantined and defaults started",
    )

    fun forLocale(locale: AppLocale): CoreCopy = when (locale) {
        AppLocale.EN -> EN
        AppLocale.ZH_CN -> ZH_CN
    }

    /** 替换模板中的 `{0}` / `{1}` 占位符（与 [CoreCopy] 字段文档约定一致）。 */
    fun format(template: String, vararg args: Any?): String {
        if (args.isEmpty()) return template
        var result = template
        args.forEachIndexed { index, arg ->
            result = result.replace("{$index}", arg?.toString() ?: "")
        }
        return result
    }
}
