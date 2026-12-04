package io.github.boulea7.spatialfiles.platform

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import io.github.boulea7.spatialfiles.platform.saf.SafFileSource
import io.github.boulea7.spatialfiles.platform.saf.SafPickerUris
import io.github.boulea7.spatialfiles.state.FileCabinetController
import com.pico.spatial.ui.platform.stub.SpatialLaunchActivity

/**
 * Spatial 入口 Activity（PICO Spatial SDK 6.3.4 [SpatialLaunchActivity]，
 * 实为 FragmentActivity 子类）。
 *
 * - Android 13+/16 [OnBackInvokedCallback] 统一拦截手柄 B/Y 与系统返回，交给
 *   [FileCabinetController.handleSpatialBack]：对话框 → 上下文菜单 → W2 预览窗 →
 *   W1 子路由（SMB 表单 / 设置）→ 目录返回栈 → 根页返回 false 由系统关闭应用。
 * - 注册 SAF `ACTION_OPEN_DOCUMENT_TREE` 目录树授权选择器（F1 / ZIP 解压目标）；
 *   选中的 tree URI 立即 `takePersistableUriPermission` 建立持久读写授权（评审 #11），
 *   结果一次性回调给调用方；Activity 不被控制器长期持有。
 * - 处理 `ACTION_VIEW` / `ACTION_SEND`（GazeDrop / 系统分享「用空间文件柜打开」，
 *   SPEC F5 路径 B）：冷启动走 [onCreate]、热启动走 [onNewIntent]，解析 content URI
 *   元信息后交控制器打开 W2 预览。
 */
class LaunchActivity : SpatialLaunchActivity() {

    private var backCallback: OnBackInvokedCallback? = null

    private var treeLauncher: ActivityResultLauncher<Uri?>? = null
    private var treeCallback: ((Uri?) -> Unit)? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        treeLauncher = registerForActivityResult(
            ActivityResultContracts.OpenDocumentTree(),
        ) { uri: Uri? ->
            if (uri != null) {
                // 建立持久读写授权：重启后 SourceStore 中的 treeUri 仍可访问（SPEC §4.1-3）。
                runCatching {
                    contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION or
                            Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                    )
                }
            }
            val callback = treeCallback
            treeCallback = null
            callback?.invoke(uri)
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val callback = OnBackInvokedCallback {
                val handled = FileCabinetController.shared.handleSpatialBack()
                if (!handled) {
                    finish()
                }
            }
            backCallback = callback
            onBackInvokedDispatcher.registerOnBackInvokedCallback(
                OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                callback,
            )
        }

        handleIncomingIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    /**
     * 拉起系统目录树选择器（可传初始 URI；null 由系统定位默认位置）。
     * [onResult] 在主线程一次性回调选中的 tree URI 或 null（取消 / 拉起失败）。
     * 持久授权已在 launcher 回调中建立。回调放在末位以支持 Kotlin 尾随 lambda。
     */
    fun launchOpenDocumentTree(initialUri: Uri? = null, onResult: (Uri?) -> Unit) {
        val launcher = treeLauncher
        if (launcher == null) {
            onResult(null)
            return
        }
        treeCallback = onResult
        try {
            launcher.launch(initialUri)
        } catch (_: Throwable) {
            treeCallback = null
            onResult(null)
        }
    }

    /**
     * 来源授权专用入口：选择器直接定位到主存储「下载」树（[SafPickerUris]），
     * 返回后解析 tree 根文档名（Download / 卷标），连同 URI 交给控制器按类型
     * 替换来源（LocalTree / UsbVolume）。
     */
    fun launchSourceTreePicker() {
        val initialDownloadTree = DocumentsContract.buildTreeDocumentUri(
            SafPickerUris.EXTERNAL_STORAGE_AUTHORITY,
            SafPickerUris.PRIMARY_DOWNLOAD_DOCUMENT_ID,
        )
        launchOpenDocumentTree(initialUri = initialDownloadTree) { uri ->
            val title = uri?.let { SafFileSource.queryTreeDisplayName(this, it) }
            FileCabinetController.shared.onSafTreeResult(uri?.toString(), title)
        }
    }

    /** 解析 VIEW / SEND  Intent 的 content URI 并直达 W2 预览（冷 / 热启动共用）。 */
    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        val uri: Uri = when (intent.action) {
            Intent.ACTION_VIEW -> intent.data
            Intent.ACTION_SEND -> @Suppress("DEPRECATION")
                intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
            else -> null
        } ?: return
        val mime = intent.type ?: runCatching { contentResolver.getType(uri) }.getOrNull()
        // 游标查询放后台线程；控制器状态更新与 W2 打开在 Compose 状态层完成。
        Thread {
            val (name, size) = queryUriDisplayNameAndSize(uri)
            FileCabinetController.shared.openIncomingUri(uri.toString(), name, size, mime)
        }.start()
    }

    private fun queryUriDisplayNameAndSize(uri: Uri): Pair<String?, Long> = runCatching {
        contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
            null,
            null,
            null,
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIndex = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIndex = cursor.getColumnIndex(OpenableColumns.SIZE)
                val name = if (nameIndex >= 0) cursor.getString(nameIndex) else null
                val size = if (sizeIndex >= 0 && !cursor.isNull(sizeIndex)) cursor.getLong(sizeIndex) else 0L
                return@runCatching name to size
            }
        }
        null to 0L
    }.getOrDefault(null to 0L)

    override fun onDestroy() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val callback = backCallback
            if (callback != null) {
                try {
                    onBackInvokedDispatcher.unregisterOnBackInvokedCallback(callback)
                } catch (_: Throwable) {
                    // Dispatcher may already be detached.
                }
            }
            backCallback = null
        }
        treeCallback = null
        treeLauncher = null
        super.onDestroy()
    }
}
