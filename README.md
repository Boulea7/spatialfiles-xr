# SpatialFiles · 空间文件柜

面向 PICO Space Pro / Vibe Lab 的原生空间文件管理应用（Kotlin + PICO Spatial SDK 6.3.4 Spatial Compose，包名 `io.github.boulea7.spatialfiles`，versionName `1.0.0`）。默认简体中文，可即时切换 English；视觉为白色液态玻璃语言（冷白高不透明表面、同心圆角 32/22/16dp、冷蓝反光边、令牌化颜色/字号/间距）。

完整权威规格见 [`docs/SPEC.md`](docs/SPEC.md)，隐私政策见 [`docs/PRIVACY.md`](docs/PRIVACY.md)（中英双语）。30 分钟真机浸泡协议、稳定性风险审计表与 45 模拟分钟浸泡测试结果见 [`docs/SOAK_CHECKLIST.md`](docs/SOAK_CHECKLIST.md)。

## v1.0 范围与数据链路

v1.0 交付**完整无网络本地文件主链路**：

- **真实 SAF 来源已接通**：`LaunchActivity` 注册 `OpenDocumentTree`，选中后立即 `takePersistableUriPermission(READ|WRITE)`；`platform/saf/SafFileSource`（DocumentFile）实现 `core/browse/FileSource` 端口（列目录 / 重命名 / 新建文件夹 / 删除 / 流式复制）；`core/persistence/SourceStore` 以 `sources.json`（原子写 + `.bak` + 损坏隔离）持久化 tree URI，`SpatialApplication` 启动时在 IO 协程恢复并重建来源，`SourceTitles` 统一双语来源名与 tree URI 分类（规范 `primary:Download` → 「下载 / Downloads」，`XXXX-YYYY:` 卷 → U 盘）。
- **GazeDrop 收件箱**：派生自授权 Download 树的 `Download/GazeDrop` 子目录；`LaunchActivity` 处理 `ACTION_VIEW` / `ACTION_SEND`（content/file URI，图片 / PDF / ZIP / 文本 / `*/*`），查询显示名与大小后直达 W2 预览；`FileProvider`（authority `io.github.boulea7.spatialfiles.fileprovider`）只暴露 `cache/shared/` 与 `files/spatialfiles/transfers/`，「用其他应用打开」带临时读授权与系统选择器。
- **W1 主窗 + W2 独立预览/传输窗**（固定 id `spatialfiles_preview`，920×780dp）：网格/列表、搜索、排序、面包屑、CRUD、复制/移动（`TransferQueue` 五态 + IO 协程真实复制 + 进度）、图片手势/键盘变换（仅图像层缩放旋转平移，文件名与元信息固定，工具栏复位清空平移）、PDF/ZIP 目录树/文本/视频类型预览、ZIP 条目预览与提取提示、信息对话框。
- **无障碍与 i18n**：200+ 键 × 中英反射完整性测试；降低透明度经 `LocalOpaqueSurfaces` 贯穿全部玻璃表面；三档字号；减弱动效让加载指示变为静态图标；所有自定义可点击元素链式 `spatialHoverEffect()`（先于 `clickable`）；可点区域 ≥60dp；关闭/忽略等 contentDescription 全部走文案表；无 emoji 图标、无黑色/深灰实色描边。
- **SMB 按 SPEC §4.2 回退闸门顺延 v1.1**：离线构建缓存无 smbj，v1.0 不声明 `INTERNET`（合并清单已核验），生产导航移除 SMB 入口与默认 NAS 来源；SMB 表单、校验、全角拦截、诊断建议、已保存服务器、`ServerStore`/`CredentialCipher` 与相关测试/截图作为 v1.1 基础保留，测试协程生命周期已与路由/表单重置绑定（取消即不回填）。详见 `docs/SPEC.md` §4.2 的 2026-12-04 执行记录与 `docs/PRIVACY.md` 第 5 节。

JVM 测试与商店截图使用确定性夹具宇宙（`CabinetFixtures` / `FixtureFileSystem` / `FixtureFileSource`）；生产由 `SpatialApplication` 注入真实 `RealFileSourceFactory` 后整体替换为 SAF 来源。控制器不依赖 Android Context，两套来源经同一 `FileSource` 端口与同一状态机。

## 屏幕清单（30 张真实 Compose 渲染图见 `store/screens/real-*.png`）

截图由 `:app:recordStoreScreens` 在 JVM（Robolectric NATIVE graphics + Roborazzi 1.49）渲染生产 Compose 内容并断言 PNG 尺寸/IHDR。

**W1 主窗口（1120×680dp → 2240×1360px）**

- `real-cabinet-zh.png` / `real-cabinet-en.png`：品牌栏与双语 tagline、语言切换、设置入口；来源导航（下载/Downloads、GazeDrop 收件箱/GazeDrop Inbox、U 盘/USB Drive）含状态点与文件计数；面包屑根名随 locale；搜索、名称/修改时间/大小排序、网格/列表、刷新、新建文件夹；文件网格与类型磁贴。
- `real-cabinet-list-zh.png`：列表视图（类型磁贴 + 名称 + 类型/大小/时间元信息 + 更多菜单）。
- `real-cabinet-opaque-large-zh.png`：「降低透明度」实白分支 + 特大字号。
- `real-first-run-zh.png`：首启 SAF 授权引导（一个「选择文件夹」主按钮，加三步说明与隐私提示：只访问授权文件夹、不申请所有文件访问、可撤销；GazeDrop 收件箱在授予「下载」目录后才作为来源出现）。
- `real-empty-zh.png` / `real-error-zh.png`：空文件夹与加载错误态。
- `real-info-dialog-zh.png`：文件信息对话框（名称、本地化类型「PDF 文档 · 大小 · 时间」、大小、修改时间、本地化来源「本地 SAF 文件夹」、关闭/完成文案）。
- `real-settings-zh.png` / `real-settings-en.png`：滚动到触觉/音效/关于/隐私说明下半区；`real-settings-display-zh.png`：显示与无障碍整段（降低透明度、字号三档、减弱动效）；`real-settings-opaque-zh.png`：实底表面回归。
- `real-smb-form-zh.png` / `real-smb-form-opaque-zh.png`：SMB 表单焦点卡（服务器/端口/共享/备注/用户名/域/密码 + 可见性，测试连接与保存服务器按钮完整入镜；busy 时主按钮内 spinner + 独立取消按钮）。
- `real-smb-fullwidth-zh.png`：全角句点拦截 + 一键替换。
- `real-smb-advice-zh.png`：TCP 超时中文建议卡（四步清单、诊断详情折叠后才显示错误码、重新测试 / NetSight）。
- `real-smb-saved-zh.png`：已保存服务器列表（两台 demo NAS，连接/编辑/删除）。

**W2 独立预览/传输窗（920×780dp → 1840×1560px）**

- `real-preview-image-zh.png` / `real-preview-image-opaque-zh.png`：图片舞台（图标层带缩放/旋转/平移，文件名与 `大小 · 格式 · WxH` 元信息固定；右上角帮助按钮展开手势说明）+ 传输列表。
- `real-preview-pdf-zh.png`：PDF 纸页 mock 与翻页控件。
- `real-preview-zip-zh.png`：真实 `ZipTreeBuilder` 层级树（目录整行可展开、文件行可预览，行内预览/提取按钮）。
- `real-transfers-zh.png`：五态传输列表焦点图。

## 交互与无障碍红线

- 触觉与音效**只在刻意捏合提交时**触发：提交 18ms/180Hz/L45、选择 14ms/220Hz/L32、破坏性 28ms/120Hz/L68；hover 零触觉（`ZeroHoverBuzzHapticConfiguration`）。唯一运行时音频是 CC0 Kenney 提示音 `app/src/main/assets/audio/spatial_commit_cue.wav`（登记于 [`ASSET_CREDITS.md`](ASSET_CREDITS.md)），设置中可关闭。
- Android 13+ `OnBackInvokedCallback` 优先级：对话框 → 上下文菜单 → W2 关闭 → W1 子路由（SMB/设置）→ 目录返回栈 → 根页 `finish()`。
- 可点区域 ≥60dp（`SpatialTokens.HitMin`）；相邻控件 ≥16dp；破坏性操作二次确认；无 emoji 图标；描边只用白/浅蓝渐变反光边或语义色，无黑色/深灰实色描边。
- 演示夹具主机仅使用 `nas.demo`、`nas-office.demo`、`nas-timeout.demo` 等公开占位，不含真实主机/个人信息。

## 架构

```
core/        纯 Kotlin 领域层（零 Android）：路径/校验、浏览规则、SMB 校验与建议、
             ZIP 树、传输队列、类型路由、JSON 存储（AtomicJsonStore/SourceStore）、CoreI18n
browse/      FileSource 端口（children/rename/createFolder/delete/copyTo）
persistence/ SettingsStore、ServerStore、SourceStore + 编解码/迁移/损坏恢复
state/       FileCabinetController（屏幕状态机 + 夹具文件系统 + 传输接线 + SMB 离线探针）、
             SourceTitles（双语映射/URI 分类）、CabinetFixtures、FixtureFileSource
platform/    SpatialApplication（设置/来源持久化 + RealFileSourceFactory 接线）、
             LaunchActivity（SAF tree launcher + 持久授权 + VIEW/SEND + 返回回调）、
             saf/SafFileSource（DocumentFile 适配器）、SpatialHapticFeedback、SpatialAudioCuePlayer
ui/          FilesKit（令牌化组件 + LocalOpaqueSurfaces/LocalFilesCopy + spatialHoverEffect）、
             CabinetScreen、SmbScreen（v1.1 保留）、SettingsScreen（含隐私弹窗）、PreviewWindow
i18n/        FilesCopy / FilesI18n（200+ 键 × 中英，反射完整性测试）
icons/       FilesIcons（原创线性 ImageVector，含 Help）
tokens/      SpatialTokens（颜色/圆角/间距/字号/动效/玻璃表面与热区修饰符）
Main.kt      W1 DefaultWindowContainer（Manifest MainPlanarWindow 1120×680）与
             W2 WindowContainer(id=spatialfiles_preview, 920×780, Planar, Dynamic)
```

## 构建与验证

```sh
# 本机 JDK21（团队主力验证，Robolectric 已带 --add-opens 参数）
JAVA_HOME=$HOME/.local/share/mise/installs/java/temurin-21 \
ANDROID_HOME=$HOME/Library/Android/sdk \
./gradlew --offline assembleDebug testDebugUnitTest

# 云端 / CI JDK17（字节码目标 11，AGP 8.13 与 Gradle 8.13 兼容）
JAVA_HOME=$HOME/.local/share/mise/installs/java/temurin-17 \
ANDROID_HOME=$HOME/Library/Android/sdk \
./gradlew --offline assembleDebug testDebugUnitTest
```

当前结果：**222 个 Gradle JVM/Robolectric 测试全部通过**（core 规则与存储、`FileCabinetControllerTest` 22 项状态机、`SoakSimulationTest` 4 项：45 模拟分钟固定种子浸泡 / 持久化往返 / 复制 id 唯一与作用域释放 / 并发 ≤2 闸门、`TransferQueueTest` 11 项状态机与 100 条终态历史淘汰边界、`SourceTitlesTest` 7 项双语映射、`SourceStoreTest` 4 项持久化、`SafSourceWiringTest` 8 项 SAF 接线/SMB 取消生命周期、`W1ShortcutResolverTest` 10 项键盘兜底、`W1DragHitTestTest` 5 项拖拽命中、`TransferCancellationTest` 2 项传输协作取消与重试、`BrowseLoadingTest` 3 项 SAF 浏览代际取消、`MotionPrefsTest` 3 项减弱动效、`CabinetFileClickTest` 2 项、`FilesI18nCompletenessTest`、`StoreScreenScreenshotTest` 30 项 Robolectric NATIVE 图形 + Roborazzi 截图并断言 PNG 存在、>30KB 与 IHDR 精确尺寸）。竞赛要求的 30 分钟真机 crash-free 浸泡协议、风险→代码审计表与浸泡模拟覆盖说明见 [`docs/SOAK_CHECKLIST.md`](docs/SOAK_CHECKLIST.md)。Python 工具链另有 **106 个 unittest 全部通过**（海报对比度/断行/构图/品牌回归、图标管线、vibelab 校验器）。

重新渲染商店截图到 `store/screens/`：

```sh
JAVA_HOME=$HOME/.local/share/mise/installs/java/temurin-21 \
ANDROID_HOME=$HOME/Library/Android/sdk ./gradlew --offline :app:recordStoreScreens
```

合成海报/详情/方海报（需要 Pillow；品牌徽章、仓库 URL、页脚、帧说明均可参数化）：

```sh
uv run --with pillow python3 tools/make_poster.py
# 可选：--brand-badge "..." --repo-url https://github.com/Boulea7/spatialfiles-xr \
#       --footer "..." --frame-caption "..."
python3 -I tools/vibelab_check.py .     # 仓库/物料/清单/项目规则自检
```

## 许可与素材

产品代码与原创素材按 [`LICENSE`](LICENSE)（Apache-2.0，对齐 `docs/SPEC.md`）发布。CC0 音频、SIL-OFL 字体、原创图标与 PICO SDK 图标依赖的来源/许可/用途见 [`ASSET_CREDITS.md`](ASSET_CREDITS.md)；全部第三方依赖的名称、版本与许可台账见 [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md)。PICO Spatial SDK 6.3.4 为平台专有 EULA 的 Maven 依赖，本仓不复制、不再分发其二进制；v1.0 不包含 smbj / Apache Commons Compress（随 SMB 顺延 v1.1）。
