# 参与 SpatialFiles 开发

[首页](README.md) · [产品规格](docs/SPEC.md) · [Vibe Lab 规则](docs/VIBELAB_RULES.md) · [CI](.github/workflows/ci.yml)

## 从行为定位代码

应用包名为 `io.github.boulea7.spatialfiles`。从 [Kotlin 源码目录](app/src/main/kotlin/io/github/boulea7/spatialfiles/) 进入，对照 [JVM 测试](app/src/test/) 验证修改。

| 行为 | 入口与回归重点 |
| --- | --- |
| 文件夹授权与恢复 | `platform/LaunchActivity.kt` 处理 OpenDocumentTree、持久授权和 VIEW/SEND。沿 `core/persistence/SourceStore.kt` → `platform/SpatialApplication.kt` → `platform/saf/SafFileSource.kt` 检查 sources.json 恢复、授权撤销、U 盘断开和 GazeDrop 来源是否应显示。 |
| 浏览与传输 | `state/FileCabinetController.kt` 通过 `core/browse/FileSource.kt` 访问真实 SAF 或测试用 FixtureFileSource。检查目录切换后旧请求不会覆盖新结果、并发上限 2、取消与重试、移动成功前保留源文件。 |
| 双窗口 | `Main.kt` 组装 W1（1120×680 dp）与 W2（spatialfiles_preview，920×780 dp）。从 `ui/CabinetScreen.kt` 跟到 `core/preview/TypeRouter.kt` 与 `ui/PreviewWindow.kt`。图片和 PDF 加载器在 `platform/preview/`，文本与 ZIP 仍用 CabinetFixtures。 |
| 交互与文案 | `ui/FilesKit.kt`、`tokens/SpatialTokens.kt`、`icons/FilesIcons.kt` 与 `i18n/FilesCopy.kt`。同步中英文文案与无障碍描述，检查悬停、键盘焦点、低透明度、特大字号和减弱动效。详见[截图与交互规范](docs/SCREENS.md)。 |

## 本地验证

按[首页](README.md)配置 JDK 17 和 Android SDK。项目也支持本地使用 JDK 21 运行调试构建和测试。首次构建需解析依赖，缓存齐全后可加 `--offline`。工具检查使用 Python 3.12、PyYAML 和 Pillow。

```sh
./gradlew assembleDebug testDebugUnitTest
python3 -I -m unittest discover -s tools
python3 -I tools/vibelab_check.py .
```

对照 CI 验证发布包时使用默认的无签名构建。Vibe Lab 在云端签名。

```sh
./gradlew assembleRelease --no-daemon --stacktrace
python3 tools/vibelab_check.py --apk app/build/outputs/apk/release/app-release-unsigned.apk
```

需要更新[商店物料](store/README.md)时，以下命令会分别重新生成截图与海报。运行后检查生成文件的差异。截图测试用 Robolectric NATIVE 和 Roborazzi 渲染固定数据，检查 PNG 大小和尺寸。授权、文件读写、图片解码、PDF 翻页、触觉及双窗口生命周期还需按[真机清单](docs/SOAK_CHECKLIST.md)验收。

```sh
./gradlew :app:recordStoreScreens
uv run --with pillow python3 tools/make_poster.py
```

海报脚本支持 `--brand-badge`、`--repo-url`、`--footer` 和 `--frame-caption`。

## 提交 PR

- 说明复现步骤、预期与实际行为，列出验证命令、结果和未测项。区分模拟测试与真机结果，界面变更附相关语言与显示模式的对照图。
- 只用演示数据。涉及权限或外部打开时核对[清单](app/src/main/AndroidManifest.xml)、[FileProvider 范围](app/src/main/res/xml/file_paths.xml)与[隐私政策](docs/PRIVACY.md)。v1.0 保持离线，SMB 相关代码仅作后续开发参考。
- 项目代码及原创素材采用 [Apache-2.0](LICENSE)。新增素材或依赖时更新[素材来源](ASSET_CREDITS.md)或[第三方声明](THIRD_PARTY_NOTICES.md)。PICO Spatial SDK 6.3.4 受平台 EULA 约束，通过 Maven 引用，仓库不再分发 SDK 二进制。
