package de.dbauer.expensetracker.shared.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.dbauer.expensetracker.shared.ui.ThemeMode
import de.dbauer.expensetracker.shared.ui.theme.ExpenseTrackerThemePreview
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import recurringexpensetracker.shared.generated.resources.Res
import recurringexpensetracker.shared.generated.resources.ic_check

/** Lets the user pick one of [options]. [onSelect] is called once the sheet is closed and has to dismiss it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun <T> SettingsChoiceSheet(
    title: String,
    options: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val sheetState =
        rememberBottomSheetState(
            initialValue = SheetValue.Hidden,
            enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
        )
    val scope = rememberCoroutineScope()
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, modifier = modifier) {
        SettingsChoices(
            title = title,
            options = options,
            selected = selected,
            label = label,
            onSelect = { option ->
                scope.launch { sheetState.hide() }.invokeOnCompletion { onSelect(option) }
            },
        )
    }
}

@Composable
internal fun <T> SettingsChoices(
    title: String,
    options: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(horizontal = 24.dp).padding(bottom = 8.dp).semantics { heading() },
        )
        Column(modifier = Modifier.selectableGroup()) {
            options.forEach { option ->
                SettingsChoiceRow(
                    text = label(option),
                    isSelected = option == selected,
                    onClick = { onSelect(option) },
                )
            }
        }
    }
}

@Composable
internal fun SettingsChoiceRow(
    text: String,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = 24.dp,
    leadingContent: @Composable () -> Unit = {},
) {
    val colors = MaterialTheme.colorScheme
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier =
            modifier
                .fillMaxWidth()
                .then(if (isSelected) Modifier.background(colors.primaryContainer) else Modifier)
                .selectable(selected = isSelected, role = Role.RadioButton, onClick = onClick)
                .heightIn(min = 56.dp)
                .padding(horizontal = horizontalPadding, vertical = 8.dp),
    ) {
        leadingContent()
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = if (isSelected) colors.onPrimaryContainer else colors.onSurface,
            modifier = Modifier.weight(1f),
        )
        if (isSelected) {
            Icon(
                painter = painterResource(Res.drawable.ic_check),
                contentDescription = null,
                tint = colors.onPrimaryContainer,
            )
        }
    }
}

@Preview
@Composable
private fun SettingsChoicesPreview() {
    SettingsChoicesPreviewContent(ThemeMode.Light)
}

@Preview
@Composable
private fun SettingsChoicesDarkPreview() {
    SettingsChoicesPreviewContent(ThemeMode.Dark)
}

@Preview(fontScale = 2f)
@Composable
private fun SettingsChoicesLargeFontPreview() {
    SettingsChoicesPreviewContent(ThemeMode.Light)
}

@Composable
private fun SettingsChoicesPreviewContent(themeMode: ThemeMode) {
    ExpenseTrackerThemePreview(themeMode = themeMode) {
        Surface(modifier = Modifier.fillMaxSize()) {
            SettingsChoices(
                title = "Theme mode",
                options = ThemeMode.entries,
                selected = ThemeMode.FollowSystem,
                label = { it.name },
                onSelect = {},
            )
        }
    }
}
