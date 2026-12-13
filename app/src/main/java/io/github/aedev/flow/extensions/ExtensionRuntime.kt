package io.github.aedev.flow.extensions

import io.github.aedev.flow.player.EnhancedPlayerManager
import io.github.aedev.flow.player.EnhancedPlayerState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExecutorCoroutineDispatcher
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.Closeable
import java.util.concurrent.Executors

data class ExtensionExecutionResult(
    val extensionId: String,
    val success: Boolean,
    val result: String? = null,
    val error: String? = null,
)

class ExtensionRuntime(context: android.content.Context) : Closeable {

    private val loader = ExtensionLoader(context.applicationContext)

    private val playerManager = EnhancedPlayerManager.getInstance()

    private val dispatcher: ExecutorCoroutineDispatcher =
        Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "Flow-ExtensionRuntime")
        }.asCoroutineDispatcher()

    private val runtimeScope =
        CoroutineScope(SupervisorJob() + dispatcher)

    private val runningExtensions =
        mutableMapOf<String, ExtensionEngine>()

    private var stateJob: Job? = null

    suspend fun startEnabledExtensions(): List<ExtensionExecutionResult> =
        withContext(dispatcher) {
            stopAllInternal()

            val results = loader.loadEnabledExtensions().map { loadResult ->
                when (loadResult) {
                    is ExtensionLoadResult.Error -> {
                        ExtensionExecutionResult(
                            extensionId = loadResult.extensionId,
                            success = false,
                            error = loadResult.reason,
                        )
                    }

                    is ExtensionLoadResult.Success -> {
                        val extension = loadResult.extension
                        val engine = ExtensionEngine()

                        try {
                            engine.installApi(FlowExtensionApiImpl())

                            val result = engine.evaluate(extension.source)

                            runningExtensions[extension.id] = engine

                            ExtensionExecutionResult(
                                extensionId = extension.id,
                                success = true,
                                result = result?.toString(),
                            )
                        } catch (e: Exception) {
                            engine.close()

                            ExtensionExecutionResult(
                                extensionId = extension.id,
                                success = false,
                                error = e.message ?: "JavaScript execution failed",
                            )
                        }
                    }
                }
            }

            if (runningExtensions.isNotEmpty()) {
                observePlayerState()
            }

            results
        }

    private fun observePlayerState() {
        stateJob?.cancel()

        stateJob = runtimeScope.launch {
            var previousState: EnhancedPlayerState? = playerManager.playerState.value

            playerManager.playerState.collect { currentState ->
                val previous = previousState
                previousState = currentState

                if (previous == null) return@collect

                if (previous.currentVideoId != currentState.currentVideoId) {
                    if (currentState.currentVideoId != null) {
                        dispatchEvent(
                            "videoChanged",
                            JSONObject()
                                .put("videoId", currentState.currentVideoId)
                                .toString(),
                        )
                    }
                }

                if (previous.isPlaying != currentState.isPlaying) {
                    dispatchEvent(
                        if (currentState.isPlaying) "play" else "pause",
                        JSONObject()
                            .put("videoId", currentState.currentVideoId)
                            .put("isPlaying", currentState.isPlaying)
                            .toString(),
                    )
                }

                if (previous.isBuffering != currentState.isBuffering) {
                    dispatchEvent(
                        "buffering",
                        JSONObject()
                            .put("videoId", currentState.currentVideoId)
                            .put("isBuffering", currentState.isBuffering)
                            .toString(),
                    )
                }

                if (previous.selectedSubtitleUrl != currentState.selectedSubtitleUrl) {
                    dispatchEvent(
                        "subtitleChanged",
                        JSONObject()
                            .put("videoId", currentState.currentVideoId)
                            .put("url", currentState.selectedSubtitleUrl)
                            .toString(),
                    )
                }

                if (previous.playbackSpeed != currentState.playbackSpeed) {
                    dispatchEvent(
                        "speedChanged",
                        JSONObject()
                            .put("videoId", currentState.currentVideoId)
                            .put("speed", currentState.playbackSpeed.toDouble())
                            .toString(),
                    )
                }

                if (!previous.hasEnded && currentState.hasEnded) {
                    dispatchEvent(
                        "ended",
                        JSONObject()
                            .put("videoId", currentState.currentVideoId)
                            .toString(),
                    )
                }
            }
        }
    }

    private fun dispatchEvent(eventName: String, payloadJson: String) {
        runningExtensions.values.toList().forEach { engine ->
            runCatching {
                engine.dispatchEvent(eventName, payloadJson)
            }
        }
    }

    suspend fun stopExtension(extensionId: String): Boolean =
        withContext(dispatcher) {
            val engine = runningExtensions.remove(extensionId)
                ?: return@withContext false

            runCatching {
                engine.close()
            }.isSuccess
        }

    suspend fun stopAll() {
        withContext(dispatcher) {
            stopAllInternal()
        }
    }

    private fun stopAllInternal() {
        stateJob?.cancel()
        stateJob = null

        runningExtensions.values.forEach { engine ->
            runCatching {
                engine.close()
            }
        }

        runningExtensions.clear()
    }

    suspend fun getRunningExtensionIds(): List<String> =
        withContext(dispatcher) {
            runningExtensions.keys.toList()
        }

    suspend fun shutdown() {
        withContext(dispatcher) {
            stopAllInternal()
        }

        runtimeScope.cancel()
        dispatcher.close()
    }

    override fun close() {
        runtimeScope.cancel()
        dispatcher.close()
    }
}
