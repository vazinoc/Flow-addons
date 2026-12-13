package io.github.aedev.flow.ui.screens.settings.integrations

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.aedev.flow.R
import io.github.aedev.flow.extensions.ExtensionImporter
import io.github.aedev.flow.extensions.ExtensionManager
import io.github.aedev.flow.extensions.ExtensionRuntime
import io.github.aedev.flow.ui.components.settings.SettingsPage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun ExtensionsScreen(
    onBack: (() -> Unit)?,
    highlight: String?,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
        val manager = remember(context) { ExtensionManager(context) }
    val importer = remember(context) { ExtensionImporter(context) }
    val runtime = remember(context) {
        ExtensionRuntime(context.applicationContext)
    }

    var extensions by remember {
        mutableStateOf(manager.getInstalledExtensionDetails())
    }
    var extensionToDelete by remember { mutableStateOf<String?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var isRunning by remember { mutableStateOf(false) }

    DisposableEffect(runtime) {
        onDispose {
            CoroutineScope(Dispatchers.IO).launch {
                runtime.shutdown()
            }
        }
    }

    val importSuccess = stringResource(R.string.extensions_import_success)
    val importError = stringResource(R.string.extensions_import_error)
    val deleteSuccess = stringResource(R.string.extensions_delete_success)
    val deleteConfirm = stringResource(R.string.extensions_delete_confirm)
    val deleteError = stringResource(R.string.extensions_import_error)

    val filePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    importer.install(uri)
                }

                extensions = withContext(Dispatchers.IO) {
                    manager.getInstalledExtensionDetails()
                }

                message = if (result.success) {
                    importSuccess
                } else {
                    importError.format(result.error ?: "Unknown error")
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        extensions = withContext(Dispatchers.IO) {
            manager.getInstalledExtensionDetails()
        }
    }

    SettingsPage(
        title = stringResource(R.string.settings_extensions_title),
        onBack = onBack,
        highlight = highlight,
    ) {
        item("extensions.import") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                                Button(
                    onClick = {
                        filePicker.launch(
                            arrayOf(
                                "application/zip",
                                "application/x-zip-compressed",
                                "application/octet-stream",
                            ),
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(R.string.extensions_import))
                }

                Button(
                    onClick = {
                        scope.launch {
                            isRunning = true

                            try {
                                val results = withContext(Dispatchers.IO) {
                                    runtime.startEnabledExtensions()
                                }

                                message = results.joinToString("\n\n") { result ->
                                    if (result.success) {
                                        buildString {
                                            append("SUCCESS: ${result.extensionId}")
                                            append("\nResult: ${result.result ?: "No result"}")
                                        }
                                    } else {
                                        "ERROR: ${result.extensionId}\n${result.error}"
                                    }
                                }.ifBlank {
                                    "No enabled extensions found."
                                }
                            } catch (e: Exception) {
                                message = "Runtime error: ${e.message}"
                            } finally {
                                isRunning = false
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = extensions.any { it.enabled } && !isRunning,
                ) {
                    Text(
                        if (isRunning) {
                            "Running..."
                        } else {
                            "Run enabled extensions"
                        },
                    )
                }

                Text(stringResource(R.string.extensions_empty_description))
            }
        }

        if (extensions.isEmpty()) {
            item("extensions.empty") {
                Text(
                    text = stringResource(R.string.extensions_empty),
                    modifier = Modifier.padding(16.dp),
                )
            }
        } else {
            group(
                key = "extensions.installed.group",
                header = R.string.settings_extensions_title,
            ) {
                extensions.forEach { extension ->
                    row("extensions.${extension.id}") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(text = extension.name)

                                Text(
                                    text = stringResource(
                                        R.string.extensions_version,
                                        extension.version,
                                    ),
                                )

                                Text(text = extension.id)
                            }

                            Column(
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Switch(
                                    checked = extension.enabled,
                                    onCheckedChange = { enabled ->
                                        val updated = manager.setEnabled(
                                            extension.id,
                                            enabled,
                                        )

                                        if (updated) {
                                            extensions =
                                                manager.getInstalledExtensionDetails()
                                        }
                                    },
                                )

                                OutlinedButton(
                                    onClick = {
                                        extensionToDelete = extension.id
                                    },
                                ) {
                                    Text(stringResource(R.string.extensions_delete))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    extensionToDelete?.let { extensionId ->
        AlertDialog(
            onDismissRequest = {
                extensionToDelete = null
            },
            title = {
                Text(stringResource(R.string.extensions_delete))
            },
            text = {
                Text(deleteConfirm)
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        scope.launch {
                            val deleted = withContext(Dispatchers.IO) {
                                manager.uninstall(extensionId)
                            }

                            extensions = withContext(Dispatchers.IO) {
                                manager.getInstalledExtensionDetails()
                            }

                            extensionToDelete = null

                            message = if (deleted) {
                                deleteSuccess
                            } else {
                                deleteError.format("Uninstallation failed")
                            }
                        }
                    },
                ) {
                    Text(stringResource(R.string.extensions_delete))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        extensionToDelete = null
                    },
                ) {
                    Text(stringResource(android.R.string.cancel))
                }
            },
        )
    }

    message?.let { dialogMessage ->
        AlertDialog(
            onDismissRequest = {
                message = null
            },
            text = {
                Text(dialogMessage)
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        message = null
                    },
                ) {
                    Text(stringResource(android.R.string.ok))
                }
            },
        )
    }
}
