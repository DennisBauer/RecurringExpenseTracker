package de.dbauer.expensetracker.shared.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import de.dbauer.expensetracker.shared.conditional
import de.dbauer.expensetracker.shared.ui.elements.markedAsOpen
import de.dbauer.expensetracker.shared.ui.elements.openEntryColor
import org.jetbrains.compose.resources.DrawableResource

/**
 * [value] is the current setting at the end of the row, [subtitle] an explanation below the title.
 *
 * @param isOpen if the page of this setting is shown beside the settings
 */
@Composable
fun SettingsClickableElement(
    title: String,
    icon: DrawableResource,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String = "",
    value: String = "",
    isOpen: Boolean = false,
) {
    val openColor = openEntryColor
    SettingsRow(
        title = title,
        icon = icon,
        subtitle = subtitle,
        value = value,
        modifier =
            modifier
                .conditional(isOpen) { Modifier.background(openColor) }
                .clickable(onClick = onClick)
                .markedAsOpen(isOpen),
    )
}
