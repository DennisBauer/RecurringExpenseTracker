package de.dbauer.expensetracker.shared.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import de.dbauer.expensetracker.shared.data.BottomNavigation
import de.dbauer.expensetracker.shared.data.MainNavRoute
import de.dbauer.expensetracker.shared.ui.theme.ExpenseTrackerThemePreview
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import recurringexpensetracker.shared.generated.resources.Res
import recurringexpensetracker.shared.generated.resources.edit_expense_button_add
import recurringexpensetracker.shared.generated.resources.ic_add

private val railWidth = 80.dp

/** Replaces the bottom bar and the add button in wide windows. */
@Composable
internal fun NavigationSideRail(
    selectedDestination: BottomNavigation?,
    onDestinationClick: (MainNavRoute) -> Unit,
    onAddClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Otherwise there is less space between the buttons.
    val isSpacious = LocalWindowInfo.current.containerDpSize.height >= minSpaciousHeight
    NavigationRail(containerColor = MaterialTheme.colorScheme.surfaceContainer, modifier = modifier) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(if (isSpacious) 12.dp else 0.dp),
            modifier =
                Modifier
                    .width(railWidth)
                    .verticalScroll(rememberScrollState())
                    .padding(top = if (isSpacious) 20.dp else 4.dp),
        ) {
            FloatingActionButton(
                onClick = onAddClick,
                elevation = FloatingActionButtonDefaults.elevation(0.dp, 0.dp, 0.dp, 0.dp),
            ) {
                Icon(
                    painter = painterResource(Res.drawable.ic_add),
                    contentDescription = stringResource(Res.string.edit_expense_button_add),
                )
            }
            Spacer(modifier = Modifier.height(if (isSpacious) 20.dp else 8.dp))
            mainDestinations.forEach { item ->
                NavigationRailItem(
                    selected = item == selectedDestination,
                    onClick = { onDestinationClick(item.route) },
                    icon = { Icon(painter = painterResource(item.icon), contentDescription = null) },
                    label = {
                        Text(
                            text = stringResource(item.name),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            autoSize = railLabelSize(),
                            // Relative to the font size, otherwise it would not shrink.
                            letterSpacing =
                                with(LocalTextStyle.current) {
                                    (letterSpacing.value / fontSize.value).em
                                },
                        )
                    },
                    modifier = Modifier.width(railWidth),
                )
            }
        }
    }
}

/** With a large font the labels shrink until they fit, but not below their size with a normal font. */
@Composable
private fun railLabelSize(): TextAutoSize {
    val fontSize = LocalTextStyle.current.fontSize
    val normalSize = with(LocalDensity.current) { fontSize.value.dp.toSp() }
    return TextAutoSize.StepBased(
        minFontSize = if (normalSize < fontSize) normalSize else fontSize,
        maxFontSize = fontSize,
    )
}

@Preview(widthDp = 80, heightDp = 640)
@Composable
private fun NavigationSideRailPreview() {
    NavigationSideRailPreviewContent(ThemeMode.Light)
}

@Preview(widthDp = 80, heightDp = 640)
@Composable
private fun NavigationSideRailDarkPreview() {
    NavigationSideRailPreviewContent(ThemeMode.Dark)
}

@Preview(widthDp = 80, heightDp = 640, locale = "de")
@Composable
private fun NavigationSideRailGermanPreview() {
    NavigationSideRailPreviewContent(ThemeMode.Light)
}

@Preview(widthDp = 80, heightDp = 640, fontScale = 2f, locale = "de")
@Composable
private fun NavigationSideRailLargeFontPreview() {
    NavigationSideRailPreviewContent(ThemeMode.Light)
}

@Composable
private fun NavigationSideRailPreviewContent(themeMode: ThemeMode) {
    ExpenseTrackerThemePreview(themeMode = themeMode) {
        NavigationSideRail(
            selectedDestination = mainDestinations.first(),
            onDestinationClick = {},
            onAddClick = {},
        )
    }
}
