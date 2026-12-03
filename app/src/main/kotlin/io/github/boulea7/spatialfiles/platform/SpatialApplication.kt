package io.github.boulea7.spatialfiles.platform

import android.app.Application
import io.github.boulea7.spatialfiles.core.model.AppSettings
import io.github.boulea7.spatialfiles.core.persistence.SettingsStore
import io.github.boulea7.spatialfiles.mainApp
import io.github.boulea7.spatialfiles.state.FileCabinetController
import com.pico.spatial.ui.foundation.dsl.launch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File

/**
 * 应用入口：在 IO 线程加载 `filesDir/spatialfiles/settings.json`（原子写 + .bak
 * 回退由 [SettingsStore] 保证），注入 [FileCabinetController] 并恢复上次来源；
 * 设置变更经控制器 sink 异步原子落盘，主线程零文件 IO（SPEC §7）。
 * 随后构建 W1 + W2 Spatial 窗口图。
 */
class SpatialApplication : Application() {

    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        val controller = FileCabinetController.shared
        val settingsDir = File(filesDir, SPATIAL_FILES_DIR).apply { mkdirs() }
        val settingsStore = SettingsStore(settingsDir)

        controller.attachSettingsPersistence { settings ->
            ioScope.launch {
                runCatching { settingsStore.save(settings) }
            }
        }
        ioScope.launch {
            val loaded = runCatching { settingsStore.load() }.getOrDefault(AppSettings.DEFAULT)
            controller.loadSettings(loaded)
            controller.restoreLastSource()
        }

        launch(::mainApp)
    }

    companion object {
        const val SPATIAL_FILES_DIR: String = "spatialfiles"
    }
}
