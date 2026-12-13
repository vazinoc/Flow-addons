package io.github.aedev.flow.ui.screens.settings.integrations

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.aedev.flow.R
import io.github.aedev.flow.ui.components.settings.SettingsPage

@Composable
internal fun ExtensionsScreen(
    onBack: (() -> Unit)?,
    highlight: String?,
) {
    SettingsPage(
        title = stringResource(R.string.settings_extensions_title),
        onBack = onBack,
        highlight = highlight,
    ) {}
}
