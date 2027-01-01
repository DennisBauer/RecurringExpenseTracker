package de.dbauer.expensetracker.shared.ui.settings

import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Switch
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import org.jetbrains.compose.resources.DrawableResource

@Composable
fun SettingsClickableElementWithToggle(
    title: String,
    checked: Boolean,
    icon: DrawableResource,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    subtitle: String = "",
) {
    SettingsRow(
        title = title,
        icon = icon,
        subtitle = subtitle,
        modifier = modifier.toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange),
    ) {
        // The whole row is the switch.
        Switch(checked = checked, onCheckedChange = null)
    }
}
