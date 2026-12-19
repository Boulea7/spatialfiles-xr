# SpatialFiles · 空间文件柜

简体中文 · [繁體中文](README.zh-TW.md) · [English](README.en.md) · [日本語](README.ja.md) · [Русский](README.ru.md)

在 PICO Space Pro 上，一边浏览本地或 U 盘文件，一边在独立窗口查看图片、翻阅 PDF 或跟踪传输。v1.0.0 面向 Vibe Lab，界面默认简体中文，可即时切换英文。

![空间文件柜主窗口中的来源、面包屑和文件网格](store/screens/real-cabinet-zh.png)

## 从一个文件夹开始

1. 首次启动点「选择文件夹」，在系统选择器中选可授权的目录，确认「使用此文件夹」。应用通过 Android 存储访问框架（SAF）保存目录授权，重启后可继续访问。若权限失效，点「重新选择文件夹」。
2. 在主窗口 W1 用网格或列表浏览，按名称、修改时间或大小排序。用 Ctrl/⌘ + F 搜索，F2 重命名。也可以新建文件夹或确认删除。
3. 点图片或 PDF 打开预览窗 W2。试着缩放、旋转、平移图片再复位，或翻到 PDF 第二页。按返回键逐层关闭弹窗和预览。
4. 从文件菜单复制一份测试文件到可写目录，在 W2 查看进度。失败或取消后可重试。移动会在复制成功后尝试删除源文件，首次测试建议先用复制。

| 首次授权 | ZIP 示例目录 | 传输队列 |
| --- | --- | --- |
| ![选择文件夹](store/screens/real-first-run-zh.png) | ![样例树](store/screens/real-preview-zip-tree-zh.png) | ![传输状态](store/screens/real-transfers-zh.png) |

设置中可降低透明度、选择三档字号、减弱动效或关闭触觉和提示音。截图由 Compose 使用样例数据渲染。

## 访问范围与预览限制

- 只有授权主存储的 `Download` 根目录后，才会出现指向 `Download/GazeDrop` 的收件箱。如果系统不允许选择该根目录，可授权普通子目录，或从系统分享面板发送单个文件来预览。单文件分享不会授予整个目录的访问权。
- **文本和 ZIP 使用样例内容。** 提取按钮仅显示提示，不会解压文件。音视频等外部类型需要设备上有兼容应用。
- v1.0 不申请所有文件访问权，也不声明 `INTERNET`。SMB 表单截图用于设计回归，生产版没有 NAS 连接入口。

## 构建与验收

项目使用 Kotlin 和 PICO Spatial SDK 6.3.4 Spatial Compose。准备 JDK 17、Android SDK 35、Build Tools 35.0.0，设置 `JAVA_HOME` 和 `ANDROID_HOME`。第二条命令需要通过 adb 连接兼容的 arm64-v8a 头显（API 32 以上，含 32）。

```sh
./gradlew assembleDebug testDebugUnitTest
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

在头显上重启应用，确认已授权的目录仍可访问，再打开刚复制的文件核对内容。JVM 模拟覆盖 45 分钟的操作序列，30 分钟真机稳定性需按清单另测。

[产品规格](docs/SPEC.md) · [隐私政策](docs/PRIVACY.md) · [截图与交互](docs/SCREENS.md) · [稳定性清单](docs/SOAK_CHECKLIST.md) · [贡献指南](CONTRIBUTING.md)

[Apache-2.0](LICENSE) · [素材来源](ASSET_CREDITS.md) · [第三方声明](THIRD_PARTY_NOTICES.md)
