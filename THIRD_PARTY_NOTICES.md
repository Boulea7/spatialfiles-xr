# 第三方依赖与许可台账 / Third-Party Notices

- 应用 / App：空间文件柜 SpatialFiles `io.github.boulea7.spatialfiles` `versionName 1.0.0`
- 最近更新 / Last updated：2026-12-04
- 本文件按 `docs/SPEC.md` §13 约定登记进入构建与分发物的第三方组件名称、版本、许可与来源。仓库自身产品代码与原创素材以 [Apache License 2.0](LICENSE) 发布。

## 1. 进入 APK 的运行时依赖（`app/build.gradle.kts` `implementation`）

| 组件 / Artifact | 版本 | 许可 | 来源与用途 |
| --- | --- | --- | --- |
| `androidx.core:core-ktx` | 1.13.0 | Apache-2.0 | Android 核心兼容库（Kotlin 扩展、Context/文件 API 兼容） |
| `androidx.annotation:annotation` | 1.7.0 | Apache-2.0 | 编译期注解 |
| `androidx.appcompat:appcompat` | 1.6.1 | Apache-2.0 | `LaunchActivity` 基于 AppCompatActivity；传递引入 AndroidX `core`、`fragment`、`activity`、`drawerlayout`、`cursoradapter`、`recyclerview` 等 Apache-2.0 组件 |
| `androidx.documentfile:documentfile` | 1.0.0 | Apache-2.0 | SAF `DocumentFile` 适配器（`platform/saf/SafFileSource`），核心依赖经 Gradle 冲突解析对齐到 `androidx.core` 1.13.0 |
| `com.pico.spatial:bom` | 6.3.4 | PICO Spatial SDK 许可（平台专有 EULA） | PICO Spatial SDK 物料清单，统一下列模块版本 |
| `com.pico.spatial.core:core` | 6.3.4（BOM） | PICO Spatial SDK 许可（平台专有 EULA） | Spatial 运行时 / WindowContainer / 空间会话 |
| `com.pico.spatial.foundation:foundation` | 6.3.4（BOM） | PICO Spatial SDK 许可（平台专有 EULA） | Spatial Compose 基础 |
| `com.pico.spatial.ui:platform` | 6.3.4（BOM） | PICO Spatial SDK 许可（平台专有 EULA） | 平台窗口 / 容器集成 |
| `com.pico.spatial.ui:foundation` | 6.3.4（BOM） | PICO Spatial SDK 许可（平台专有 EULA） | Spatial Compose UI 基础 |
| `com.pico.spatial.ui:design` | 6.3.4（BOM） | PICO Spatial SDK 许可（平台专有 EULA） | `PicoIcons` 设计系统图标与组件（仅以 Maven 依赖链接，不复制、不再分发其二进制或图标资源） |
| `com.pico.spatial.sense:sense` | 6.3.4（BOM） | PICO Spatial SDK 许可（平台专有 EULA） | 平台感知能力依赖；v1.0 未调用 SensePack API |
| `com.pico.spatial.tracking:tracking` | 6.3.4（BOM） | PICO Spatial SDK 许可（平台专有 EULA） | 平台追踪能力依赖；v1.0 未调用 TrackingPack API |

PICO Spatial SDK 6.3.4 是 PICO 平台提供的专有 SDK，通过 Maven 依赖在编译期链接，运行时由 PICO OS 6 的 Spatial 运行时提供。本仓库**不提交、不再分发**该 SDK 的 AAR / `.so` / 图标二进制；其使用受 PICO 开发者平台与 Spatial SDK 许可条款约束。

Spatial Compose 技术栈传递引入的 Kotlin 标准库（Kotlin 2.1.20 编译器对应 `kotlin-stdlib`，Apache-2.0）、Jetpack Compose 运行时与 AndroidX 传递组件均为 Apache-2.0；为避免与 Spatial UI 产物冲突，构建显式排除了 `androidx.compose.ui:ui`、`ui-graphics`、`ui-text` 与 `androidx.compose.foundation:foundation` 四个坐标（见 `app/build.gradle.kts` 末尾 `resolutionStrategy`），实际 Compose 界面由 PICO Spatial Compose 栈提供。

打包时排除了 `/META-INF/{AL2.0,LGPL2.1}` 许可元数据冲突文件；原生库仅 `arm64-v8a` 且以未压缩、16 KB 页对齐方式打包。

## 2. 仅测试配置（`testImplementation`，不进入 APK）

| 组件 | 版本 | 许可 | 用途 |
| --- | --- | --- | --- |
| `junit:junit` | 4.13.2 | EPL-1.0 | JVM 单元测试运行器 |
| `org.robolectric:robolectric` | 4.18.1 | MIT | JVM 上的 Android 资源 / 图形运行环境（商店截图渲染） |
| `io.github.takahirom.roborazzi:roborazzi` | 1.49.0 | MIT | Compose 截图捕获与 PNG 断言 |
| `io.github.takahirom.roborazzi:roborazzi-compose` | 1.49.0 | MIT | Roborazzi Compose 集成 |
| `androidx.test:core` | 1.6.1 | Apache-2.0 | Robolectric / AndroidX Test 基础 |

## 3. 随仓库分发的媒体与字体资产

| 资产 | 许可 | 登记位置 |
| --- | --- | --- |
| `app/src/main/assets/audio/spatial_commit_cue.wav`（由 Kenney Interface Sounds 1.0 的 `confirmation_001.ogg` 转码） | Creative Commons Zero 1.0（CC0-1.0） | [ASSET_CREDITS.md](ASSET_CREDITS.md) §1 |
| `tools/fonts/NotoSansSC-VF.ttf`（Noto Sans SC 可变字体，仅海报/图标合成工具使用，不打进 APK） | SIL Open Font License 1.1（许可证全文 `tools/fonts/NotoSansSC-OFL.txt`） | [ASSET_CREDITS.md](ASSET_CREDITS.md) §2 |
| 原创 Kotlin `ImageVector` 图标、原创图标母版与海报图形 | Apache-2.0（本项目） | [ASSET_CREDITS.md](ASSET_CREDITS.md) §3–4 |

## 4. v1.0 未包含、计划于 v1.1 引入的组件

按 `docs/SPEC.md` §4.2 的范围闸门，SMB / NAS 真实连接顺延至 v1.1，因此 **v1.0 的构建文件与 APK 中不包含** `smbj`（计划 0.14.0，Apache-2.0；传递件 Bouncy Castle 为宽松许可、slf4j / mbassador 为 MIT）与 Apache Commons Compress（计划 1.28.0，Apache-2.0）。v1.0 的 ZIP 目录树由本项目纯 Kotlin 实现（`core/zip/ZipTreeBuilder`、`ZipNameCodec`，条目模型预留压缩库适配层），ZIP 名称解码使用 JDK 内置 `java.nio.charset`；v1.0 不声明 `android.permission.INTERNET`。

v1.1 引入上述依赖时，本文件将同步登记实际解析版本、许可与来源，并在 `docs/PRIVACY.md` 与商店描述中写明 INTERNET 权限理由与凭据保护方式。

## 5. 许可文本

- Apache License 2.0 全文：[`LICENSE`](LICENSE)（本项目许可；Apache-2.0 依赖适用同一许可证文本，上游组件的版权声明以其 Maven 构件内 `META-INF` / 上游仓库为准）。
- Eclipse Public License 1.0（JUnit 4）：<https://www.eclipse.org/legal/epl-v10.html>
- MIT License（Robolectric、Roborazzi）：<https://opensource.org/licenses/MIT>
- SIL Open Font License 1.1（Noto Sans SC）：`tools/fonts/NotoSansSC-OFL.txt`
- CC0 1.0（Kenney 音效）：<https://creativecommons.org/publicdomain/zero/1.0/>
- PICO Spatial SDK 许可条款：随 PICO Spatial SDK 6.3.4 Maven 构件与 PICO 开发者平台协议提供。
