package de.dbauer.expensetracker.shared.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/** [value] is the current setting at the end of the row, [subtitle] an explanation below the title. */
@Composable
fun SettingsClickableElement(
    title: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String = "",
    value: String = "",
) {
    SettingsRow(
        title = title,
        icon = icon,
        subtitle = subtitle,
        modifier = modifier.clickable(onClick = onClick),
    ) {
        if (value.isNotEmpty()) {
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
                modifier = Modifier.widthIn(max = 160.dp),
            )
        }
    }
}
