# SpatialFiles 截图索引与交互规范

[返回首页](../README.md) · [浏览全部 30 张截图](../store/screens/)

截图使用固定样例数据。SMB 仅供设计回归，v1.0 没有连接入口。文本与 ZIP 展示样例，提取提示不代表文件已写入。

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

- `real-first-run-en.png` / `real-first-run-prod-zh.png` / `real-first-run-zh-xl.png` 覆盖英文、生产首启和特大字号。
- `real-delete-confirm-zh.png` / `real-gazedrop-inbox-zh.png` / `real-settings-display-reduced-zh.png` 覆盖删除确认、收件箱和减弱动效。

**W2 独立预览/传输窗（920×780dp → 1840×1560px）**

- `real-preview-image-zh.png` / `real-preview-image-opaque-zh.png`：图片舞台（图像层带缩放/旋转/平移，文件名与 `大小 · 格式 · WxH` 元信息固定；右上角帮助按钮展开手势说明）+ 传输列表。
- `real-preview-pdf-zh.png`：PDF 纸页 mock 与翻页控件。
- `real-preview-zip-zh.png`：真实 `ZipTreeBuilder` 层级树（目录整行可展开、文件行可预览，行内预览/提取按钮）。
- `real-transfers-zh.png`：五态传输列表焦点图。

- `real-preview-pdf-page2-zh.png` / `real-preview-zip-tree-zh.png` 覆盖第二页和展开的目录树。

## 交互与无障碍红线

- 触觉与音效**只在刻意捏合提交时**触发：提交 18ms/180Hz/L45、选择 14ms/220Hz/L32、破坏性 28ms/120Hz/L68；hover 零触觉（`ZeroHoverBuzzHapticConfiguration`）。唯一运行时音频是 CC0 Kenney 提示音 `app/src/main/assets/audio/spatial_commit_cue.wav`（登记于 [`ASSET_CREDITS.md`](../ASSET_CREDITS.md)），设置中可关闭。
- Android 13+ `OnBackInvokedCallback` 优先级：对话框 → 上下文菜单 → W2 关闭 → W1 子路由（设置）→ 目录返回栈 → 根页 `finish()`。
- 可点区域 ≥60dp（`SpatialTokens.HitMin`）；相邻控件 ≥16dp；破坏性操作二次确认；无 emoji 图标；描边只用白/浅蓝渐变反光边或语义色，无黑色/深灰实色描边。
- 演示夹具主机仅使用 `nas.demo`、`nas-office.demo`、`nas-timeout.demo` 等公开占位，不含真实主机/个人信息。
