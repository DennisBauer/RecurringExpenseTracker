package de.dbauer.expensetracker.shared.ui

import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import recurringexpensetracker.shared.generated.resources.Res
import recurringexpensetracker.shared.generated.resources.ic_grid_view
import recurringexpensetracker.shared.generated.resources.ic_table_rows
import recurringexpensetracker.shared.generated.resources.top_app_bar_icon_button_grid_close_content_desc
import recurringexpensetracker.shared.generated.resources.top_app_bar_icon_button_grid_open_content_desc

@Composable
fun ToggleGridModeButton(
    onToggleGridMode: () -> Unit,
    isGridMode: Boolean,
    modifier: Modifier = Modifier,
) {
    IconButton(
        onClick = onToggleGridMode,
        modifier = modifier,
    ) {
        Icon(
            painter = painterResource(if (isGridMode) Res.drawable.ic_table_rows else Res.drawable.ic_grid_view),
            contentDescription =
                if (isGridMode) {
                    stringResource(
                        Res.string.top_app_bar_icon_button_grid_close_content_desc,
                    )
                } else {
                    stringResource(
                        Res.string.top_app_bar_icon_button_grid_open_content_desc,
                    )
                },
        )
    }
}
