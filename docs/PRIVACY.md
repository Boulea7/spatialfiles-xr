# 隐私政策 / Privacy Policy — 空间文件柜 SpatialFiles

- 版本 / Version: 1.0.0
- 最近更新 / Last updated: 2026-12-04
- 适用应用 / App: 空间文件柜（SpatialFiles），包名 `io.github.boulea7.spatialfiles`
- 联系方式 / Contact: 仓库 Issues <https://github.com/Boulea7/spatialfiles-xr/issues>
  （公开仓库不提供个人邮箱；请通过 Issues 提交隐私相关问题。/ No personal email is
  published; please use the repository Issues for privacy questions.)

本政策以简体中文为准，English version follows below.

---

## 简体中文

空间文件柜是一款**纯本地**的空间文件管理工具。我们的设计目标是：你的文件始终留在你的头显与你授权的存储位置，应用不把任何文件内容或个人数据发送到网络。

### 1. 权限与访问范围

- **SAF 文件夹授权（核心）**：应用通过系统「存储访问框架」（Storage Access Framework）的目录选择器，由你亲手选择要管理的文件夹（例如「下载 / Download」或任意目录）。应用只能访问你明确授权的目录及其子内容；授权时申请读与写权限，并调用 `takePersistableUriPermission` 建立**持久授权**，使重启应用后仍可访问。你可以随时在系统设置中撤销授权（设置 → 应用 → 空间文件柜 → 权限），或在应用内使用「重新选择文件夹」。
- **不申请「所有文件访问」**：应用不使用 `MANAGE_EXTERNAL_STORAGE`，也不申请传统的 `READ_EXTERNAL_STORAGE` / `WRITE_EXTERNAL_STORAGE`。
- **U 盘 / 外接存储**：U 盘同样通过系统 StorageProvider（ExternalStorageProvider）的目录树授权访问，应用不直接打开 USB 设备，也不声明 USB 设备权限之外的存储权限；`android.hardware.usb.host` 仅为 `required="false"` 的硬件特性声明。
- **GazeDrop 收件箱**：固定约定目录为已授权 Download 树下的 `GazeDrop/` 子目录。其他应用或系统分享通过 `ACTION_VIEW` / `ACTION_SEND` 把单个文件的 `content://` URI 交给本应用时，应用只获得该 URI 的**临时读授权**，并通过系统查询读取显示名与大小用于预览，不复制、不上传。
- **网络权限**：**v1.0 的 `AndroidManifest.xml` 不声明 `android.permission.INTERNET`**（合并后的清单同样不含该权限），因此应用在系统层面无法发起任何网络连接。
- 应用不申请位置、相机、麦克风、通讯录、日历、身体 / 手部 / 眼部追踪等运行时权限；清单中的 PICO 追踪权限注释仅说明平台能力，本版本未使用 SensePack / TrackingPack API。

### 2. 本地存储了什么

所有应用数据位于应用私有目录 `files/spatialfiles/`（`allowBackup="false"`，不参与系统云备份）：

- `settings.json`：语言、降低透明度、字号、减弱动效、触觉 / 音效开关、上次来源等偏好。
- `sources.json`：你授权的 SAF 来源记录（来源类型、稳定 id、显示标题、tree URI、U 盘卷 id）。其中**不包含任何文件内容**，tree URI 是系统授予的不透明引用。
- `servers.json`（SMB 功能预留）：v1.0 不包含可用的 SMB 网络连接入口；模型中仅设计了经 Android Keystore（AES-256-GCM）加密的密码字段，当前没有明文密码落盘路径。
- 传输 / 缓存桥接目录 `files/spatialfiles/transfers/` 与 `cache/shared/`：仅用于复制 / 移动任务与经 FileProvider 对外分享的临时文件。

存储写入采用「临时文件 + fsync + 原子 rename + `.bak` 备份 + 损坏隔离」协议；损坏的 JSON 会被隔离为 `*.corrupt-<时间戳>` 并以默认状态启动，不会崩溃或上传。

### 3. 文件分享与外部打开

- FileProvider（`io.github.boulea7.spatialfiles.fileprovider`）`exported="false"`、`grantUriPermissions="true"`，且 `res/xml/file_paths.xml` **只暴露** `cache/shared/` 与 `files/spatialfiles/transfers/` 两个子目录。
- 「用其他应用打开」通过 `ACTION_VIEW` + `FLAG_GRANT_READ_URI_PERMISSION` 与系统选择器完成，授权仅针对本次选择的目标应用与单个 URI。

### 4. 我们不做的事

- 无账号、无登录、无云同步、无云端文件索引。
- 无统计分析、无崩溃上报、无广告、无广告标识符、无第三方数据收集 SDK。
- 不集成任何会上报数据的追踪组件；PICO Spatial SDK 是平台提供的空间 UI / 运行时依赖，其行为受 PICO 平台条款约束。
- 商店截图与海报中的主机名（`nas.demo` 等）、文件名与数据均为离线确定性夹具，不对应真实设备或个人信息。

### 5. SMB / NAS 的后续计划（v1.1）

SMB 局域网连接按 `docs/SPEC.md` §4.2 的范围闸门顺延至 v1.1。届时版本将：

1. 在 `AndroidManifest.xml` 中声明 `INTERNET`，并在本政策与商店描述中写明用途（仅连接你填写的局域网 SMB 服务器）；
2. 使用 smbj 等纯客户端库，连接目标仅限用户主动填写的主机 / 端口；
3. 密码经 Android Keystore AES-256-GCM 加密后存入 `servers.json`，明文只在连接时于内存中使用；
4. 不加入任何遥测或自动外联。

在 v1.1 发布前，v1.0 安装包不含网络权限，SMB 表单 / 诊断界面属于保留的离线基础代码，不产生任何连接。

### 6. 你的权利与数据删除

- 撤销 SAF 授权：系统设置中撤销，或在应用内重新选择文件夹替换。
- 删除应用数据：卸载应用或在系统设置中清除存储；由于 `allowBackup=false`，数据不会进入云备份。
- 隐私问题、疑问或请求：通过 <https://github.com/Boulea7/spatialfiles-xr/issues> 联系。

### 7. 政策变更

功能或权限变化时，本文件与应用内「设置 → 隐私说明」弹窗会同步更新，并在版本说明中记录。

---

## English

SpatialFiles is a **fully on-device** spatial file manager. Its design goal is simple: your files stay on your headset and in the storage locations you authorize; the app never sends file contents or personal data over the network.

### 1. Permissions and access scope

- **SAF folder grants (core):** the app uses the system Storage Access Framework directory picker. You choose each folder yourself (for example Downloads or any directory). The app can only access the authorized tree and its contents. Read and write grants are requested and persisted with `takePersistableUriPermission`, so access survives app restarts. You can revoke a grant at any time in system Settings (Apps → SpatialFiles → Permissions) or re-pick a folder inside the app.
- **No all-files access:** the app does not use `MANAGE_EXTERNAL_STORAGE` and does not request legacy `READ_EXTERNAL_STORAGE` / `WRITE_EXTERNAL_STORAGE`.
- **USB drives:** USB volumes are authorized through the same system StorageProvider (ExternalStorageProvider) tree picker; the app never opens USB devices directly. `android.hardware.usb.host` is declared only as a non-required hardware feature.
- **GazeDrop inbox:** the fixed convention is a `GazeDrop/` subdirectory inside an authorized Download tree. When another app or the system share sheet hands the app a single `content://` file via `ACTION_VIEW` / `ACTION_SEND`, the app receives a **temporary read grant** for that URI only, queries the system for display name and size for preview, and never copies or uploads the file.
- **Network:** **v1.0 does not declare `android.permission.INTERNET`** (the merged manifest contains no such permission), so the app cannot open any network connection at the platform level.
- The app requests no location, camera, microphone, contacts, calendar, or body/hand/eye tracking runtime permissions. PICO tracking permission names in a manifest comment describe platform capabilities only; this version does not use SensePack / TrackingPack APIs.

### 2. What is stored locally

All app data lives in the private `files/spatialfiles/` directory (`allowBackup="false"`, excluded from system cloud backup):

- `settings.json`: language, reduce-transparency, font scale, reduce-motion, haptics/audio toggles, last source.
- `sources.json`: authorized SAF source records (kind, stable id, display title, tree URI, USB volume id). It contains **no file contents**; tree URIs are opaque references granted by the system.
- `servers.json` (SMB reserve): v1.0 ships no reachable SMB network entry; the model only designs a Keystore-backed (AES-256-GCM) encrypted password field, and no plaintext password is ever persisted.
- Transfer/cache bridges `files/spatialfiles/transfers/` and `cache/shared/`: temporary files for copy/move tasks and FileProvider sharing.

Writes use a temp file + fsync + atomic rename + `.bak` backup + corruption quarantine (`*.corrupt-<timestamp>`); a corrupted store resets to defaults instead of crashing or uploading.

### 3. Sharing and opening externally

- The FileProvider (`io.github.boulea7.spatialfiles.fileprovider`) is `exported="false"` with `grantUriPermissions="true"`; `res/xml/file_paths.xml` exposes **only** `cache/shared/` and `files/spatialfiles/transfers/`.
- "Open with other apps" uses `ACTION_VIEW` with `FLAG_GRANT_READ_URI_PERMISSION` and the system chooser; the grant is scoped to the chosen target app and the single URI.

### 4. What we do not do

- No accounts, login, cloud sync, or cloud file index.
- No analytics, crash reporting, advertising, advertising identifiers, or third-party data-collection SDKs.
- No telemetry/tracking component is integrated; the PICO Spatial SDK is the platform spatial UI/runtime dependency and is governed by the PICO platform terms.
- Host names (`nas.demo`), file names and data in store screenshots and posters are offline deterministic fixtures, not real devices or personal information.

### 5. SMB / NAS plan (v1.1)

SMB LAN support is deferred to v1.1 per the scope gate in `docs/SPEC.md` §4.2. That release will:

1. declare `INTERNET` in `AndroidManifest.xml` and explain the use (connecting only to the LAN SMB server you enter) in this policy and the store description;
2. use a pure client library such as smbj, targeting only user-entered hosts/ports;
3. encrypt passwords with Android Keystore AES-256-GCM in `servers.json`, keeping plaintext in memory only during connection;
4. add no telemetry or automatic outbound connections.

Until v1.1 ships, the v1.0 package has no network permission; the retained SMB form and diagnostic UI are offline groundwork and perform no connection.

### 6. Your rights and data deletion

- Revoke SAF grants in system settings, or replace them via the in-app re-authorize flow.
- Remove app data by uninstalling the app or clearing storage in system settings; with `allowBackup=false` nothing is in cloud backup.
- Privacy questions or requests: <https://github.com/Boulea7/spatialfiles-xr/issues>.

### 7. Policy changes

When features or permissions change, this file and the in-app Settings → Privacy dialog are updated together and noted in release notes.
