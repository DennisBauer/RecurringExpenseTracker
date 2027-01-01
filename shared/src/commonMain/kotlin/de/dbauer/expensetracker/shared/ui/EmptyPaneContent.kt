package de.dbauer.expensetracker.shared.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import de.dbauer.expensetracker.shared.ui.theme.ExpenseTrackerThemePreview
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import recurringexpensetracker.shared.generated.resources.Res
import recurringexpensetracker.shared.generated.resources.empty_pane_expense
import recurringexpensetracker.shared.generated.resources.empty_pane_setting
import recurringexpensetracker.shared.generated.resources.ic_credit_card
import recurringexpensetracker.shared.generated.resources.ic_settings

/** Shown beside a list or the settings as long as nothing is open. */
@Composable
internal fun EmptyPaneContent(
    isBesideSettings: Boolean,
    modifier: Modifier = Modifier,
) {
    val text = if (isBesideSettings) Res.string.empty_pane_setting else Res.string.empty_pane_expense
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
    ) {
        Icon(
            painter =
                painterResource(
                    if (isBesideSettings) Res.drawable.ic_settings else Res.drawable.ic_credit_card,
                ),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(64.dp),
        )
        Text(
            text = stringResource(text),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Preview(widthDp = 600, heightDp = 400)
@Composable
private fun EmptyPaneContentPreview() {
    EmptyPaneContentPreviewContent(ThemeMode.Light)
}

@Preview(widthDp = 600, heightDp = 400)
@Composable
private fun EmptyPaneContentDarkPreview() {
    EmptyPaneContentPreviewContent(ThemeMode.Dark)
}

@Preview(widthDp = 600, heightDp = 400, locale = "de")
@Composable
private fun EmptyPaneContentGermanPreview() {
    EmptyPaneContentPreviewContent(ThemeMode.Light, isBesideSettings = true)
}

@Preview(widthDp = 348, heightDp = 400, fontScale = 2f, locale = "de")
@Composable
private fun EmptyPaneContentLargeFontPreview() {
    EmptyPaneContentPreviewContent(ThemeMode.Light)
}

@Composable
private fun EmptyPaneContentPreviewContent(
    themeMode: ThemeMode,
    isBesideSettings: Boolean = false,
) {
    ExpenseTrackerThemePreview(themeMode = themeMode) {
        Surface { EmptyPaneContent(isBesideSettings = isBesideSettings) }
    }
}
