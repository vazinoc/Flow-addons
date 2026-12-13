package io.github.aedev.flow.extensions

import kotlinx.coroutines.ExecutorCoroutineDispatcher
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext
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

    private val dispatcher: ExecutorCoroutineDispatcher =
        Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "Flow-ExtensionRuntime")
        }.asCoroutineDispatcher()

    // Доступ к этой коллекции разрешён только на dispatcher.
    private val runningExtensions = mutableMapOf<String, ExtensionEngine>()

    suspend fun startEnabledExtensions(): List<ExtensionExecutionResult> =
        withContext(dispatcher) {
            stopAllInternal()

            loader.loadEnabledExtensions().map { loadResult ->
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

        dispatcher.close()
    }

    override fun close() {
        dispatcher.close()
    }
}
