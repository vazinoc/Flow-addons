package io.github.aedev.flow.extensions

import android.content.Context
import java.io.File

class ExtensionManager(context: Context) {

    private val extensionsDir = File(context.filesDir, "extensions")

    init {
        extensionsDir.mkdirs()
    }

    fun getInstalledExtensions(): List<String> =
        extensionsDir.listFiles()
            ?.filter { it.isDirectory }
            ?.map { it.name }
            ?: emptyList()
}
