package io.github.boulea7.spatialfiles.platform

import android.app.Application
import io.github.boulea7.spatialfiles.core.model.AppSettings
import io.github.boulea7.spatialfiles.core.persistence.SettingsStore
import io.github.boulea7.spatialfiles.core.persistence.SourceStore
import io.github.boulea7.spatialfiles.mainApp
import io.github.boulea7.spatialfiles.platform.saf.SafFileSource
import io.github.boulea7.spatialfiles.state.FileCabinetController
import com.pico.spatial.ui.foundation.dsl.launch
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.io.File

/**
 * 应用入口：在 IO 线程加载 `filesDir/spatialfiles/` 下的 settings.json 与 sources.json
 * （原子写 + .bak 回退由 [SettingsStore] / [SourceStore] 保证），注入 [FileCabinetController]
 * 并恢复设置、持久化 SAF 来源与上次激活源；设置 / 来源变更经控制器 sink 异步原子落盘，
 * 主线程零文件 IO（SPEC §7）。
 *
 * 生产路径把控制器的默认夹具宇宙替换为真实 SAF 来源（[SafFileSource] 工厂）；
 * JVM 截图 / 单测直接构造控制器，仍使用确定性夹具。
 * 随后构建 W1 + W2 Spatial 窗口图。
 */
class SpatialApplication : Application() {

    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        val controller = FileCabinetController.shared
        val dataDir = File(filesDir, SPATIAL_FILES_DIR).apply { mkdirs() }
        val settingsStore = SettingsStore(dataDir)
        val sourceStore = SourceStore(dataDir)

        controller.attachSettingsPersistence { settings ->
            ioScope.launch {
                runCatching { settingsStore.save(settings) }
            }
        }
        controller.attachSourcePersistence { sources ->
            ioScope.launch {
                runCatching { sourceStore.save(sources) }
            }
        }
        controller.attachRealSourceFactory { config, rootSegments ->
            SafFileSource.create(this@SpatialApplication, config, rootSegments)
        }

        ioScope.launch {
            val loaded = runCatching { settingsStore.load() }.getOrDefault(AppSettings.DEFAULT)
            controller.loadSettings(loaded)
            val persistedSources = runCatching { sourceStore.load() }.getOrDefault(emptyList())
            controller.hydrateProductionSources(persistedSources)
            controller.restoreLastSource()
        }

        launch(::mainApp)
    }

    companion object {
        const val SPATIAL_FILES_DIR: String = "spatialfiles"
    }
}
