package io.github.boulea7.spatialfiles.platform

import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import io.github.boulea7.spatialfiles.state.FileCabinetController
import com.pico.spatial.ui.platform.stub.SpatialLaunchActivity

/**
 * Spatial 入口 Activity（PICO Spatial SDK 6.3.4 [SpatialLaunchActivity]，
 * 实为 FragmentActivity 子类）。
 *
 * - Android 13+/16 [OnBackInvokedCallback] 统一拦截手柄 B/Y 与系统返回，交给
 *   [FileCabinetController.handleSpatialBack]：对话框 → 上下文菜单 → W2 预览窗 →
 *   W1 子路由（SMB 表单 / 设置）→ 目录返回栈 → 根页返回 false 由系统关闭应用。
 * - 注册 SAF `ACTION_OPEN_DOCUMENT_TREE` 目录树授权选择器（F1 / ZIP 解压目标），
 *   结果一次性回调给调用方；Activity 不被控制器长期持有。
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
    }

    /**
     * 拉起系统目录树选择器（可传初始 URI；null 由系统定位默认位置）。
     * [onResult] 在主线程一次性回调选中的 tree URI 或 null（取消 / 拉起失败）。
     */
    fun launchOpenDocumentTree(onResult: (Uri?) -> Unit) {
        val launcher = treeLauncher
        if (launcher == null) {
            onResult(null)
            return
        }
        treeCallback = onResult
        try {
            launcher.launch(null)
        } catch (_: Throwable) {
            treeCallback = null
            onResult(null)
        }
    }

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
