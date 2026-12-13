package io.github.aedev.flow.extensions

import android.os.Handler
import android.os.Looper
import io.github.aedev.flow.player.EnhancedPlayerManager

/**
 * Публичный контракт API Flow для JavaScript-расширений.
 */
interface FlowExtensionApi {
    fun getCurrentVideoId(): String?

    fun isPlaying(): Boolean

    fun selectSubtitle(url: String?)
}

/**
 * Реализация API, доступная JavaScript.
 */
class FlowExtensionApiImpl(
    private val playerManager: EnhancedPlayerManager =
        EnhancedPlayerManager.getInstance(),
) : FlowExtensionApi {

    private val mainHandler = Handler(Looper.getMainLooper())

    override fun getCurrentVideoId(): String? {
        return playerManager.playerState.value.currentVideoId
    }

    override fun isPlaying(): Boolean {
        return playerManager.playerState.value.isPlaying
    }

    override fun selectSubtitle(url: String?) {
        mainHandler.post {
            playerManager.selectSubtitle(url)
        }
    }
}
