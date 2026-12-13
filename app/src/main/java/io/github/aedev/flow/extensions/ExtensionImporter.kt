package io.github.aedev.flow.extensions

import android.content.Context
import android.net.Uri
import org.json.JSONObject
import java.io.File
import java.util.zip.ZipInputStream

data class ExtensionImportResult(
    val success: Boolean,
    val extensionId: String? = null,
    val error: String? = null
)

class ExtensionImporter(private val context: Context) {

    private val extensionsDir = File(context.filesDir, "extensions")

    companion object {
        private const val MAX_FILES = 100
        private const val MAX_FILE_SIZE = 5 * 1024 * 1024
        private const val MAX_TOTAL_SIZE = 20 * 1024 * 1024
    }

    fun install(uri: Uri): ExtensionImportResult {
        val tempDir = File(extensionsDir, "install_temp")

        try {
            extensionsDir.mkdirs()

            if (tempDir.exists()) {
                tempDir.deleteRecursively()
            }

            tempDir.mkdirs()

            val resolver = context.contentResolver
            var totalSize = 0L
            var fileCount = 0

            val input = resolver.openInputStream(uri)
                ?: return ExtensionImportResult(false, error = "Cannot open file")

            input.use { stream ->
                ZipInputStream(stream).use { zip ->
                    var entry = zip.nextEntry

                    while (entry != null) {
                        fileCount++

                        if (fileCount > MAX_FILES) {
                            throw Exception("Too many files")
                        }

                        val name = entry.name

                        if (name.startsWith("/") || name.contains("\\") ||
                            name.split("/").any { it == ".." || it == "." }
                        ) {
                            throw Exception("Invalid file path")
                        }

                        if (name.isBlank()) {
                            throw Exception("Empty file name")
                        }

                        val target = File(tempDir, name)

                        if (!target.canonicalPath.startsWith(tempDir.canonicalPath + File.separator)) {
                            throw Exception("Invalid file path")
                        }

                        if (entry.isDirectory) {
                            target.mkdirs()
                        } else {
                            target.parentFile?.mkdirs()

                            target.outputStream().use { output ->
                                val buffer = ByteArray(8192)
                                var count = zip.read(buffer)

                                while (count != -1) {
                                    totalSize += count

                                    if (count > MAX_FILE_SIZE || totalSize > MAX_TOTAL_SIZE) {
                                        throw Exception("Extension is too large")
                                    }

                                    output.write(buffer, 0, count)
                                    count = zip.read(buffer)
                                }
                            }
                        }

                        zip.closeEntry()
                        entry = zip.nextEntry
                    }
                }
            }

            val manifestFile = File(tempDir, "manifest.json")

            if (!manifestFile.exists()) {
                throw Exception("manifest.json not found")
            }

            val manifest = JSONObject(manifestFile.readText())

            val id = manifest.optString("id")
            val name = manifest.optString("name")
            val version = manifest.optString("version")
            val apiVersion = manifest.optInt("apiVersion", -1)
            val entryPoint = manifest.optString("entry")

            if (!id.matches(Regex("[a-zA-Z0-9._-]{3,100}"))) {
                throw Exception("Invalid extension ID")
            }

            if (name.isBlank() || version.isBlank()) {
                throw Exception("Invalid extension information")
            }

            if (apiVersion != 1) {
                throw Exception("Unsupported API version")
            }

            if (entryPoint.isBlank() || entryPoint.contains("..") ||
                entryPoint.startsWith("/") || entryPoint.contains("\\")
            ) {
                throw Exception("Invalid entry point")
            }

            if (!File(tempDir, entryPoint).isFile) {
                throw Exception("Entry point not found")
            }

            val destination = File(extensionsDir, id)

            if (destination.exists()) {
                throw Exception("Extension already installed")
            }

            if (!tempDir.renameTo(destination)) {
                throw Exception("Installation failed")
            }

            return ExtensionImportResult(
                success = true,
                extensionId = id
            )

        } catch (e: Exception) {
            return ExtensionImportResult(
                success = false,
                error = e.message ?: "Unknown error"
            )
        } finally {
            if (tempDir.exists()) {
                tempDir.deleteRecursively()
            }
        }
    }
}
