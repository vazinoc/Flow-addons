package io.github.aedev.flow.extensions

import android.content.Context
import org.json.JSONObject
import java.io.File

data class ExtensionScript(
    val id: String,
    val name: String,
    val version: String,
    val entryPoint: String,
    val source: String,
)

sealed class ExtensionLoadResult {
    data class Success(val extension: ExtensionScript) : ExtensionLoadResult()
    data class Error(val extensionId: String, val reason: String) : ExtensionLoadResult()
}

class ExtensionLoader(context: Context) {

    private val extensionsDir = File(context.filesDir, "extensions")
    private val manager = ExtensionManager(context)

    fun loadEnabledExtensions(): List<ExtensionLoadResult> {
        return manager.getInstalledExtensionDetails()
            .filter { it.enabled }
            .map { extension ->
                loadExtension(extension.id)
            }
    }

    fun loadExtension(extensionId: String): ExtensionLoadResult {
        return try {
            if (!extensionId.matches(Regex("[a-zA-Z0-9._-]{3,100}"))) {
                throw Exception("Invalid extension ID")
            }

            if (!manager.isEnabled(extensionId)) {
                throw Exception("Extension is disabled")
            }

            val extensionDir = File(extensionsDir, extensionId)

            if (!extensionDir.isDirectory) {
                throw Exception("Extension directory not found")
            }

            val manifestFile = File(extensionDir, "manifest.json")

            if (!manifestFile.isFile) {
                throw Exception("manifest.json not found")
            }

            val manifest = JSONObject(manifestFile.readText())

            val id = manifest.getString("id")
            val name = manifest.getString("name")
            val version = manifest.getString("version")
            val apiVersion = manifest.getInt("apiVersion")
            val entryPoint = manifest.getString("entry")

            if (id != extensionId) {
                throw Exception("Extension ID mismatch")
            }

            if (apiVersion != 1) {
                throw Exception("Unsupported API version")
            }

            if (name.isBlank() || version.isBlank()) {
                throw Exception("Invalid extension information")
            }

            if (
                entryPoint.isBlank() ||
                entryPoint.startsWith("/") ||
                entryPoint.contains("\\") ||
                entryPoint.split("/").any { it == ".." || it == "." }
            ) {
                throw Exception("Invalid entry point")
            }

            val entryFile = File(extensionDir, entryPoint)

            if (
                !entryFile.canonicalPath.startsWith(
                    extensionDir.canonicalPath + File.separator
                )
            ) {
                throw Exception("Invalid entry point path")
            }

            if (!entryFile.isFile) {
                throw Exception("Entry point not found")
            }

            val source = entryFile.readText(Charsets.UTF_8)

            ExtensionLoadResult.Success(
                ExtensionScript(
                    id = id,
                    name = name,
                    version = version,
                    entryPoint = entryPoint,
                    source = source,
                )
            )
        } catch (e: Exception) {
            ExtensionLoadResult.Error(
                extensionId = extensionId,
                reason = e.message ?: "Unknown error",
            )
        }
    }
}
