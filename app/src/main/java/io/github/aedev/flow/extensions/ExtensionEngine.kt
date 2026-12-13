package io.github.aedev.flow.extensions

import app.cash.quickjs.QuickJs
import java.io.Closeable

class ExtensionEngine : Closeable {

    private val engine = QuickJs.create()

    @Synchronized
    fun installApi(api: FlowExtensionApi) {
        engine.set(
            "flow",
            FlowExtensionApi::class.java,
            api,
        )
    }

    @Synchronized
    fun evaluate(source: String): Any? {
        return engine.evaluate(source)
    }

    @Synchronized
    override fun close() {
        engine.close()
    }
}
