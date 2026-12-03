# 素材与许可台账 / Asset Credits

SpatialFiles（空间文件柜）只使用原创素材、CC0 素材或随平台依赖提供的图标集。
本文件逐件登记进入仓库的第三方素材来源、作者与许可；新增素材必须先登记再入库
（`docs/SPEC.md` §13）。仓库代码与原创素材以 Apache-2.0 发布（见 `LICENSE`）。

## 1. 音频（唯一运行时音频资产）

| 仓库路径 | 来源 | 作者 / 许可 | 用途与处理 |
| --- | --- | --- | --- |
| `app/src/main/assets/audio/spatial_commit_cue.wav` | Kenney **Interface Sounds 1.0**，文件 `Audio/confirmation_001.ogg`（创作日期 2020-11-02）；来源页 <https://kenney.nl/assets/interface-sounds>；本机 CC0 素材库台账 `pico-asset-library/kenney/interface-sounds/`（`License.txt`） | Kenney（<https://www.kenney.nl>），**Creative Commons Zero 1.0（CC0-1.0）**，<http://creativecommons.org/publicdomain/zero/1.0/> | 唯一的捏合提交确认音。由原始 OGG 转码为 48 kHz / 16-bit / 单声道 PCM WAV，并在尾部加 70 ms 淡出；未做其他内容修改。CC0 无署名义务，按 Kenney 许可说明在此致谢。 |

音频红线（`docs/SPEC.md` §8）：无背景音乐、无语音、无循环音效；hover 零声音；
该提示音只在刻意捏合提交时由 `SpatialAudioCuePlayer` 预载播放，设置中可关闭。
SDK 自带的系统空间音效（`SpatialSoundEffect`）是 PICO Spatial SDK 运行时提供的
平台反馈，不是本仓库分发的音频文件。

## 2. 字体（仅海报/截图管线工具使用，不打进 APK）

| 仓库路径 | 来源 | 许可 | 用途 |
| --- | --- | --- | --- |
| `tools/fonts/NotoSansSC-VF.ttf` | Google Noto Fonts / `notofonts/noto-cjk`，Noto Sans SC 可变字体 | **SIL Open Font License 1.1**，许可证全文见同目录 `NotoSansSC-OFL.txt`，说明见 `tools/fonts/README.md` | `tools/make_poster.py` 与 `tools/make_icon.py` 合成海报/图标时的中文排版；不打包进 Android APK。 |

## 3. 应用内图标

- `app/src/main/kotlin/io/github/boulea7/spatialfiles/icons/FilesIcons.kt` 中全部
  `FilesIcons.*` 线性矢量图标（双窗文件柜品牌标、关闭、刷新、旋转、复制、移动、
  上传、服务器、GazeDrop 收件箱、 chevron、警告、语言、对比度、字号、减弱动效、
  触觉、音效等）为**本项目原创绘制**的 24dp 线性 ImageVector（圆角端点、
  1.8–2dp 描边），随仓库以 Apache-2.0 许可发布。图标描边颜色在使用点通过主题
  令牌着色，不使用黑色或深灰实色描边，不使用 emoji 充当图标。
- 部分通用操作图标（搜索、文件夹、删除、编辑、更多、勾选、信息、缩放、播放、
  USB、云、文本、图片、锁、Wi-Fi 等）直接使用 PICO Spatial SDK 6.3.4 设计系统的
  `com.pico.spatial.ui.design.icons.PicoIcons`（`Outlined` / `Filled`）。
  这些图标是 Maven 依赖 `com.pico.spatial.ui:design:6.3.4` 的一部分，受 PICO
  Spatial SDK 平台许可约束；**本仓库不复制、不再分发其图标或二进制**，仅以依赖
  方式编译链接，运行时由 PICO OS 6 Spatial 运行时提供。

## 4. 商店与图标物料

- `store/source/icon-source-1024.png`（单卡片原创母版）、`store/icon-1024.jpg`、
  `store/poster-2560x1440.jpg`、`store/square-poster-1024.jpg`、`store/detail-1.jpg`
  与 `app/src/main/res/drawable/icon_3d_*`、`icon_sdf_*`（R1001 三层/SDF 资源）
  均由 `tools/make_icon.py` / `tools/make_poster.py` 从原创母版与
  `store/screens/real-*.png`（本应用真实 Compose 界面的 JVM 渲染截图）生成，
  图形为原创「双窗文件柜」设计，不含任何对标应用的图标、文案或素材。

## 5. 第三方依赖

运行时与测试依赖的名称、版本、许可与来源见 [`THIRD_PARTY_NOTICES.md`](THIRD_PARTY_NOTICES.md)。
v1.0 运行时依赖面为 AndroidX（core-ktx 1.13.0、annotation 1.7.0、appcompat 1.6.1、
documentfile 1.0.0，均 Apache-2.0）与 PICO Spatial SDK BOM 6.3.4（平台专有 EULA，
Maven 依赖使用，不提交/不再分发二进制）及其传递的 Kotlin / Compose / AndroidX
（Apache-2.0）；测试期 JUnit 4.13.2（EPL-1.0）、Robolectric 4.18.1 / Roborazzi 1.49.0
（MIT）与 androidx.test.core 1.6.1 仅在 `testImplementation`，不进入 APK。
smbj 与 Apache Commons Compress 随 SMB / 压缩数据层切片顺延 v1.1，**不在 v1.0
构建与 APK 中**；引入时同步更新 `THIRD_PARTY_NOTICES.md`。
