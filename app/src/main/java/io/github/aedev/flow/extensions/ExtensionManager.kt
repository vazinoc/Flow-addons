package io.github.aedev.flow.extensions

import android.content.Context
import org.json.JSONObject
import java.io.File

data class InstalledExtension(
    val id: String,
    val name: String,
    val version: String,
)

class ExtensionManager(context: Context) {

    private val extensionsDir = File(context.filesDir, "extensions")

    private val preferences = context.getSharedPreferences(
        "flow_extensions",
        Context.MODE_PRIVATE,
    )

    init {
        extensionsDir.mkdirs()
    }

    fun getInstalledExtensions(): List<String> =
        extensionsDir.listFiles()
            ?.filter { it.isDirectory && it.name != "install_temp" }
            ?.map { it.name }
            ?: emptyList()

    fun getInstalledExtensionDetails(): List<InstalledExtension> =
        extensionsDir.listFiles()
            ?.filter { it.isDirectory && it.name != "install_temp" }
            ?.mapNotNull { directory ->
                runCatching {
                    val manifestFile = File(directory, "manifest.json")
                    val manifest = JSONObject(manifestFile.readText())

                    InstalledExtension(
                        id = directory.name,
                        name = manifest.getString("name"),
                        version = manifest.getString("version"),
                    )
                }.getOrNull()
            }
            ?.sortedBy { it.name.lowercase() }
            ?: emptyList()

    fun isEnabled(extensionId: String): Boolean =
        preferences.getBoolean(extensionId, true)

    fun setEnabled(extensionId: String, enabled: Boolean): Boolean {
        if (extensionId !in getInstalledExtensions()) {
            return false
        }

        preferences.edit()
            .putBoolean(extensionId, enabled)
            .apply()

        return true
    }

    fun uninstall(extensionId: String): Boolean {
        if (!extensionId.matches(Regex("[a-zA-Z0-9._-]{3,100}"))) {
            return false
        }

        val extensionDir = File(extensionsDir, extensionId)

        if (!extensionDir.exists() || !extensionDir.isDirectory) {
            return false
        }

        val deleted = extensionDir.deleteRecursively()

        if (deleted) {
            preferences.edit()
                .remove(extensionId)
                .apply()
        }

        return deleted
    }
}
