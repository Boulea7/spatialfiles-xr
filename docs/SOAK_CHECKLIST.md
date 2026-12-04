# SpatialFiles 30 分钟浸泡与稳定性审计清单

> 对应竞赛「30 分钟无崩溃运行」要求。本文件分三部分：
> 1. 机主在 PICO 头显上执行的 **30 分钟真机浸泡协议**（人工 + 可选 adb 采样）；
> 2. 代码级 **30 分钟风险审计表**（风险 → 代码位置 → 结论 / 修复）；
> 3. 纯 JVM **45 模拟分钟确定性浸泡测试** `SoakSimulationTest` 的覆盖范围与结果。
>
> 自动化测试不能替代真机浸泡：渲染帧时序、PICO Spatial 原生运行时、Bitmap/PdfRenderer、
> 音频 / 触觉服务、温控与真实 SAF 文件系统只有头显上能验证。两者互为补充。

## 1. 真机 30 分钟浸泡协议（机主执行）

### 1.1 准备（开始前 5 分钟）

- 头显电量 ≥ 50%，接上充电器或确保 30 分钟内不掉电；佩戴环境光线正常。
- 安装当前验证包（在仓库根目录，由开发者构建；机主也可自行执行）：

  ```sh
  # debug 包（本机验收）
  JAVA_HOME=$HOME/.local/share/mise/installs/java/temurin-21 \
  ANDROID_HOME=$HOME/Library/Android/sdk \
  ./gradlew --offline assembleDebug
  adb install -r app/build/outputs/apk/debug/app-debug.apk

  # 或带本机 debug 签名的 release 包（可直接装头显）
  ./gradlew --offline assembleRelease -Pvibelab.localDebugSigning=true
  adb install -r app/build/outputs/apk/release/app-release.apk
  ```

- 准备测试素材（放到头显可访问的 Download 或 U 盘）：
  - 图片 ≥ 8 张（含 2560×1440、4032×3024 大图、JPG/PNG）；
  - PDF ≥ 3 个（含一个 12 页以上、一个单页、一个损坏 / 加密文件用于错误态）；
  - ZIP ≥ 2 个（一个中文多层目录、一个含 10+ 条目）；
  - 文本（.txt/.md/.csv/.json）、MP4、MP3 各至少 1 个；
  - 在 `Download/GazeDrop/` 放 3–5 个文件，用于 GazeDrop 收件箱与系统分享直达。
- v1.0 生产导航**不包含 SMB 入口**（SMB 表单 / 状态机作为 v1.1 基础保留，见 README 与
  `docs/SPEC.md` §4.2），真机浸泡以 SAF 下载文件夹、U 盘、GazeDrop、W1/W2 双窗与传输为主。
- 开始抓崩溃日志（可选但推荐，机主自己在电脑终端执行；头显在用时不要由自动化代跑 adb）：

  ```sh
  adb logcat -c
  adb logcat -v time | grep -E "AndroidRuntime|FATAL EXCEPTION|ANR in|spatialfiles" > soak-logcat.txt
  ```

### 1.2 启动

1. 头显中启动「空间文件柜」；首启按引导授权「下载」文件夹（SAF 系统选择器），
   确认来源列表出现「下载 / Downloads」与「GazeDrop 收件箱」。
2. 等 W1 主窗网格加载出中文文件；用手柄 / 注视 + 捏合切换网格 / 列表、切换排序、
   输入一次搜索词（如 `pdf`）再清空。
3. 打开一个图片进入 W2 预览窗（固定 id `spatialfiles_preview`），确认 W2 与 W1 同时存在。
4. 记录 `t=0` 的内存基线（命令见 1.4）。

### 1.3 每 5 分钟动作表（共 6 个检查点，t=0/5/10/15/20/25/30）

每个检查点约 30–60 秒，动作要「真实使用」而不是只停在一个页面：

| 时间 | 必做动作 | 重点观察 |
| --- | --- | --- |
| t=0 | 授权来源、浏览根目录、打开图片 W2、记录 meminfo 基线 | 首帧是否完整、无半行裁切 |
| t=5 | W1 下钻 `毕设资料/数据` 再面包屑回根；搜索 `资料`；切列表 / 网格 | 目录切换无卡顿、面包屑正确 |
| t=10 | W2 打开 12 页 PDF，连续翻页 1–12 再回 1；缩放 PDF 两次后复位 | 翻页骨架 → 整页渲染；旧页位图不残留；无花屏 |
| t=15 | 打开 `演示素材.zip`，展开 / 折叠两层目录，点一个文件行内预览再返回 ZIP | 中文层级不重叠、不截断；展开集合正确 |
| t=20 | 选一个文件「复制到 GazeDrop」，再复制一个 U 盘文件到下载；在 W2 传输卡看进度 / 完成；对一个任务取消、对一个失败任务重试（可先复制到不可写目标制造失败） | 五态迁移正确；计数 `活动/总数` 收敛；列表不无限变长 |
| t=25 | 设置里切换 English ↔ 简体中文各一次；切换三档字号；开关「降低透明度」「减弱动效」「触觉」「音效」各一次；用系统分享把一张图投递到 SpatialFiles | 语言即时切换不重建；spinner 在减弱动效下变静态；分享直达 W2 |
| t=30 | 图片舞台连续捏合缩放 / 拖拽 / 旋转 / 双击复位；按手柄 B/Y 走「对话框 → 菜单 → W2 → 路由 → 目录」返回链；最后停在主窗 | 全程无崩溃；返回优先级正确；记录 t=30 meminfo 与温度 |

检查点之间自由浏览：滚动网格 / LazyColumn、反复打开关闭预览、在 W1/W2 间切换焦点。
中途可把头盔摘下 1–2 分钟模拟暂停，再戴上继续（对应自动化里的 pause 节拍）。

### 1.4 可选 adb 采样命令（机主本人执行）

```sh
# 每 5 分钟记录一次内存（关注 TOTAL PSS、Java Heap、Native Heap、Graphics）
adb shell dumpsys meminfo io.github.boulea7.spatialfiles | tee -a soak-meminfo.txt

# 帧统计：Janky frames 比例（滚动 / 翻页后执行）
adb shell dumpsys gfxinfo io.github.boulea7.spatialfiles | tee -a soak-gfxinfo.txt

# CPU 占用快照
adb shell top -n 1 -b | grep -i spatialfiles

# 温度 / 热状态（不同 PICO 固件字段略有差异）
adb shell dumpsys thermalservice | grep -Ei "status|temperature" | head -20

# 确认进程仍在、窗口仍注册
adb shell pidof io.github.boulea7.spatialfiles
adb shell dumpsys activity activities | grep -i spatialfiles
```

建议把 6 个时间点的 `TOTAL PSS`（KB）填入下表：

| 时间 | TOTAL PSS (MB) | Java Heap (MB) | Native (MB) | Graphics (MB) | 温度/热状态 | 主观卡顿 | 音频 | 输入 |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| t=0 |  |  |  |  |  |  |  |  |
| t=5 |  |  |  |  |  |  |  |  |
| t=10 |  |  |  |  |  |  |  |  |
| t=15 |  |  |  |  |  |  |  |  |
| t=20 |  |  |  |  |  |  |  |  |
| t=25 |  |  |  |  |  |  |  |  |
| t=30 |  |  |  |  |  |  |  |  |

### 1.5 观察项与通过 / 失败标准

**重点观察四类 30 分钟风险：**

- **卡顿（stutter）**：网格快速滚动、PDF 连续翻页、图片捏合缩放、ZIP 树展开时是否出现
  可感知掉帧 / 动画冻结；`gfxinfo` 的 Janky frames 不应随时间累积恶化。
- **音频 dropout**：每次刻意捏合提交应有一声确认音（设置可关）；30 分钟内不应出现
  提示音丢失、重复叠音或音频服务异常（日志无 `AudioResource` / `AudioEffect` 连续报错）。
- **输入丢失**：注视高亮、捏合点击、手柄 B/Y 返回在全部检查点都应即时响应；
  不应出现某次点击无反应、返回链错位或 W2 关不掉。
- **热 / 功耗**：头显外壳温热正常；不应出现烫手握持、热降频导致的持续卡顿、
  系统热警告或应用被系统杀掉。

**通过（PASS）标准（全部满足）：**

1. 连续 30 分钟应用进程存活：`pidof` 始终有值，logcat 无 `FATAL EXCEPTION` / `ANR in`，
   无系统崩溃对话框；
2. 7 个检查点动作全部完成，W1/W2 窗口不消失、不重复创建固定 id 窗口；
3. 内存：6 次采样的 TOTAL PSS 不出现「每个检查点单调上涨且涨幅 > 15%」的泄漏曲线；
   t=30 相对 t=0 增长建议 < 30%，且后 3 个点趋于平台；
4. 滚动 / 翻页 / 缩放在主观上无持续卡顿；音频与输入无持续性丢失；
5. 无热节流导致的功能不可用。

**失败（FAIL）任一即记录并回传：** 崩溃 / ANR；进程消失或被系统杀死；
W2 窗口泄漏 / 重复；内存线性增长无平台；音频或输入长时间失效；热保护退出。
失败时保留 `soak-logcat.txt`、`soak-meminfo.txt` 与复现时间点。

## 2. 代码级 30 分钟风险审计表

审计范围：`core/`、`state/` 全部会话核心状态机，以及 `platform/`、`spatial/`、`ui/`、
`Main.kt` 中运行期资源 / 协程 / 动画 / 监听。行号对应当前提交。

### 2.1 集合 / 缓存 / 历史边界（浸泡断言的上限）

| 结构 | 代码位置 | 容量上限 | 审计结论 |
| --- | --- | --- | --- |
| 传输队列任务表 `tasks` / 速度表 `meters` | `core/transfer/TransferQueue.kt:104-105` | **终态历史最多 100 条**（`DEFAULT_MAX_TERMINAL_HISTORY=100`，`:320`），超出按入队顺序淘汰最旧终态（`evictTerminalHistoryLocked` `:305`）；QUEUED/RUNNING 永不淘汰，总上界 = 100 + 活动数 | **本次修复**：原 LinkedHashMap 只增不删，30 分钟反复复制 / 重试会无限增长。新增 3 个单测（淘汰、活动保留、默认上限 125 任务裁剪） |
| 复制任务 id | `state/FileCabinetController.kt:626-636`（`confirmCopyMove`） | 注入 `Clock` + `AtomicLong` 单调序列（`:104`），id = `tr-cm-<假/真时钟ms>-<序列>` | **本次修复**：旧 id 用 `currentTimeMillis + entry.id.hashCode()`，同毫秒重复复制同一条目会撞 id，`TransferQueue.enqueue` 覆盖旧任务、两个执行协程串状态。新增唯一性测试 |
| 复制并发 | `state/FileCabinetController.kt:754`（`Semaphore(2)`）、`:663`（`withPermit`） | 全局同时执行的复制字节流 ≤ 2（`AppSettings.MAX_TRANSFER_CONCURRENCY`），与 `TransferQueue` claim 调度上限一致 | **本次修复**：原每个确认直接 `ioScope.launch { beginTask }`，`beginTask` 不查全局并发，快速连点可让 >2 任务同时 RUNNING。新增阻塞假源 burst 测试断言峰值 ≤ 2 |
| 控制器协程作用域 | `state/FileCabinetController.kt:746-748` | `controllerScope`（Default，SMB 探针）+ `ioScope`（IO，复制） | **本次加固**：新增 `shutdown()`（`:763`）取消 SMB Job 与两个作用域、`scopesActiveForTest()`（`:770`）。生产 `shared` 单例与 Application 同寿，不调用 shutdown；测试每实例结束释放，避免 420ms 探针协程跨用例残留。新增生命周期测试 |
| 缩略图 / 预览位图缓存 | `platform/preview/AndroidImageBitmapLoader.kt:27-29,66` | 每实例 `LruCache` **32 MiB**，按 `Bitmap.byteCount` 计；W1 根与 W2 根各一个 loader，进程内缓存上限约 **64 MiB** | 已确认有界；缓存位图刻意不 recycle（避免 Compose 仍引用时 use-after-recycle），淘汰交 LruCache + GC。真机用 meminfo Graphics/Java 观察 |
| PDF 页位图 | `platform/preview/AndroidPdfPageLoader.kt:41-51`；回收在 `ui/PreviewWindow.kt:408-413` | 每页按 1600px 宽（`PdfPageLogic.RENDER_TARGET_WIDTH_PX=1600`）建 ARGB_8888；旧页 `DisposableEffect(pageBitmap)` 调 `recycle()`；`PdfRenderer` / `Page` / `ParcelFileDescriptor` 全部 `use{}` 关闭 | 已确认无 renderer / fd 泄漏、旧页位图回收；快速连翻的瞬时分配留给真机 meminfo 矩阵 |
| 路由栈 `routeStack` | `state/FileCabinetController.kt:141-147`（`openRoute/popRoute`） | 仅 3 个枚举路由（BROWSE/SMB_FORM/SETTINGS）；`openRoute` 不重复压同顶，深度 ≤ 3；离开 SMB_FORM 取消探针 | 浸泡每拍断言 `size ≤ 3` |
| 面包屑 `crumbs` | `state/FileCabinetController.kt:453-478`（`enterEntry/jumpCrumb/browseBack`） | 夹具宇宙最深 3 个 crumb（root/毕设资料/数据），浸泡实测峰值 3，测试断言 ≤ 6 | 夹具有界；生产为 SAF 目录真实深度（系统文件树实践远小于 256），无硬编码 cap，列为真机观察项 |
| 当前目录条目 `entries` | `state/FileCabinetController.kt:399-419`（`loadCurrent`） | 一次性持有当前目录 `FileEntry` 列表；SPEC 分页约定每页 ≤ 200（`core/browse/FileRules.kt` 的 `Page` / `PageAccumulator` 已实现分页合并与 `reset()`）；UI 用 `LazyColumn` 懒组合 | 浸泡断言每目录 ≤ 200（夹具实测 ≤ 26）。**遗留**：控制器尚未接 `PageAccumulator` 分页，万级文件目录的全量列表内存留待数据切片；LazyColumn 保证组合数有界 |
| ZIP 展开集合 `zipExpanded` / `zipResult` | `state/FileCabinetController.kt:947-949,1005-1025` | `Set<String>` 是 ZIP 树节点路径子集，大小 ≤ 节点总数；当前 ZIP 树来自确定性夹具（最多 12 条目） | 浸泡每拍断言 `zipExpanded.size ≤ 节点数`；真实 ZIP 读取（Commons Compress）随 v1.1 数据切片接入后由 `ZipTreeBuilder` 条目数自然界定 |
| 已保存 SMB 服务器 `smbSavedServers` | `state/FileCabinetController.kt:742` | 用户显式保存 / 删除的列表，代码无硬 cap；初始 1 台夹具 demo | **遗留（可接受）**：v1.0 生产导航无 SMB 入口；浸泡用「保存后立即删除」循环，实测列表恒 ≤ 2。v1.1 接 `ServerStore` 时补数量上限与持久化 |
| 真实来源适配器表 `realSources` | `state/FileCabinetController.kt:201`；upsert/去重 `:305-321`；hydrate 清空 `:246` | 按稳定 `SourceConfig.id` 键控；同一 tree 重复授权 upsert、规范 Download 编码变体去重；数量 = 用户授权来源数 | 浸泡轮换 2 个 U 盘 URI + 规范 Download 并重复授权，实测 `sources` 峰值 5，断言 ≤ 12 |
| 外部 Intent 计数 `openWindowTick` | `state/FileCabinetController.kt:926` | `Int` 单调递增；45 模拟分钟注入 197 次，距溢出（21 亿）极远；断言 ≥ 0 | 已确认 |
| Toast 单值 | `state/FileCabinetController.kt:487`；自动消失 `ui/CabinetScreen.kt:906-912` | 同时只有一条 toast；`LaunchedEffect(toast){ delay(3200); dismissToast() }`，key 变化或离开组合自动取消旧计时 | 已确认无定时器泄漏 |
| 夹具文件系统 `FixtureFileSystem.trees` | `state/CabinetFixtures.kt:287` | 4 个固定源的内存树，仅 JVM 测试 / 截图 / 离线演示使用；生产走 SAF 适配器 | 不进 APK 运行时主链路（夹具类在 main 源集但生产 Application 用真实工厂整体替换来源） |

### 2.2 资源、协程、动画、监听

| 风险类别 | 代码位置 | 审计结论 |
| --- | --- | --- |
| 无限动画每帧分配 | `ui/SmbScreen.kt:368-381`（唯一 `rememberInfiniteTransition` + `infiniteRepeatable` 900ms 旋转）；组合条件 `:387`（`stage != null || smbBusy`） | 旋转器只在 SMB 连接进行中组合，测试完成 / 取消 / 离开路由即离开组合，动画协程随 DisposableEffect 释放；「减弱动效」开启时渲染静态图标（`:359-367`）。其余只有 `animateColorAsState`（`ui/FilesKit.kt:238`）等有限时长过渡 |
| 协程 / 定时器取消 | SMB 探针 `state/FileCabinetController.kt:793-841`（4×420ms `delay`）；取消路径 `cancelSmbTest` `:843-847`、路由离开 `popRoute/backToBrowse` `:142-155`、表单重置 `resetSmbForm` | 已有评审 #10 生命周期绑定 + `SafSourceWiringTest` 2 个 2.5s 等待测试守护；本次再补 `shutdown()` 作用域释放 |
| Application 级协程 | `platform/SpatialApplication.kt:29,38-58` | `SupervisorJob + Dispatchers.IO` 进程级作用域，只做 settings/sources 原子落盘与启动恢复；Application 与进程同寿，无需取消 |
| SoundPool / MediaPlayer / AudioTrack | 全仓 grep 无直接持有；音频走 `spatial/SpatialAudioCuePlayer.kt`：PICO `AudioResource.load`（`:41`）+ `release(){ res.close() }`（`:70-80`），`rememberSpatialAudioCuePlayer` 用 `DisposableEffect.onDispose` 调 release（`:102-104`）；系统提示音经 `SpatialAudioEffectPlayer.playSystem` 且 try/catch | 已确认资源有释放；W1/W2 各一个 player 实例（`Main.kt:94,121`），各自 release；原生 close 竞态吞异常 |
| 触觉资源 | `spatial/SpatialHapticFeedback.kt:29-62` | 不持有 Vibrator / 播放器，仅调用 SDK `feedback`，参数 level/frequency/duration 全部 `coerceIn` 钳制，非头显环境吞异常 |
| Bitmap 持有 | 见 2.1 缓存行；缩略图经 `ui/FilesKit.kt:100-108` `rememberLoadedImageBitmap` 的 `LaunchedEffect` 按 `(entry.id, maxEdge, loader)` 加载，key 变化取消旧协程 | 缓存有界；PDF 位图回收；图片缓存位图不主动 recycle（设计取舍，见上） |
| Activity 回调 / 监听重复注册 | `platform/LaunchActivity.kt:58-70` 注册 `OnBackInvokedCallback`，`onDestroy` `:148-163` 反注册并置空；SAF `ActivityResultLauncher` 在 `onCreate` 注册一次（`:40-56`），`treeCallback` 一次性清空（`:53-55,92`） | 已确认无重复注册；Compose 侧无传统 listener 注册，回调均随组合 / DisposableEffect 生命周期 |
| 外部 Intent 线程 | `platform/LaunchActivity.kt:123-127` 每次 VIEW/SEND `Thread{...}.start()` 查询游标 | **遗留观察项**：线程短生命周期，`ContentResolver.query(...).use{}` 保证游标关闭；lambda 短暂持有 Activity，查询通常毫秒级。30 分钟浸泡中分享是低频动作。v1.1 数据切片可改为 `lifecycleScope` + 单线程 Executor，届时补 Robolectric 测试 |
| 持久化文件句柄 / 临时文件 | `core/persistence/AtomicJsonStore.kt:105-144` | tmp 用 `FileOutputStream.use{}` + writer use + fsync；rename 提交；失败退 ATOMIC_MOVE / 复制并删 tmp；主文件 → `.bak`；损坏主文件隔离为 `*.corrupt-<ts>`（`:146-160`）。同一 store `@Synchronized` 串行多写者；正常 30 分钟运行不产生 quarantine 文件 |
| 网络 / 权限 | `app/src/main/AndroidManifest.xml` 无任何 `<uses-permission>`（v1.0 不声明 INTERNET） | 浸泡与审计未新增权限；SMB 真实连接随 v1.1 再申请 |

### 2.3 本次修复与对应单测（同一提交）

1. `TransferQueue` 终态历史上限 100 + 最旧终态淘汰；
   测试：`TransferQueueTest.terminalHistoryIsBoundedAndOldestTerminalTasksAreEvicted`、
   `activeTasksAreNeverEvictedWhenTerminalHistoryOverCap`、
   `defaultHistoryCapIsNamedAndPositive`（该类 8 → 11 项）。
2. `FileCabinetController` 注入 `Clock`、复制任务 id 时钟 + 单调序列；
   测试：`SoakSimulationTest.injectedClockAndSequenceMakeCopyIdsUniqueAndShutdownCancelsScopes`。
3. 复制协程全局并发闸门 `Semaphore(2)`；
   测试：`SoakSimulationTest.burstCopiesNeverExceedGlobalConcurrencyCap`（阻塞假源 + 闩锁，断言峰值 RUNNING ≤ 2）。
4. 控制器 `shutdown()` 作用域释放；由上面第 2 个测试一并断言。

## 3. 自动化浸泡模拟结果（SoakSimulationTest）

测试文件：`app/src/test/kotlin/io/github/boulea7/spatialfiles/state/SoakSimulationTest.kt`
（纯 JUnit4 + 纯 Kotlin，不依赖 Robolectric / Android Context；Compose snapshot 状态在纯 JVM 可读写，与既有 `FileCabinetControllerTest` 同形）。

运行方式：

```sh
cd /Users/ln/Developer/Personal/spatialfiles-xr
JAVA_HOME=$HOME/.local/share/mise/installs/java/temurin-21 \
ANDROID_HOME=$HOME/Library/Android/sdk \
./gradlew --offline :app:testDebugUnitTest --tests "io.github.boulea7.spatialfiles.state.SoakSimulationTest"
```

**确定性设置**：固定种子 `SOAK_SEED=20261204`（`java.util.Random`）；`FakeClock` 注入控制器，
领域时间戳 / 任务 id / SMB 时间全部走假时钟，每模拟秒 +1000ms；动作序列逐位可复现
（两次完整运行的汇总行完全一致）。

**本次运行结果**（JDK 21、`--offline`、本机；完整 `testDebugUnitTest` 185 项全绿）：

```
SOAK_SUMMARY seed=20261204 simulatedMs=2700000 realElapsedMs=526 \
  ticks=2700 actions=2524 sessions=7/6 pauses=11 \
  localeSwitches=94 copies=42 smbActions=292 smbTests=67 smbSaves=59 \
  incoming=197 safGrants=152 previewOpens=12 crud=151 backPresses=109 \
  maxTransfers=47 maxSources=5 maxCrumbs=3
```

- 模拟时长 **2700 秒 = 45 模拟分钟**（竞赛 30 分钟要求的 1.5 倍）；2700 个一秒节拍中
  2524 个派发了带种子的用户动作（其余为 11 段 × 15 秒暂停节拍及其触发拍），
  动作密度约每模拟秒 1 个；测试方法真实耗时 **0.53 秒**（要求 < 20 秒）。
- 会话：1 次初始会话 + 6 次每 7.5 分钟的「结束清理 → 重新选源 → 重新播种传输」轮换
  （启动 7 次 / 结束 6 次）；11 次无操作暂停。
- 覆盖动作：中英语言切换 94 次、设置开关 / 字号 / 透明度 300+ 次变更（每次经真实
  `SettingsStore` 原子写盘）、复制 / 移动 42 次（三种同名策略 + 约 1/4 移动语义，
  复制后短轮询等终态）、SMB 表单 / 全角替换 / 探针启动即取消 / 保存即删除 /
  错误建议 292 次（其中 67 次启动四步探针后经路由离开取消）、外部 VIEW Intent 直达
  197 次、SAF 授权 / 去重 152 次、CRUD 151 次、统一返回链 109 次、预览缩放 / 旋转 /
  PDF 翻页回填 / ZIP 展开数百次。
- 持久化：设置与来源变更经真实 `SettingsStore` / `SourceStore`（原子 JSON + `.bak`）落盘；
  每 250 拍从新 store 实例重载并断言与控制器状态相等；结尾对 settings 与最后一份
  sources 载荷做 save→load 全等断言；另有独立 `settingsAndSourcesRoundTripThroughRealJsonStores`
  覆盖全字段往返。
- 每拍不变量断言：无异常逃逸（失败带 tick / bucket / 路由上下文）；传输状态机合法迁移、
  `0 ≤ bytesDone ≤ bytesTotal`、进度分数 ∈ [0,1]、速度 / 时间戳非负、RUNNING ≤ 2；
  路由栈 ≤ 3、面包屑与 currentPath 一致且 ≤ 6、当前目录 ≤ 200、传输列表 ≤ 100+16、
  来源 ≤ 12、SMB 服务器 ≤ 2、`openWindowTick ≥ 0`、图片 / PDF 缩放与旋转钳制、
  PDF 页码 ∈ [1,pageCount]、ZIP 展开集 ≤ 节点数。实测峰值：传输 47、来源 5、面包屑 3，
  均远低于上限。
- 新增 7 个测试：`SoakSimulationTest` 4 项（45 分钟浸泡、持久化往返、时钟 / id /
  shutdown、并发闸门 burst）+ `TransferQueueTest` 3 项历史边界；全仓测试 178 → **185**，
  `./gradlew --offline testDebugUnitTest assembleDebug` 全部通过。

**测试不能覆盖、必须靠第 1 节真机协议验收的部分：**

- Compose / Spatial Compose 的真实帧调度、每帧分配与 GPU 渲染、注视高亮 / 手势 /
  手柄输入的真实时延与丢失；
- Android `BitmapFactory` / `LruCache` / `PdfRenderer` 的真实内存与 native 句柄、
  位图 recycle 与 Compose 引用的时序；
- PICO Spatial 原生 `AudioResource` 加载 / 播放 / close、系统音效服务与触觉服务；
- 真实 SAF / DocumentFile / ContentResolver 游标、持久授权、U 盘插拔与文件系统规模；
- 30 分钟真机热 / 功耗 / 内存曲线、系统杀进程与后台挂起恢复；
- 真实协程调度下的长时序竞争（本测试的 SMB `delay` 用真实时钟但动作序列是逻辑假时钟，
  复制完成用轮询同步；并发闸门另用闩锁测试覆盖）。

## 4. 结论

- 自动化层：45 模拟分钟、2524 个种子动作下无异常、状态机不变量与全部集合边界成立、
  持久化往返一致、测试 < 20 秒；审计发现的 3 个真实无界 / 竞争问题已修复并各有单测。
- 真机层：按第 1 节执行 30 分钟协议并填写采样表，全部 PASS 标准满足后，方可宣称
  满足竞赛 30 分钟 crash-free 要求；采样记录建议随提交 / 参赛材料留存。
