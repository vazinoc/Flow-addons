package io.github.aedev.flow.extensions

import android.content.Context
import java.io.File

class ExtensionManager(context: Context) {

    private val extensionsDir = File(context.filesDir, "extensions")

    init {
        if (!extensionsDir.exists()) {
            extensionsDir.mkdirs()
        }
    }

    fun getInstalledExtensions(): List<String> {
        return extensionsDir.listFiles()
            ?.filter { it.isDirectory }
            ?.map { it.name }
            ?: emptyList()
    }
}
