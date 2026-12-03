# SpatialFiles · 空间文件柜

面向 PICO Space Pro / Vibe Lab 的原生空间文件管理应用（Kotlin + PICO Spatial SDK 6.3.4 Spatial Compose，包名 `io.github.boulea7.spatialfiles`）。默认简体中文，可即时切换 English；视觉为白色液态玻璃语言（冷白高不透明表面、同心圆角 32/22/16dp、冷蓝反光边、令牌化颜色/字号/间距）。

完整权威规格见 [`docs/SPEC.md`](docs/SPEC.md)。本提交对应 SPEC 的 **Day3 空间界面切片**：W1 主窗口全部屏幕与固定 id `spatialfiles_preview` 的 W2 独立窗口均已实现，并由 JVM 单测与 Robolectric 真实渲染截图守护。本切片的文件数据由确定性夹具 `CabinetFixtures` / `FixtureFileSystem` 驱动；SAF 目录选择器已接真实系统选择器并把 URI 路由进控制器；SMB 为完整中文表单 + 确定性分步连接模拟（真实 smbj 数据层是 SPEC Day5 的范围闸门，本切片不声明 `INTERNET` 权限）。

## 屏幕清单（16 张真实 Compose 渲染图见 `store/screens/real-*.png`）

**W1 主窗口（1120×680dp → 2240×1360px）**

- `real-cabinet-zh.png` / `real-cabinet-en.png`：品牌栏、语言切换（EN/中）、设置入口；左侧四来源导航（本地 SAF「下载」、GazeDrop 收件箱、U 盘/外接存储、家里的 NAS），含状态点与文件计数；面包屑、搜索框、名称/修改时间/大小三态排序、网格/列表切换、刷新、新建文件夹；文件网格/列表与类型磁贴。
- `real-cabinet-list-zh.png`：列表视图（类型磁贴 + 名称 + 类型/大小/时间元信息 + 更多菜单）。
- `real-cabinet-opaque-large-zh.png`：「降低透明度」实白分支 + 特大字号（1.3×）矩阵。
- `real-first-run-zh.png`：首启 SAF 授权引导（说明只访问授权文件夹、不申请「所有文件访问」、可撤销；提供选择文件夹 / 打开 GazeDrop / 添加 SMB 三条出路）。
- `real-empty-zh.png` / `real-error-zh.png`：空文件夹、搜索无结果、GazeDrop 空态；加载错误完整中文态（原因 + 下一步 + 重试）。
- `real-smb-form-zh.png`：SMB 中文表单（服务器/端口/共享/备注/用户名/域/密码，密码可见性、数字端口过滤）。
- `real-smb-fullwidth-zh.png`：全角句点 `。` 即时红框拦截 + 中文错误 + 「一键替换为半角句点」。
- `real-smb-advice-zh.png`：TCP 超时的 `SmbErrorAdvisor` 建议卡（标题、错误码、编号步骤、重新测试 / NetSight 诊断）。
- `real-settings-zh.png` / `real-settings-en.png`：语言即时切换（不重建 Activity）、降低透明度、字号 标准/大/特大、减弱动效、捏合触觉、确认音效、关于与隐私说明。
- 覆盖但未单独截图的交互：上下文菜单（打开/预览/重命名/复制到/移动到/查看信息/删除）、重命名与新建文件夹对话框（非法字符/保留名/尾随点校验）、删除二次确认、复制/移动目标来源与目录选择、命名策略、Toast、SMB 已保存服务器编辑/删除。

**W2 独立预览/传输窗（920×780dp → 1840×1560px，id 固定 `spatialfiles_preview`）**

- `real-preview-image-zh.png`：图片舞台（双手捏合缩放 0.5–4×、拖拽平移、双击复位、键盘 `+/-/0/方向键`；上一张/下一张、缩放、复位、旋转、信息工具栏）+ 传输列表。
- `real-preview-pdf-zh.png`：PDF 纸页 mock（页码 `第 1 / 12 页`、翻页边界禁用、缩放/复位）。
- `real-preview-zip-zh.png`：真实 `ZipTreeBuilder` 中文层级树（默认展开前两层、目录折叠、文件大小）+「全部解压到…」SAF 目标选择。
- `real-transfers-zh.png`：五态传输列表焦点图（进行/完成/失败/取消/排队 × 下载/上传/复制方向，进度条、百分比、速度、取消/重试/完成勾选）；演示节拍由 `advanceDemoTransfers` 自动推进到完成。

W1 与 W2 共享同一个 `FileCabinetController`（Compose `mutableStateOf`，纯 JVM 可测），W2 开关经 `LocalSpatialNavigator` 幂等路由，返回键经注册的 closer 钩子关闭 W2。

## 交互与无障碍红线

- 触觉与音效**只在刻意捏合提交时**触发：提交 18ms/180Hz/L45、选择 14ms/220Hz/L32、破坏性 28ms/120Hz/L68；hover 零触觉（保留 `ZeroHoverBuzzHapticConfiguration`）。唯一运行时音频是 CC0 Kenney 提示音 `app/src/main/assets/audio/spatial_commit_cue.wav`（来源与转码登记于 [`ASSET_CREDITS.md`](ASSET_CREDITS.md)），设置中可关闭；SDK `SpatialAudioEffectPlayer` 仅提供系统音效且无音量 API，故不做虚假音量滑块（SPEC §8 只要求一个提示音 + 开关）。
- Android 13+ `OnBackInvokedCallback` 优先级：对话框 → 上下文菜单 → W2 关闭 → W1 子路由（SMB/设置）→ 目录返回栈 → 根页 `finish()`。
- 可点区域 ≥60dp；相邻控件 ≥16dp；破坏性操作间距 ≥24dp 且二次确认；无 emoji 图标；禁止黑色/深灰实色描边（描边只用白/浅蓝渐变反光边或语义色）。
- 演示夹具主机仅使用 `nas.demo`、`nas-timeout.demo`、`nas-off.local` 等公开占位，不含真实主机/个人信息。

## 架构

```
core/        纯 Kotlin 领域层（零 Android）：路径/校验、浏览规则、SMB 校验与建议、
             ZIP 树、传输队列、类型路由、JSON 存储、CoreI18n
state/       FileCabinetController（屏幕状态机 + 夹具文件系统 + SMB 模拟 + 传输接线）、
             CabinetFixtures（确定性中文演示树/任务）
ui/          FilesKit（令牌化按钮/图标按钮/开关/分段/对话框/横幅/状态视图/Toast）、
             CabinetScreen、SmbScreen、SettingsScreen、PreviewWindow
i18n/        FilesCopy / FilesI18n（200+ 键 × 中英，反射测试保证非空与 {n} 占位符一致）
icons/       FilesIcons（原创线性 ImageVector）
tokens/      SpatialTokens（颜色/圆角/间距/字号/动效/玻璃表面与热区修饰符）
platform/    SpatialApplication（设置持久化接线）、LaunchActivity（SAF launcher + 返回回调）、
             SpatialHapticFeedback、SpatialAudioCuePlayer
Main.kt      W1 DefaultWindowContainer（Manifest MainPlanarWindow 1120×680）与
             W2 WindowContainer(id=spatialfiles_preview, 920×780, Planar, Dynamic)
```

## 构建与验证

```sh
# 本机 JDK21（云端可用 mise temurin-17）
JAVA_HOME=$HOME/.local/share/mise/installs/java/temurin-21 \
ANDROID_HOME=$HOME/Library/Android/sdk \
./gradlew --offline assembleDebug testDebugUnitTest
```

当前结果：**136 个 JVM 测试全部通过**（core 规则与存储、`FileCabinetControllerTest` 16 项状态机、`FilesI18nCompletenessTest` 4 项键齐全、`StoreScreenScreenshotTest` 16 张 Robolectric NATIVE 图形 + Roborazzi 截图并断言 PNG 存在、>30KB 与 IHDR 精确尺寸）。

重新渲染商店截图到 `store/screens/`：

```sh
JAVA_HOME=$HOME/.local/share/mise/installs/java/temurin-21 \
ANDROID_HOME=$HOME/Library/Android/sdk ./gradlew --offline :app:recordStoreScreens
```

合成海报/详情/方海报（需要 Pillow 与 `tools/fonts/NotoSansSC-VF.ttf`）：

```sh
uv run --with pillow python3 tools/make_poster.py   # 或 python3 tools/make_poster.py
python3 tools/vibelab_check.py .                    # 仓库/物料/APK 自检：PASS 19 · WARN 3 · FAIL 0
```

## 许可与素材

产品代码与原创素材按 [`LICENSE`](LICENSE)（Apache-2.0，对齐 `docs/SPEC.md`）发布。CC0 音频、SIL-OFL 字体、原创图标与 PICO SDK 图标依赖的来源/许可/用途见 [`ASSET_CREDITS.md`](ASSET_CREDITS.md)；PICO Spatial SDK 6.3.4 为平台专有 EULA 的 Maven 依赖，本仓不复制、不再分发其二进制。
