package io.github.boulea7.spatialfiles.spatial

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import com.pico.spatial.core.ecs.LoadType
import com.pico.spatial.core.ecs.audio.AmbisonicsType
import com.pico.spatial.core.ecs.audio.AudioResourceConfig
import com.pico.spatial.core.ecs.resource.AudioResource
import com.pico.spatial.ui.platform.LocalAudioEffectPlayer
import com.pico.spatial.ui.platform.SpatialAudioEffectPlayer
import com.pico.spatial.ui.platform.SpatialSoundEffect

/**
 * Spatial audio cue controller combining:
 * 1) PICO Spatial Core 6.3.4 [AudioResource] preloaded from bundled `assets/audio/spatial_commit_cue.wav`
 *    (ready to attach to ECS [com.pico.spatial.core.ecs.ObjectAudioComponent] / audio library entities), and
 * 2) [LocalAudioEffectPlayer] system spatial cues for immediate UI commit feedback.
 *
 * Strictly deliberate-commit only (never called on hover per SP-ERG-003).
 */
class SpatialAudioCuePlayer(
    private val uiAudioPlayer: SpatialAudioEffectPlayer,
) {
    private var loadedResource: AudioResource? = null

    val isAudioResourceLoaded: Boolean
        get() = loadedResource != null

    val assetPath: String = COMMIT_CUE_ASSET_PATH

    fun preloadIfNeeded() {
        if (loadedResource != null) return
        try {
            val config = AudioResourceConfig(
                mixerGroupID = "ui_cues",
                ambisonicsType = AmbisonicsType.NONE,
                randomStart = false,
                loopEnable = false,
            )
            loadedResource = AudioResource.load(
                COMMIT_CUE_RESOURCE_NAME,
                COMMIT_CUE_ASSET_PATH,
                LoadType.FROM_ASSETS,
                config,
            )
        } catch (_: Throwable) {
            // Expected outside PICO OS 6 Spatial Engine native runtime; falls back cleanly to system UI cues.
            loadedResource = null
        }
    }

    fun playCommitCue() {
        preloadIfNeeded()
        playSystemSafe(SpatialSoundEffect.StateSuccess)
    }

    fun playSelectionCue() {
        playSystemSafe(SpatialSoundEffect.StateSelected)
    }

    fun playClickCue() {
        playSystemSafe(SpatialSoundEffect.OpClick)
    }

    fun playCloseCue() {
        playSystemSafe(SpatialSoundEffect.OpClose)
    }

    fun release() {
        val res = loadedResource
        loadedResource = null
        if (res != null) {
            try {
                res.close()
            } catch (_: Throwable) {
                // Ignore native teardown races during shutdown.
            }
        }
    }

    private fun playSystemSafe(effect: SpatialSoundEffect) {
        try {
            uiAudioPlayer.playSystem(effect)
        } catch (_: Throwable) {
            // Gracefully no-op when audio service is unavailable.
        }
    }

    companion object {
        const val COMMIT_CUE_RESOURCE_NAME = "spatial_commit_cue"
        const val COMMIT_CUE_ASSET_PATH = "audio/spatial_commit_cue.wav"
    }
}

@Composable
fun rememberSpatialAudioCuePlayer(): SpatialAudioCuePlayer {
    val uiAudioPlayer = LocalAudioEffectPlayer.current
    val cuePlayer = remember(uiAudioPlayer) {
        SpatialAudioCuePlayer(uiAudioPlayer).apply { preloadIfNeeded() }
    }
    DisposableEffect(cuePlayer) {
        onDispose { cuePlayer.release() }
    }
    return cuePlayer
}
