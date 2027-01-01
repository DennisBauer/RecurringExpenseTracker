package de.dbauer.expensetracker.shared.ui.about

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import de.dbauer.expensetracker.shared.getAppVersion
import de.dbauer.expensetracker.shared.ui.ThemeMode
import de.dbauer.expensetracker.shared.ui.elements.centeredContent
import de.dbauer.expensetracker.shared.ui.settings.SettingsGroup
import de.dbauer.expensetracker.shared.ui.settings.SettingsRow
import de.dbauer.expensetracker.shared.ui.theme.ExpenseTrackerThemePreview
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import recurringexpensetracker.shared.generated.resources.Res
import recurringexpensetracker.shared.generated.resources.github
import recurringexpensetracker.shared.generated.resources.ic_favorite_border
import recurringexpensetracker.shared.generated.resources.ic_info
import recurringexpensetracker.shared.generated.resources.ic_launcher
import recurringexpensetracker.shared.generated.resources.ic_lightbulb
import recurringexpensetracker.shared.generated.resources.ic_menu_book
import recurringexpensetracker.shared.generated.resources.ic_person
import recurringexpensetracker.shared.generated.resources.liberapay
import recurringexpensetracker.shared.generated.resources.settings_about_libraries
import recurringexpensetracker.shared.generated.resources.settings_about_made_by
import recurringexpensetracker.shared.generated.resources.settings_about_suggest_or_report
import recurringexpensetracker.shared.generated.resources.settings_about_support
import recurringexpensetracker.shared.generated.resources.settings_about_version

@Composable
fun AboutScreen(
    onLibrariesClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val uriHandler = LocalUriHandler.current

    Column(
        modifier =
            modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .centeredContent()
                .padding(bottom = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Image(
            painter = painterResource(Res.drawable.ic_launcher),
            contentDescription = null,
            modifier =
                Modifier
                    .padding(vertical = 32.dp)
                    .size(120.dp),
        )
        SettingsGroup {
            AboutRow(
                title = stringResource(Res.string.settings_about_version),
                subtitle = getAppVersion(),
                icon = Res.drawable.ic_info,
                onClick = { uriHandler.openUri("https://github.com/dennisbauer/RecurringExpenseTracker") },
                logo = { GitHubLogo() },
            )
            AboutRow(
                title = stringResource(Res.string.settings_about_made_by) + " DennisBauer",
                icon = Res.drawable.ic_person,
                onClick = { uriHandler.openUri("https://github.com/DennisBauer") },
                logo = { GitHubLogo() },
            )
            AboutRow(
                title = stringResource(Res.string.settings_about_suggest_or_report),
                icon = Res.drawable.ic_lightbulb,
                onClick = { uriHandler.openUri("https://github.com/DennisBauer/RecurringExpenseTracker/issues") },
                logo = { GitHubLogo() },
            )
            AboutRow(
                title = stringResource(Res.string.settings_about_support),
                icon = Res.drawable.ic_favorite_border,
                onClick = { uriHandler.openUri("https://liberapay.com/DennisBauer") },
                logo = {
                    Image(
                        painter = painterResource(Res.drawable.liberapay),
                        contentDescription = "Liberapay",
                        modifier = Modifier.size(24.dp),
                    )
                },
            )
            AboutRow(
                title = stringResource(Res.string.settings_about_libraries),
                icon = Res.drawable.ic_menu_book,
                onClick = onLibrariesClick,
            )
        }
    }
}

@Composable
private fun AboutRow(
    title: String,
    icon: DrawableResource,
    onClick: () -> Unit,
    subtitle: String = "",
    logo: @Composable () -> Unit = {},
) {
    SettingsRow(
        title = title,
        icon = icon,
        subtitle = subtitle,
        modifier = Modifier.clickable(onClick = onClick),
    ) {
        logo()
    }
}

/** In the color of the text, because the original one is hardly visible on a dark card. */
@Composable
private fun GitHubLogo() {
    val color = LocalContentColor.current
    // The logo is a dark disc with a white cat. The brighter a pixel is, the more transparent it gets.
    val matrix =
        ColorMatrix().apply {
            listOf(color.red, color.green, color.blue).forEachIndexed { channel, value ->
                this[channel, channel] = 0f
                this[channel, 4] = value * 255f
            }
            this[3, 0] = -1.17f
            this[3, 3] = 1.17f
        }
    Image(
        painter = painterResource(Res.drawable.github),
        contentDescription = "GitHub",
        colorFilter = ColorFilter.colorMatrix(matrix),
        modifier = Modifier.size(24.dp),
    )
}

@Preview
@Composable
private fun AboutScreenPreview() {
    AboutScreenPreviewContent(ThemeMode.Light)
}

@Preview
@Composable
private fun AboutScreenDarkPreview() {
    AboutScreenPreviewContent(ThemeMode.Dark)
}

@Preview(locale = "de")
@Composable
private fun AboutScreenGermanPreview() {
    AboutScreenPreviewContent(ThemeMode.Light)
}

@Preview(fontScale = 2f)
@Composable
private fun AboutScreenLargeFontPreview() {
    AboutScreenPreviewContent(ThemeMode.Light)
}

@Composable
private fun AboutScreenPreviewContent(themeMode: ThemeMode) {
    ExpenseTrackerThemePreview(themeMode = themeMode) {
        Surface(modifier = Modifier.fillMaxSize()) {
            AboutScreen(onLibrariesClick = {})
        }
    }
}
