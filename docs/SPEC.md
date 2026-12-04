# SpatialFiles（空间文件柜）产品规格 · docs/SPEC.md

> 版本 v1.0 压缩稿（2026-12-04）。本文件由完整草案 `pico-space-pro-kit-claude/docs/clones/spatialfiles-SPEC.md`（v0.1，565 行）压缩而来，是本仓库实现与验收的唯一范围依据；实现与本文冲突时，先回写本文再改代码。Spatial SDK 6.3.4 与 PICO OS 6（底层 Android 16）的真机行为优先于文档假设。
> 平台：PICO Space Pro（B3110，PICO OS 6）；Kotlin + PICO Spatial SDK 6.3.4 Spatial Compose；包名 `io.github.boulea7.spatialfiles`；桌面标签「空间文件柜」；产品代码与原创素材 Apache-2.0。
> 档期：2026-12-19 PICO Space Program 中国区交「空间双窗切片」；商店级 P0（WebDAV/FTP/SFTP、HTTP 传文件、NAS 自动发现与诊断向导）排 2027-02-01 Vibe Lab / Devpost。

## 1. 一句话

**SpatialFiles 是 PICO Space Pro 上的原生白色液态玻璃「空间文件柜」：W1 文件柜主窗（源导航与目录树、文件网格/列表）与 W2 预览/传输独立窗同屏，以注视+捏合为主、手柄射线与物理键盘等价，完成本地 SAF 与 U 盘文件的授权浏览和增删改查、SMB 中文表单连接 NAS、ZIP/图片/PDF/文本应用内预览，并一键承接 GazeDrop 投来的文件；核心免费开源、无网络也能完成本地主链路，不做把手机文件管理器拉伸成一块 2D 面板的做法。**

设计基调：白色液态玻璃（高不透明度冷白玻璃、同心圆角 32/22/16dp、冷蓝边缘光，令牌见 `app/src/main/kotlin/io/github/boulea7/spatialfiles/tokens/SpatialTokens.kt`）；默认简体中文、可即时切 English；可点区域热区 ≥60dp、相邻控件间距 ≥16dp、破坏性操作间隔 ≥24dp 且二次确认；**禁止黑色或深灰实色描边**（描边用白色/浅蓝玻璃高光或语义色）；**禁止用 emoji 充当图标**，界面图标用原创 VectorDrawable 或 CC0/宽松许可素材并在 `ASSET_CREDITS.md` 登记来源与许可。

## 2. 目标用户与场景

| 用户 | 典型场景 | 对应能力 |
| --- | --- | --- |
| PICO 玩家/重度用户 | 头显里找下载的影片、图片、ZIP；GazeDrop 从电脑投来文件后立刻打开；U 盘插头显拷文件 | GazeDrop 收件箱固定入口 + 分享直达；SAF 授权「下载」；USB 卷入口与拔盘提示；视频经 content:// 转交 OpenStereoPlayer/系统播放器 |
| 中文 NAS 用户（评论差评簇） | 家里路由器/家庭存储共享，想在头显浏览、下载大文件；不会填地址/共享名、键盘输不了中文、密码每次重填、连不上无人指导 | SMB 全中文表单（地址/共享名/用户名/密码/域/备注）、中文 IME、全角句点拦截、测试连接四情形中文建议、Keystore 加密存密码、进度/取消/重试 |
| 学生/创作者 | 毕设资料、课件 PDF、图片素材、数百条目的中文 ZIP 在头显内整理预览 | 分页大目录 + 中文搜索 + 排序；ZIP 中文编码列表/解压；图片双手缩放；PdfRenderer 逐页翻页；SAF 新建/重命名/删除/复制移动 |
| 赛事评委/开源用户 | 评审现场无 NAS/U 盘也能复现主链路；克隆仓库可构建 | 离线切片完整（本地/GazeDrop/ZIP/预览/双窗/双语）；关机 IP、错误密码两类错误建议不需服务器即可演示；Apache-2.0、构建文档与 JVM 单测齐全 |

核心场景闭环：① 首次授权「下载」→ 浏览/搜索/整理；② 插入 U 盘 → 浏览复制；③ 中文表单连 NAS → 浏览/下载/上传；④ W1 选文件 → W2 预览（图片缩放/PDF 翻页/ZIP 解压）；⑤ GazeDrop 投 JPEG/PDF → 收件箱或分享面板直达 W2；⑥ 视频点播放 → 拉起外部播放器。

## 3. 对标与差异化

只使用公开商店数据、评论、官网与 GitHub LICENSE/官方文档做功能层净室分析；**不反编译商业 APK，不复制对标应用的代码、图标、文案、素材**；对标名称仅出现在 `docs/` 调研与本规格，不进入 App 文案、资源与商店素材（IP 门禁扫描）。

| 维度 | AnExplorer VR Pro（PICO 国区买断 ¥99.9、划线 ¥198.9，Early Access；免费版国区推荐率约 63%） | SpatialFiles |
| --- | --- | --- |
| 空间形态 | 公开截图/商店标记与官网自述为「VR 空间中的 2D 面板」 | Spatial Compose 原生 W1+W2 双 Planar 窗同屏；眼手/手柄/键盘三通道等价 |
| 中文与 SMB | 机翻错误（全角句点地址等）；用户差评簇：无自动发现与填写指导、中文不能输入、密码不保存、连接失败无诊断 | 全量中英本地化；SMB 中文向导 + 字段示例 + 半角校验 + 错误码中文可执行建议；密码 Keystore 加密持久化 |
| 存储权限 | 1 星差评「不能删除文件和修改文件名」（分区存储授权闭环缺失）；Quest 版被指不支持 exFAT | SAF 树授权完整状态机（授权/持久化/失效重授/取消兜底）+ 增删改查全链路；USB FAT32/exFAT 真机矩阵 |
| 预览与收件 | 通用文件管理，无投件闭环 | ZIP（中文编码）/图片双手缩放/PDF 内置预览；GazeDrop 收件箱 + VIEW/SEND 直达；视频按 content:// 转交专用播放器 |
| 商业与许可 | 商店 6.x/VR Pro 为未开源现代版；同名开源上游 1hakr/AnExplorer 为 Apache-2.0 但冻结在 2018 年 v4.x，商标与图标不授权 | 核心免费开源 Apache-2.0、无账号/内购/广告/统计；独立名称、独立包名、原创图标与 UI |

评委可逐项对照的 v1.0 能力：本地目录浏览/排序/中文搜索；SAF 授权持久化与增删改查；U 盘入口与插拔；SMB2/3 手动连接、测试建议、凭据保存、双向传输进度；ZIP 列表解压；图片/PDF 预览；GazeDrop 收件与分享直达；视频外部转交；中英双语；双窗多窗；30 分钟稳定运行。WebDAV/FTP/SFTP、HTTP 传文件、NAS 自动发现与 NetSight 诊断向导为赛后 P0，v1.0 不留半成品入口。

## 4. 范围与版本决策

### 4.1 v1.0 参赛切片（2026-12-19 锁定，16 项）

1. **工程基线**：`applicationId/namespace=io.github.boulea7.spatialfiles`；Kotlin 2.1.20 + AGP 8.13.2 + JDK 21 + Gradle 8.13 wrapper；PICO Spatial BOM 6.3.4；`arm64-v8a`、`useLegacyPackaging=false`、16KB ELF 对齐；R1001 三层图标；`assembleDebug` 与 `testDebugUnitTest` 通过；`spatial-lint --strict` 0 error。
2. **空间双窗壳**：W1 主窗 + 固定 id `spatialfiles_preview` 的 W2；应用级 `FileCabinetController`（StateFlow 单例）统一持有源、目录、选中项、预览与传输状态；W2 反复开关 30 次后窗口数与 Compose 树不增长。
3. **SAF 授权闭环**：`ACTION_OPEN_DOCUMENT_TREE`（默认引导定位「下载」）+ `takePersistableUriPermission` 持久读写；授权失效/被撤销显示中文「重新授权」引导，不崩溃、不影响其他源。
4. **浏览检索**：DocumentFile/DocumentsContract 分页懒加载（每页 ≤200）；名称/修改时间/大小排序；文件名即时过滤；面包屑与目录返回栈；MVP 仅图片缩略图。
5. **增删改查**：新建文件夹、重命名、删除（二次确认并明示不可恢复）、复制/移动（IO 线程 + 进度 + 同名「自动重命名/覆盖/跳过」）；失败给完整中文原因且不丢数据。
6. **U 盘/USB**：源列表「U 盘/外接存储」经 SAF 选 ExternalStorageProvider 卷；监听 `UsbManager` 插拔与卷状态；拔出 2s 内状态变「已拔出」并禁用该源；FAT32 必测，exFAT 至少一台真机验证并回写。
7. **SMB 中文表单**：服务器地址、端口（默认 445）、共享名、用户名、密码、域（可选）、备注名；标签/提示/错误全中文；标准 TextField 支持系统中文 IME 与物理键盘；全角句点即时提示且不发起连接。
8. **测试连接与错误建议**：依次 TCP 连通 → SMB2/3 协商 → 认证 → 列共享/根目录；分步状态、超时（TCP 3s、协商认证 10s）、可取消；`SmbErrorAdvisor` 把关机/超时、认证失败、共享不存在、协商失败映射为中文可执行建议；JVM 单测覆盖映射表。
9. **SMB 浏览与凭据**：配置（含加密密码）持久化、下次一键连接；分页/面包屑/排序与本地一致；密码经 Android Keystore AES-256-GCM 加密存私有存储，私有目录 grep 不到明文。
10. **SMB 传输**：下载写入 `files/spatialfiles/transfers/`、上传选目标目录；W2 显示进度/速度/取消/失败重试；`Dispatchers.IO` + 每服务器单连接串行；100MB 以上文件进度连续、可取消，完成后 SHA-256 与源一致。
11. **ZIP 预览**：Apache Commons Compress 1.28.0 列条目（UTF-8 标志 + 无标志中文按 GBK 回退）、目录层级浏览、单条目提取到缓存后按类型打开；拒绝 `..` 路径穿越；加密 ZIP 明确提示「加密压缩包暂不支持」；≥500 条目不乱码。
12. **图片预览**：JPEG/PNG/WebP/GIF（首帧）/HEIC（按系统能力）；`ImageDecoder` 采样（长边 ≤4096、按视图降采样）+ Lru 缓存；裸手双手捏合缩放 0.5–4×、单手拖拽平移、双击复位、左右切换、文件名/分辨率/大小信息；手柄摇杆与键盘 `+/-/0/←/→` 等价。
13. **PDF 预览**：系统 `android.graphics.pdf.PdfRenderer` 逐页按 W2 宽度 2× 渲染；翻页（按钮/滑动/PageUp-Down）、缩放、页码总页数、懒渲染与页位图回收；30 页连翻 10 遍无位图泄漏。
14. **GazeDrop 闭环**：W1 首页固定「GazeDrop 收件箱」卡片，经 `EXTRA_INITIAL_URI` 定位 `Download/GazeDrop`（提供方不接受则正常打开并给手动路径提示）；Manifest 注册 `ACTION_VIEW`/`ACTION_SEND`（`image/*`、`application/pdf`、`application/zip`、`*/*`），从分享面板「用空间文件柜打开」解析 content URI 直达 W2，冷/热启动均处理。
15. **类型路由与矩阵转交**：图片/PDF/ZIP/文本走内置预览；视频/音频（mp4/mkv/mov/mp3 等）经 FileProvider 或 SAF 持久 URI 生成 `content://` + 读授权发 `ACTION_VIEW`，优先 OpenStereoPlayer、无匹配弹系统选择器；其他类型「用其他应用打开」；SpatialFiles 不实现视频解码。
16. **双语、持久化与交付**：中文（默认）/English 字符串表 + 语言 StateFlow 即时切换（不重建 Activity），键齐全性有测试保证；`settings.json`/`servers.json` 原子写 + `.bak`；交付 Apache-2.0 LICENSE、README、THIRD_PARTY_NOTICES、`docs/PRIVACY.md`、R1001 图标、两套海报、<3 分钟真机实录、30 分钟 soak 报告；`testDebugUnitTest` 全绿。

### 4.2 SMB 与 INTERNET 权限决策（理由与隐私说明）

完整规格把 SMB 列为 v1.0 第 7–10 项，因此 **v1.0 Manifest 声明 `android.permission.INTERNET`**：

- **权限理由**：smbj 经 TCP 445 连接用户在中文表单中亲手填写的局域网 SMB2/3 主机，完成协商、认证、列目录与文件读写；这是文件柜核心功能之一，没有 INTERNET 则 SMB 链路不可用。`ACCESS_NETWORK_STATE`（普通权限）可选声明，用于判断 Wi-Fi/网络状态以支撑「检查同一 Wi-Fi、AP 隔离、防火墙」建议；不声明则诊断降级为纯错误码映射，不影响连接。
- **隐私说明**：所有网络连接只发往用户自填的局域网主机，代码与依赖中不存在任何厂商云端点、统计、崩溃上报或广告 SDK（门禁扫描 Firebase/Bugly/Sentry/Umeng/OkHttp 等关键字）；SMB 密码经 Android Keystore AES/GCM 加密存入私有 `servers.json`，仅在建立连接时于 IO 线程内存解密，不写日志、不进 StateFlow 持久状态、不进异常消息；无账号、无云同步、无第三方中继。隐私政策 `docs/PRIVACY.md`（中英双版）逐项写明收集项、存储位置、网络去向、SAF 授权范围与撤回路径。
- **回退闸门**：Day5（SMB 最大技术风险点）若中文表单 + 连接主链路当日未打通，SMB 整体顺延 **v1.1**：v1.0 不出现 SMB 入口，Manifest 移除 `INTERNET` 与 `ACCESS_NETWORK_STATE`，其余 15 项（本地/USB/GazeDrop/ZIP/图片/PDF/双窗/双语/soak）构成完整无网络参赛切片。除 SMB 外，任何功能都不申请网络权限。

> **执行记录（2026-12-04，评审批次落地）：§4.2 回退闸门已触发并执行。** 离线构建闸门（`--offline`）的 Gradle 缓存中没有 smbj 0.14.0 及其传递依赖，无法在不破坏离线验收的前提下接入真实 SMB 客户端；按上述闸门把 SMB 整体顺延 v1.1。实际落地：
> 1. `AndroidManifest.xml` 不声明 `INTERNET` / `ACCESS_NETWORK_STATE`，合并清单经核验无网络权限（仅 androidx 自动生成的 `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`）；
> 2. 生产导航移除 SMB 入口（首启引导与 SourceRail 的「添加服务器」行、默认 SMB 来源运行时），v1.0 海报/简介/隐私文案只宣传 SAF / USB / GazeDrop / 预览 / 双语范围；
> 3. SMB 离线基础代码全部保留并加固：`SmbFormScreen` / `FormCard` / `SmbErrorAdvisor` / `SmbFormValidator` / `ServerStore` / `CredentialCipher`、控制器测试与 Roborazzi 截图（表单、全角拦截、建议卡、已保存服务器），新增测试覆盖测试协程取消 / 路由离开取消后不回填结果（评审 #10）与主按钮 busy 时不再兼任取消（评审 #6）；
> 4. `docs/PRIVACY.md` 中英双版写明 v1.0 无网络权限与 v1.1 SMB 的权限理由 / Keystore 凭据计划；`vibelab.yaml` 描述与版本说明同步该范围；
> 5. 真实本地主链路在本批次接通：`FileSource` 端口 + `SafFileSource`（DocumentFile）+ `SourceStore`（sources.json）+ `takePersistableUriPermission` 重启恢复，替代纯夹具来源（评审 #11/#14）。
>
> v1.1 恢复 SMB 时按本节原方案接入 smbj、声明 INTERNET 并更新隐私政策与权限表。

## 5. 核心体验流程（注视 + 捏合，逐步界面状态）

输入总原则：系统 InteractionKit 把注视映射为面板 hover 高亮（**hover 零震动、零音效、不触发动作**）；裸手捏合 = 点击/确认；长按捏合约 350ms（带进度环）= 拖拽起手或上下文菜单；双手同时捏合并改变两手间距 = 缩放；单手捏合拖拽 = 平移/拖文件。每条流程均有手柄射线+扳机与物理键盘等价路径（映射表见 §9）。

**F1 首次启动与本地授权闭环**

1. 冷启动：`SpatialFilesApplication` 初始化 Controller，IO 线程加载 settings/servers；W1 首帧即显示源导航与空态引导卡「授权访问头显里的文件」，不依赖任何存储权限即可渲染。
2. 注视「选择文件夹」（hover 高亮）→ 捏合 → 拉起系统 SAF `ACTION_OPEN_DOCUMENT_TREE`；引导文案预先说明「选择『下载』或你存放文件的文件夹；SpatialFiles 只能访问你授权的文件夹」。
3. 用户在系统选择器选「下载」（或 U 盘卷）→ 返回 W1：源导航该项变为「已授权」并显示容量/文件数，列表分页显示真实文件，面包屑为「下载」。
4. 授权失效（持久授权被系统回收或提供方变化）：访问抛 `SecurityException` → 该源顶部出现「需要重新授权」状态条 +「重新选择文件夹」按钮；不崩溃、不影响其他源与 W2。
5. 拒绝/取消选择器：首启引导在主按钮下方显示行内恢复提示（`guideCancelledInline`，WarnInk），只给两条出路——重新点「选择文件夹」（选择器以 `SafPickerUris.PRIMARY_DOWNLOAD_TREE_URI` 初始定位主存储「下载」树），或在授权前用系统分享把文件发给空间文件柜直接预览；不弹权限恐吓框；本期不申请 `MANAGE_EXTERNAL_STORAGE`。GazeDrop 收件箱不是首启独立出路：它是授权「下载」后由约定目录 `Download/GazeDrop` 自动追加的来源（`onSafTreeResult` 派生）；无 Download 授权时 `hydrateProductionSources(emptyList())` 不再挂 treeUri=null 的 GazeDrop 死路来源。NAS/SMB 连接顺延 v1.1，v1.0 来源栏尾部保留一条不可点的「NAS / SMB · 计划在 v1.1 支持」弱提示（`navSmbComing`），设置入口统一为顶栏齿轮（来源栏底部不再重复放置设置行），SMB 表单 / 校验 / 诊断代码保留为 v1.1 基础。

**F2 浏览与文件操作**

1. 注视列表项出现 hover 高亮；捏合点目录进入（面包屑与返回栈同步），捏合点文件按类型路由（内置预览或外部转交）；手柄/键盘等价。
2. 捏合拖拽列表或滚动条滚动，接近底部预取下一页；切换排序、输入搜索词时列表即时重算（搜索为文件名即时过滤）。
3. 长按捏合（进度环满）或右键/菜单键打开上下文菜单：打开、预览、重命名、删除、复制到…、移动到…、上传到 NAS（仅有 SMB 源时）、查看信息（大小/类型/修改时间/来源）。
4. 重命名：W1 内对话框，≥60dp 输入框自动聚焦并选中旧名主干，中文 IME 可输入；非法字符（`/ \ : * ? " < > |` 与控制字符）前端拦截并提示；经 `renameDocument` 执行成功后刷新。
5. 删除：二次确认对话框明示「将从设备上永久删除，不进回收站」；确认后 IO 执行 `deleteDocument`；成功短触觉 + 列表移除；失败显示中文原因（只读提供方/空间不足/占用/权限）。
6. 复制/移动：选目标源与目录（同授权树或已授权树之间；跨源走字节流复制 + 进度），任务进 W2 传输列表；同名策略「自动重命名 / 覆盖（二次确认）/ 跳过」。

**F3 SMB 中文连接（核心差评闭环）**

1. W1 源导航「NAS / SMB」→「添加服务器」进入 W1 内表单路由（Composable，非新窗口）；顶部三步图示：① 看 NAS 地址 ② 填共享名 ③ 填账号密码。
2. 字段顺序：服务器地址（实时校验 IPv4/主机名；检测全角 `。` 立即提示「地址里的句点应为英文半角 `.`」并提供一键替换）、端口默认 445、共享名（表单期文本 + 示例 `share`/`公共`，连接成功后可勾选）、用户名、密码（密文 + 显示切换）、域可选、备注名默认取地址。
3. 捏合「测试连接」：按钮转 busy，W1 内联分步状态「正在连接 `<private-ip>:445`… → 正在验证账号… → 正在读取共享…」；每步超时可取消。
4. 成功：显示「连接成功，发现 N 个共享」并列出共享供勾选默认进入；「保存」后配置加密入库，源导航出现该服务器（备注名 + 在线状态点）。
5. 失败：`SmbErrorAdvisor` 映射为完整中文句子 + 下一步按钮（超时→确认同 Wi-Fi/AP 隔离/防火墙，已装 NetSight 可跳诊断；认证失败→核对用户名密码；共享不存在→核对共享名大小写；协商失败→确认服务器启用 SMB2/3）；表单内容保留，不清空密码以外字段。
6. 已保存服务器点按即后台直连；失败回表单并带错误建议；密码仅连接时解密到内存，不写日志。

**F4 W2 预览与双手缩放**

1. W1 点图片/PDF/ZIP → Controller 设 `previewItem` 并打开/聚焦固定 id W2；W2 未开则按固定 id 路由创建，已开则前置并换内容。
2. 图片：进入即按 W2 尺寸采样解码；双手捏合点间距变化以中点为锚映射缩放（0.5–4×，边界阻尼）；单手捏合拖拽平移；注视底部工具条（放大/缩小/复位/上一张/下一张/旋转 90°/信息）捏合操作；双击复位；手柄扳机拖拽平移、摇杆上下缩放；键盘 `+/-/0`、`←/→`。
3. PDF：IO 打开 PdfRenderer，默认适应宽度逐页渲染；翻页有按钮/滑动/PageUp-Down；缩放后可平移；离开页面回收该页位图；渲染失败（损坏/加密）显示「无法渲染此 PDF」与「用其他应用打开」。
4. ZIP：条目树（文件夹可展开）+ 顶部「全部解压到…」（选 SAF 目标目录）与单条目「预览/提取」；提取到 `cache/zip/<id>/` 后按类型走图片/PDF/文本预览；编码错误条目标记但不中断整包。
5. 预览切换或 W2 关闭时，旧位图与 PdfRenderer 在 `DisposableEffect` 中 close 释放。

**F5 GazeDrop 收件直达**

1. 路径 A（收件箱入口）：W1 首页「GazeDrop 收件箱」卡片显示 `Downloads/GazeDrop` 内文件数（SAF 查询失败则不显示数字）；点入以 `EXTRA_INITIAL_URI` 定位该树，提供方不接受初始 URI 则正常打开并在 W1 显示手动路径提示「请进入 下载 / GazeDrop」；文件带 GazeDrop 来源标记与接收时间。
2. 路径 B（分享直达）：GazeDrop 或系统文件/相册「分享 → 空间文件柜」→ `SpatialFilesActivity`（`singleTask`）解析 `ACTION_SEND`/`ACTION_VIEW` 的 content URI → 取得显示名/类型/大小 → 按类型进 W2 预览；App 未运行时 `onCreate` 处理首次 intent。
3. 路径 C（可选跳转）：GazeDrop 收件完成页若有「用空间文件柜打开」约定入口（VIEW intent/包名探测，无构建依赖），已安装则拉起。
4. 收件文件不被移动/删除：SpatialFiles 只读 `Downloads/GazeDrop`；预览大文件按需复制到私有缓存，原文件不动。

**F6 跨窗拖放与矩阵转交**

1. W1 长按文件卡片起拖：卡片跟随射线/手部位置并显示拖拽阴影；拖到 W2 窗口区域时 W2 出现落点高亮（「松手预览」）；松手 → W2 打开该文件（等价于点按；SDK 原生跨窗 DnD 能力以真机验证为准，此语义保证确定可用，不作为硬依赖）。
2. 拖到 W1 内传输落点或菜单「下载到本机/上传到 NAS」→ 建传输任务。
3. 「播放」动作（视频/音频）：经 FileProvider（`cache/shared/`、`files/transfers/`）或 SAF 持久 URI 生成 `content://` 并加 `FLAG_GRANT_READ_URI_PERMISSION`，发 `ACTION_VIEW`；优先解析 OpenStereoPlayer，否则系统选择器；不内置解码器。
4. SMB 表单错误建议与 W2 传输失败卡提供「用 NetSight 诊断」→ 探测 `dev.netsight.mr` 并发约定 Intent；未安装则显示 Wi-Fi/IP/端口/防火墙自查清单。

**F7 传输任务与后台可见性**

W2 下半部「传输」列表：每项显示文件名、方向（下载/上传）、进度条、百分比、速度、状态（排队/进行中/完成/失败/已取消）与取消按钮；全局并发上限 2，同一 SMB 服务器单连接串行。传输由应用级 `TransferManager`（应用 Scope）承担，W1/W2 切换与摘下头显导致 Activity STOPPED 均不中断当前任务，进度经 StateFlow 在回到 W2 时恢复；失败可重试（MVP 不做断点续传，整文件重传，重试前清理 `*.part`）；完成给短触觉与状态行。MVP 不做前台服务与通知（赛后商店版补 `foregroundServiceType=dataSync`）。

## 6. 窗口结构与多窗口

| 表面 | 形态 / id | 默认尺寸 | 职责 | 生命周期 |
| --- | --- | --- | --- | --- |
| W1 文件柜主窗 | Manifest meta `MainPlanarWindow`，style=1（Form.Planar） | 目标 1280×800dp，可缩放/移动（脚手架当前 1120×680，实现按规格与真机联调回写） | 源导航（本地/GazeDrop/USB/SMB）、目录列表/网格、面包屑、搜索排序、上下文菜单、SMB 表单与设置路由 | 进程级，Launcher 启动即建；根页 Back = 退出应用 |
| W2 预览/传输窗 | 独立 `WindowContainer`，固定 id `spatialfiles_preview` | 920×780dp，最小 560×560，可拖到 W1 右侧 | 上半图片/PDF/ZIP/文本预览与双手缩放；下半传输任务列表；拖拽落点 | 由 W1 动作按需幂等打开；可独立关闭；固定 id 路由，禁止每次点击 new 容器 |
| SMB 表单 / 设置 | W1 内 Compose 路由 | 随 W1 | 中文连接表单、测试状态、错误建议、语言/无障碍/关于许可 | W1 内导航栈，Back 回源列表 |
| 系统 SAF 选择器 / 系统设置 / 外部 App | 系统 Activity / 外部应用窗口 | 系统样式 | 目录与 USB 授权、授权撤销页；GazeDrop、OpenStereoPlayer、NetSight | 经 launcher/Intent 拉起，返回后从 Controller 状态恢复 |

拓扑：`SpatialFilesApplication → FileCabinetController（SupervisorJob + Main.immediate，StateFlow）→ SourceRegistry / BrowseSession / PreviewSession / TransferManager / ServerStore + SettingsStore`；文件操作经 `FileSource` 接口分发（`SafSource`、`GazeDropSource`、`UsbSafSource`、`SmbSource`）。**W1 是唯一导航根**：源切换、目录下钻、SMB 表单、设置都是 W1 内路由，不为此开第三窗口；**W2 是唯一第二窗口**，预览与传输共用，关闭只清预览资源与焦点、不销毁 Controller。Space Program 的多窗口要求由 **W1 + W2 两个独立 Planar 窗口在 Shared Space 同屏**满足：评委可在 W1 浏览 NAS 目录的同时在 W2 看图片/PDF 或传输进度。窗口尺寸/位置记忆到 settings.json。

生命周期规则：两窗只 collect Controller 状态并发 intent，Composable 禁止自建文件状态；SMB 连接对象按服务器 id 缓存于 SourceRegistry；Activity `configChanges` 覆盖全部配置变化不重建；`OnBackInvokedCallback` 拦截手柄 B/Y 与系统返回——W1 按路由栈回退、根页退出，W2 打开时 Back 先关 W2；SAF/系统设置/外部 App 返回后恢复当前源、目录与滚动位置（列表 key 与分页缓存保留）；W2 开关 30 次后 `dumpsys window`/`dumpsys activity` 窗口与 Activity 数、Compose 树、`/proc/<pid>/fd`（稳态 <300）恒定。

## 7. 架构、数据模型与持久化

技术选型：原生 Kotlin + Spatial Compose 6.3.4（不选 WebSpatial——SAF 树授权、USB、smbj、PdfRenderer、ImageDecoder、Keystore、FileProvider 均可 JVM/Android 直达，且矩阵壳、令牌、触觉/i18n 模式已验证编译与装机）。分层依赖方向 `platform → ui → app(controller) → domain/data`；`domain` 为纯 Kotlin（FileEntry、SourceKind、SortOrder、SmbError、PathUtils、ZipNameCodec、表单校验），可 JVM 单测；UI 只认 `FileSource` 与 `FileEntry`，不直接碰 DocumentsContract 或 smbj。关键接口：

```kotlin
interface FileSource {
    val kind: SourceKind
    suspend fun list(dir: FilePath): Page<FileEntry>
    suspend fun stat(entry: FileEntry): FileInfo
    suspend fun createDir(parent: FilePath, name: String)
    suspend fun rename(entry: FileEntry, newName: String)
    suspend fun delete(entry: FileEntry)
    suspend fun copyTo(src: FileEntry, dst: FilePath, onProgress: (Long, Long) -> Unit)
    fun openRead(entry: FileEntry): InputStream
}
```

数据模型：`FileEntry(id, name, path, kind[文件/目录], sizeBytes, modifiedEpochMs, mimeHint, sourceKind, canRead, canWrite)`；源配置为密封类型——LocalTree（treeUri）、GazeDrop（预设 `Download/GazeDrop`）、UsbVolume（卷 UUID + 插拔状态）、SmbServer（见下）；`TransferTask(id, direction, sourceRef, targetRef, bytesTotal, bytesDone, speedBps, state, errorCode, createdAtEpochMs)`，状态机 排队/进行中/完成/失败/已取消。

持久化根 `context.filesDir/spatialfiles/`：

- `settings.json`：`schemaVersion=1`、语言（`zh-CN`/`en`）、W1/W2 窗口尺寸与位置、无障碍开关（降低透明度、字号档位、减弱动效、触觉/音效）、传输并发上限（固定 2）。
- `servers.json`：服务器配置数组，每项 `{ id, remark, host, port, share, username, domain, encryptedPassword:{ivBase64,ciphertextBase64}, createdAtEpochMs, lastConnectedAtEpochMs }`；**不存明文密码**。
- `transfers/`（下载文件与 `*.part` 临时名，完成后 rename）、`cache/zip/<id>/`（解压条目）、`cache/thumb/`（≤64 张 320px 缩略图）、`cache/shared/`（交外部播放器的文件桥）。
- 写入统一走原子写：`*.tmp` → fsync → rename，每次成功写保留 `.bak`；读取顺序主文件 → `.bak` → 坏文件改名 `*.corrupt-<ts>` 隔离并以默认状态启动，不崩溃；`schemaVersion` 预留迁移链并有 JVM 测试。
- 密码加密 `KeystoreCipher`：主密钥为 Android Keystore 内 AES-256-GCM（不设用户认证要求，避免每次连接弹认证）；每条密码随机 12 字节 IV，IV 与密文存 servers.json；设备无 Keystore 时该服务器标记「凭据不可用，请重新输入」，不降级明文。`android:allowBackup="false"`；SAF 授权 URI 由系统持有，清数据后需重新授权（F1 状态机覆盖）。
- 线程与性能预算：SAF 游标/复制、smbj 阻塞调用、Commons Compress、PdfRenderer、图片解码全部在 `Dispatchers.IO` 或单线程 executor，主线程零网络/零文件 IO；传输流式复制（8–64KB 缓冲）不整文件入内存；hover 路径不加载资源。目标：冷启动到 W1 可交互 ≤3s；2000+ 文件滚动稳态 ≥80fps；SMB 复用连接首屏 ≤2s（局域网）；6000×4000 JPEG 采样解码 ≤400ms 不 OOM；30 页 PDF 首页 ≤800ms；ZIP 500 条目列表 ≤1s；APK ≤90MB（arm64-only、MVP 无 .so）；PSS 稳态目标 ≤650MB、红线 900MB，soak 末 10 分钟均值较第 5–10 分钟增长 <20%。

## 8. 音频与触觉

沿用模板已落地的 `spatial/SpatialHapticFeedback.kt` 与 `spatial/SpatialAudioCuePlayer.kt`（基于 Spatial SDK 6.3.4 `LocalHandControllerHaptic` 与 `AudioResource`/`LocalAudioEffectPlayer`；在非头显 JVM/预览环境捕获异常静默降级）：

- **零 hover 震动红线**：`ZeroHoverBuzzHapticConfiguration` 将 hover、默认 press、step、none 全部设为 `None`，注视扫过与手柄射线划过不产生马达疲劳。
- 触觉只在刻意提交时触发一次短脉冲：捏合确认 18ms/180Hz（level 45）、普通选择 14ms/220Hz（level 32）、破坏性删除确认 28ms/120Hz（level 68，更强但仍短促）；拖拽起手、传输完成、删除成功/失败各给一次同类短触觉；SDK 不可用或系统关闭触觉时静默。
- 音频：仅一个短促 UI 确认音 `app/src/main/assets/audio/spatial_commit_cue.wav`（模板内置），经 `AudioResource` 预载（mixerGroup `ui_cues`、非环境声、不循环）与系统空间音效双通道；**无背景音乐、无语音、无连续音效**；音频与触觉在设置中各有开关，默认开启；hover 不发声。
- 关键信息不只依赖音频/触觉：每个反馈都有视觉状态（hover 高亮、进度环、状态行、对话框、成功/失败文案）。

## 9. 无障碍与中英双语

- **语言**：默认简体中文；全部用户可见文案集中在 `i18n/FilesCopy` 字符串表（zh/en 字段一一对应，`I18nCompletenessTest` 保证键齐全与参数占位符一致，并扫描确认中文文案只出现在字符串表与 `res/values*`）；设置中一键切换，语言 StateFlow 即时生效、不重建 Activity；`res/values-zh-rCN/strings.xml` 与 `res/values-en/strings.xml` 同步；文本字段调起系统 IME，支持中文拼音与物理键盘。
- **降低透明度**：设置开关开启后，所有玻璃表面渲染为近不透明实白（令牌默认 `GlassWindow=0xF8FFFFFF` 高基线，并有实底分支），服务低视力与强光环境；截图回归覆盖 zh/en × 标准/大字号 × 透明/实底矩阵。
- **大字号**：字号档位 标准/大/特大（正文以 ≥17sp Medium 为基线，大档约 1.15×、特大约 1.3×）；布局使用 `sp` 与可换行约束，中文按中文断行规则排版，禁止固定高度截断；正文与背景对比度 ≥4.5:1（`TextPrimary #1F2430` 置于白玻璃）。海报/截图管线 `tools/make_poster.py` 已内置对比度与中文断行处理，UI 与物料同标准。
- **触控与焦点**：可点区域 ≥60dp、相邻控件间距 ≥16dp、破坏性操作间隔 ≥24dp；键盘焦点环可见；状态不仅靠颜色表达（在线点同时有文字/图标）。
- **三通道等价映射**：

| 操作 | 裸手眼手 | 手柄 | 物理键盘 |
| --- | --- | --- | --- |
| 选中/打开/按钮 | 注视 hover + 捏合 | 射线指向 + 扳机 | Tab 遍历焦点 + Enter/Space |
| 滚动列表 | 捏合拖拽列表/滚动条 | 射线拖拽 / 摇杆 | ↑↓ / PageUp / PageDown |
| 拖拽文件 | 长按捏合起拖 → 移动 → 松手 | 扳机按住拖拽 | 上下文菜单（复制/移动项）替代 |
| 图片缩放 | 双手捏合间距 | 摇杆上下 / 缩放按钮 | `+` / `-` / `0` |
| 重命名/表单输入 | 捏合输入框 → 系统 IME（中文） | 射线点字段 | 物理键盘 + 中文 IME；`F2` 重命名 |
| 删除 | 菜单 → 确认对话框捏合 | 菜单 → 确认 | `Delete` → Enter 确认 |
| 返回/关窗 | 返回按钮 / 系统手势 | Y/B（OnBackInvoked 拦截） | `Esc` |
| 聚焦搜索 | 捏合搜索框 | 射线点搜索框 | `Ctrl+F` |
| 语言切换 | W1 顶部「EN / 中」 | 射线点按钮 | Tab + Enter |

- 其他：提供「减弱动效」开关（关闭弹簧/缩放过渡，保留状态变化）；错误均为中文完整句子并给出下一步；不使用 emoji 作为功能图标，图标统一线性 VectorDrawable，描边不使用黑色/深灰实色。

## 10. 权限、隐私与网络边界

| 权限 / 声明 | 用途 | 授予与影响 |
| --- | --- | --- |
| `android.permission.INTERNET` | smbj 连接用户自填 NAS（TCP 445）；仅 v1.0 含 SMB 时声明 | 普通权限，安装即有、无运行时弹窗；SMB 步骤缺失时报「网络不可用」；SMB 回退 v1.1 时移除 |
| `ACCESS_NETWORK_STATE`（可选） | 判断 Wi-Fi/网络状态，支撑同 Wi-Fi/AP 隔离建议 | 普通权限；不声明则诊断降级为错误码映射 |
| `android.hardware.usb.host` feature（`required="false"`） | 枚举/监听 USB 插拔与卷状态 | U 盘读写经系统 StorageProvider（vold）+ SAF，App 不直接打开 USB 设备、不调 `UsbManager.requestPermission`；无 USB 不影响安装 |
| FileProvider（authority `io.github.boulea7.spatialfiles.fileprovider`） | 把 `cache/shared/`、`files/transfers/` 内文件以 `content://` + 临时读授权交给外部播放器 | 组件声明无运行时权限；`file_paths.xml` 只暴露这两个子目录，不暴露根路径 |
| `READ/WRITE_EXTERNAL_STORAGE`、`MANAGE_EXTERNAL_STORAGE` | **均不声明** | 本地与 USB 全走 SAF 树授权 + 持久 URI；赛后若真机矩阵证明 SAF 无法覆盖（特定 NTFS/读卡器、万级批量性能），再以文件管理器核心功能为由申请并在商店问卷如实说明、保留 SAF 默认路径 |
| 相机 / 麦克风 / 位置 / 通讯录 / 电话 | **不声明** | 不取相机帧、不录音、不定位、不读联系人 |
| `com.picovr.permission.SPATIAL_DATA` | **不声明** | 只有 Planar 窗口与面板交互，不处理平面/锚点/手部跟踪数据；注视/捏合由 Spatial SDK 输入通道提供 |
| `FOREGROUND_SERVICE`、`POST_NOTIFICATIONS` | **MVP 不声明** | 传输由应用级协程在进程存活期完成；赛后补 dataSync 前台服务与通知时再申请 |

隐私与数据流向：本地文件（SAF 授权树、`Downloads/GazeDrop`、USB 卷）读写经系统 DocumentsProvider 在本机完成，App 不上传文件名或内容；SMB 字节只在头显与用户填写的 NAS 之间直连，无第三方中继；不连接 GazeDrop/NetSight 的守护进程或端口、不读其配对数据，只依赖 `Downloads/GazeDrop` 落盘约定与 VIEW/SEND Intent；无账号、无云同步、无统计、无崩溃上报、无广告、无内购；`allowBackup="false"`；公开仓与参赛物料不含真实姓名、手机号、邮箱、序列号、内网地址（演示夹具统一用 `<private-ip>`、`share`、`demo` 与原创测试文件）；`docs/PRIVACY.md` 中英双版并发布 GitHub Pages 供商店隐私问卷填写。`dumpsys package` 权限列表必须与本表一致，新增权限先改本表与隐私政策再改 Manifest。

**无网络可用验收**：飞行模式（或关闭 Wi-Fi）下，冷启动、SAF 浏览与增删改查、已授权 USB 卷、GazeDrop 收件箱（文件已在本机）、ZIP/图片/PDF/文本预览、语言切换、无障碍开关、设置与双窗开关全部正常；仅 SMB 连接与传输不可用，表单/测试连接给出「网络不可用，请检查 Wi-Fi」中文提示且不崩溃、不 ANR。

## 11. 明确不做的范围（v1.0 不得留半成品入口）

- NAS 自动发现（mDNS/WS-Discovery/SSDP）、NetSight 诊断向导、品牌 NAS 图文引导（赛后 P0；预留 `NasDiagnostics` 接口；复用 NetSight MIT 发现代码须保留 LICENSE/NOTICE）。
- WebDAV/FTP/SFTP 连接、浏览器 HTTP 传文件服务（赛后 P0；候选 OkHttp Apache-2.0、Commons Net Apache-2.0、jsch BSD-3、NanoHTTPD BSD-3，引入时走版本锁定与许可台账）。
- RAR/7z 解压、加密 ZIP 写入、PDF 批注/表单、内置文本编辑器、百度/115/阿里云盘等云盘直连。
- 视频/音频解码播放、DLNA 投屏、SMB1（jcifs-ng 为 LGPL-2.1，仅赛后真机证明老设备必需时以未修改依赖 + NOTICE 的独立模块评估）。
- 账号、云同步、统计 SDK、崩溃上报、广告、内购与不可退 IAP。
- 申请 `MANAGE_EXTERNAL_STORAGE` 与传统存储权限；MVP 不做前台服务与通知。
- 反编译或下载解包 AnExplorer 等商业 APK、提取其资源；不引入任何 GPL/AGPL 代码（Alist AGPL-3.0、Termux GPL-3.0、ntfs-3g GPL-2.0 等）。
- 不在本仓实现 GazeDrop/NetSight/OpenStereoPlayer 的功能；与矩阵各仓独立、无构建依赖，只通过目录约定与 Intent 边界联动。

## 12. 验收清单

构建与测试（本机 JDK21；云端 JDK17 同命令换 `temurin-17`）：

```sh
JAVA_HOME=$HOME/.local/share/mise/installs/java/temurin-21 \
ANDROID_HOME=$HOME/Library/Android/sdk ./gradlew --offline assembleDebug testDebugUnitTest
# 静态门禁（spatial-lint 随 Day1 从 vibelab-starter/kit 复制到 tools/spatial-lint）：
node tools/spatial-lint/cli.mjs --strict .
```

功能验收（逐条可在 Space Pro 真机或 JVM 测试判定）：

- [ ] 全新安装冷启动 ≤3s 进入 W1，可退出、可恢复；`spatial-lint --strict` 0 error；`testDebugUnitTest` 全绿（PathUtils/非法字符与全角句点、SmbFormValidator、SmbErrorAdvisor 映射、ZipNameCodec 中文编码与穿越、ServerStore 原子写/损坏回退、TransferManager 状态机与并发、TypeRouter、I18n 键齐全、分页过滤）。
- [ ] W1+W2 在 Shared Space 同屏操作；W2 固定 id 幂等路由，开关 30 次后窗口数、Compose 树、FD 数不增长。
- [ ] SAF：授权「下载」后浏览真实目录；杀进程重进持久授权仍在；系统设置撤销授权后显示中文重授引导且不崩溃；选择器取消有三条出路。
- [ ] 2000+ 文件目录滚动 ≥80fps；中文文件名搜索命中正确；排序三态、面包屑与返回栈一致；分页无重复无遗漏。
- [ ] 测试目录完成「新建文件夹 → 重命名（中文名 + 非法字符拦截）→ 复制 → 移动 → 删除（确认对话框）」全链路，操作后列表即时刷新；失败有中文原因且不丢数据。
- [ ] FAT32 U 盘浏览/复制/预览通过；拔出 2s 内状态变「已拔出」并禁用源、不崩溃；exFAT 至少一台真机结果回写。
- [ ] SMB：真实服务器（macOS 文件共享 SMB3 或路由器 Samba SMB2，含中文共享名）中文表单连接成功、中文 IME 可输入；全角句点即时拦截不发起连接；关机 IP/错误密码/错误共享名/正常服务器四情形中文建议正确；杀进程后服务器列表与备注保留、Keystore 凭据可解密一键重连；`run-as`/grep 私有目录无明文密码；100MB 下载进度连续、可取消、完成后 SHA-256 一致，上传后服务器侧大小一致。
- [ ] ZIP：含中文文件名、≥500 条目列表正确不乱码；提取其中 JPEG/PDF 可在 W2 预览；加密包提示不支持；路径穿越条目拒绝。
- [ ] 图片：6000×4000 大图不 OOM；双手缩放跟手无明显延迟；连切 50 张 PSS 波动 <100MB、无 Bitmap 泄漏；手柄与键盘等价操作可用。
- [ ] PDF：30 页可连续翻页、文字清晰，来回翻 10 遍无位图泄漏告警；页码/缩放/回收正常；损坏文件有错误态与外部打开入口。
- [ ] GazeDrop：用 GazeDrop 从电脑实投 1 张 JPEG + 1 个 PDF 到 `Downloads/GazeDrop`，收件箱一键打开；分享面板冷/热启动直达预览；对 mp4 点「播放」拉起 OpenStereoPlayer 或系统选择器并带上文件 URI。
- [ ] zh/en 即时切换无重建、无缺键；大字号与降低透明度下 SMB 表单和 W2 传输列表无截断/重叠、对比度达标；裸手/手柄/键盘+中文 IME 三通道各走通主流程；可点区域 ≥60dp；无 emoji 图标、无黑色/深灰实色描边。
- [ ] `dumpsys package` 权限列表与 §10 一致（INTERNET 理由与隐私说明齐备）；`docs/PRIVACY.md` 就绪；IP/secret/许可三道门禁通过；公开仓内无真实姓名、联系方式、序列号与内网地址。

稳定性与离线（大赛准入硬项）：

- [ ] **30 分钟连续运行不崩**：按 soak 脚本循环 6 轮（每轮 4–6 分钟）——大目录快速滚动与排序/中文搜索；SAF CRUD 全链路 + 至少 2 轮授权撤销/重授演练；USB 插拔累计 ≥6 次；SMB 四错误情形 + 正常浏览 + 100MB 下载（中途取消再整文件重试）+ 上传并校验；ZIP 提取、50 张图片切换与双手缩放、30 页 PDF 来回 10 遍；W2 开关全程 ≥30 次；GazeDrop 三路径各成功一次；每轮切换中英与无障碍开关、跨窗拖放语义 2 次；第 3/6 轮末 force-stop 冷启动核对 JSON 与凭据恢复。每 5 分钟采样 meminfo/gfxinfo/thermalservice/thermal_zone/窗口数/logcat。通过标准：**0 崩溃、0 ANR、0 卡死**；进程除演练外存活；窗口/FD 不增长；PSS 第 5 分钟后稳态、末 10 分钟均值较第 5–10 分钟增长 <20% 无单调泄漏；滚动/缩放稳态 ≥80fps、Janky <5%；热状态无 THROTTLING/SEVERE/CRITICAL 且温度曲线趋平；报告写入 `docs/soak-spatialfiles-<date>.md`（设备序列号脱敏）。
- [ ] **无网络可用**：飞行模式下 §10 所列本地链路全部可用，SMB 优雅降级并给中文提示。
- [ ] 参赛物料：<3 分钟真机实录（前 15 秒必须 W1+W2 双窗同屏与 SMB 中文表单）、soak 报告、中英简介、2560×1440 宽海报与 1024² 方海报、1–7 张 2560×1440 详情图、1024×1024 参赛图标与 R1001 三层资源；物料无对标名/商标/个人信息。

## 13. 工程与物料约定（沿用模板）

- **JVM 真实界面截图**：沿用模板管线 `./gradlew :app:recordStoreScreens`（Robolectric NATIVE 图形 + Roborazzi，任务定义在 `app/build.gradle.kts`，测试在 `app/src/test/kotlin/.../screenshot/`），把真实 Compose 界面渲染到 `store/screens/real-*.png`（含 zh/en、降低透明度实底等矩阵）；UI 重构后必须重跑，`store/` 海报与详情图由 `tools/make_poster.py` 优先合成真实截图。
- **海报与图标管线**：`tools/make_poster.py`（含 `tools/test_make_poster.py`）保证海报尺寸、文件大小、对比度与中文断行；`tools/make_icon.py`（含 `tools/test_make_icon.py`）从单卡片原创母版生成 1024 图标与 R1001 三层/SDF 资源（`app/src/main/res/drawable/icon_3d_*` 与 `values/drawables_3d.xml`）；图标为原创「双窗文件柜」图形，不用对标图标、不用 emoji。
- **素材与许可**：CC0 素材只从本机 `pico-asset-library`（CATALOG.md）复制 CC0 文件，逐件在仓库根 `ASSET_CREDITS.md` 登记来源、作者、许可与用途；第三方依赖在 `THIRD_PARTY_NOTICES.md` 列名称/版本/许可/来源。v1.0 运行时依赖面全宽松：PICO Spatial SDK 6.3.4 为平台专有 EULA（Maven AAR 依赖使用，**不提交/不再分发二进制**）；smbj 0.14.0（Apache-2.0，传递件 bcprov 为 Bouncy Castle 宽松许可、slf4j/mbassador 为 MIT）与 Apache Commons Compress 1.28.0（Apache-2.0）；JUnit 4.13.2（EPL-1.0）仅测试配置不进 APK；不引入 GPL/AGPL/LGPL。
- **仓库纪律**：所有 git 命令在本仓内执行（`git -C <仓库根>`）；不 push；不对头显执行任何 adb 写操作（用户正在使用）；提交信息用英文 conventional commits。

## 14. 里程碑与主要风险

里程碑对齐 2026-12-19 提交：Day1（12-05）仓/构建基线/CI/spatial-lint；Day2 纯 Kotlin 领域层 + JVM 测试 + JSON/凭据存储；Day3 SAF 授权状态机与 W1 壳、i18n 骨架；Day4 SAF CRUD + USB 监听与真机冒烟；Day5 SMB 数据层与中文表单（**范围闸门，不通过即按 §4.2 回退**）；Day6 凭据持久化 + TransferManager + W2；Day7 ZIP/图片/PDF 预览；Day8 GazeDrop/分享直达/类型转交/设置/门禁脚本；Day9 Space Pro 真机全量矩阵 + 性能采样 + R1001 图标；Day10 30 分钟 soak + 报告 + 材料定稿；12-15–16 回归、截图海报与实录剪辑；12-17 材料冻结；12-18 按大赛六条准入模拟提审；12-19 09:00（UTC+8）前提交。赛后 12-20 → 2027-02-01 另立 v1.1/P0 增补（自动发现/诊断、WebDAV/FTP/SFTP、HTTP 传文件、前台服务、USB 矩阵补全、Vibe Lab 与 Devpost），不回填参赛切片。

主要风险与对策：① 10 天承载 16 项——范围冻结、Day2 先做不依赖真机的领域层与测试、i18n/文案/物料并行，缓冲期不插新功能；② PICO OS 6/Android 16 的 SAF 持久授权与 USB 提供方行为——Day1 记录 `SDK_INT`、授权失效状态机为硬验收、Day4/Day9 真机逐提供方回写；③ 中文 IME 在 Spatial Compose TextField 的焦点/候选窗——Day5 真机 spike，一律标准 TextField + 系统 IME，物理键盘走 onKeyEvent；④ 预览内存/位图泄漏——采样解码 + Lru 上限 + 页位图回收 + DisposableEffect close + soak 采样；⑤ SDK 6.3.4 固定 id 第二窗与跨窗拖拽假设——参照矩阵已验证模式做幂等路由，跨窗 DnD 用语义等价；⑥ 评审环境无 NAS/U 盘——视频前 15 秒展示双窗+中文表单+连接，README 给 macOS 共享与路由器 Samba 三步复现，错误建议中两类情形离线可演示。

---

> 本 SPEC 为仓库内权威规格；完整调研、许可核验来源、soak 脚本与排期细节见 pico-space-pro-kit 仓 `docs/clones/spatialfiles-SPEC.md`（v0.1 完整草案，565 行）。实现与本文冲突时，先回写本文再改代码。
