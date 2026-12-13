package io.github.aedev.flow.extensions

import app.cash.quickjs.QuickJs
import org.json.JSONObject
import java.io.Closeable

class ExtensionEngine : Closeable {

    private val engine = QuickJs.create()

    @Synchronized
    fun installApi(api: FlowExtensionApi) {
        engine.set(
            "flowNative",
            FlowExtensionApi::class.java,
            api,
        )

        engine.evaluate(EVENT_API_BOOTSTRAP)
    }

    @Synchronized
    fun evaluate(source: String): Any? {
        return engine.evaluate(source)
    }

    @Synchronized
    fun dispatchEvent(eventName: String, payloadJson: String) {
        val safeEventName = JSONObject.quote(eventName)
        val safePayload = JSONObject.quote(payloadJson)

        engine.evaluate(
            "globalThis.__flowDispatch($safeEventName, $safePayload);"
        )
    }

    @Synchronized
    override fun close() {
        engine.close()
    }

    private companion object {
        val EVENT_API_BOOTSTRAP = """
            (() => {
                const listeners = Object.create(null);

                globalThis.flow = {
                    getCurrentVideoId: () => flowNative.getCurrentVideoId(),

                    isPlaying: () => flowNative.isPlaying(),

                    selectSubtitle: (url) => flowNative.selectSubtitle(url),

                    on: (eventName, callback) => {
                        if (typeof eventName !== "string" ||
                            typeof callback !== "function") {
                            throw new TypeError("Invalid event listener");
                        }

                        if (!listeners[eventName]) {
                            listeners[eventName] = [];
                        }

                        listeners[eventName].push(callback);
                    },

                    off: (eventName, callback) => {
                        const handlers = listeners[eventName];

                        if (!handlers) return;

                        listeners[eventName] =
                            handlers.filter(handler => handler !== callback);
                    }
                };

                globalThis.__flowDispatch = (eventName, payloadJson) => {
                    const handlers = listeners[eventName];

                    if (!handlers) return;

                    const payload = JSON.parse(payloadJson);

                    handlers.slice().forEach(handler => {
                        try {
                            handler(payload);
                        } catch (error) {
                            // Ошибка одного обработчика не должна блокировать остальные.
                        }
                    });
                };
            })();
        """.trimIndent()
    }
}
