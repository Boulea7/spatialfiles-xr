# SpatialFiles

[简体中文](README.md) · [繁體中文](README.zh-TW.md) · English · [日本語](README.ja.md) · [Русский](README.ru.md)

Browse local folders and USB drives on PICO Space Pro while a second window shows an image, a PDF or the progress of a transfer. SpatialFiles 1.0.0 targets Vibe Lab. The interface starts in Simplified Chinese and can switch to English at any time.

![Sources, breadcrumbs and file grid in the main window](store/screens/real-cabinet-en.png)

## Try it with one folder

1. Select **Choose folder** (选择文件夹), pick a folder in the system picker and confirm **Use this folder**. SpatialFiles uses Android’s Storage Access Framework (SAF) to retain access across launches. If access expires, select **Choose folder again**.
2. In the main window (W1), switch between grid and list views or sort by name, modification time or size. Use Ctrl/⌘ + F to search and F2 to rename. You can also create folders and confirm deletions.
3. Select an image or PDF to open the preview window (W2). Zoom, rotate, pan and reset an image, or turn to the second page of a PDF. Back dismisses dialogs before closing the preview.
4. From the file menu, copy a test file to a writable folder. Check progress in W2 and retry failed or cancelled transfers there. Start with Copy because Move attempts to delete the original after copying it successfully.

Settings include reduced transparency, three text sizes, reduced motion and switches for haptics and sound. The screenshots show Compose views rendered with sample data.

## Access and preview limits

- The inbox points to `Download/GazeDrop` and appears only after you grant access to the primary storage volume’s `Download` folder itself. If the system blocks that selection, use an ordinary subfolder or share a single file to SpatialFiles for preview. Sharing one file grants no access to its parent folder.
- **Text and ZIP previews show sample content.** Extraction controls display feedback only. They do not unpack archives. Audio and video files require a compatible external app.
- Version 1.0 requests neither all-files access nor the `INTERNET` permission. The SMB screenshots are for UI regression tests. The shipping app has no NAS connection option.

## Build and verify

The app uses Kotlin and Spatial Compose from PICO Spatial SDK 6.3.4. Install JDK 17, Android SDK 35 and Build Tools 35.0.0. Set `JAVA_HOME` and `ANDROID_HOME`. The second command requires a compatible arm64-v8a headset running API 32 or later connected via adb.

```sh
./gradlew assembleDebug testDebugUnitTest
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Relaunch the app, check that the folder is still accessible and open the copy to verify its contents. The JVM suite simulates 45 minutes of activity. Run the separate 30-minute soak test on the headset using the checklist.

[Specification](docs/SPEC.md) · [Privacy](docs/PRIVACY.md) · [Screens and interactions](docs/SCREENS.md) · [Soak checklist](docs/SOAK_CHECKLIST.md) · [Contributing](CONTRIBUTING.md)

[Apache-2.0](LICENSE) · [Asset credits](ASSET_CREDITS.md) · [Third-party notices](THIRD_PARTY_NOTICES.md)
