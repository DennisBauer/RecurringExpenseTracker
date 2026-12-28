package de.dbauer.expensetracker.shared.ui.editexpense

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import org.jetbrains.compose.resources.stringResource
import recurringexpensetracker.shared.generated.resources.Res
import recurringexpensetracker.shared.generated.resources.details_manual_confirmation
import recurringexpensetracker.shared.generated.resources.edit_expense_require_manual_confirmation_description

@Composable
fun ManualConfirmationOption(
    requireManualConfirmation: Boolean,
    onRequireManualConfirmationChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    SwitchRow(
        icon = Icons.Outlined.CheckCircle,
        label = stringResource(Res.string.details_manual_confirmation),
        description =
            if (requireManualConfirmation) {
                stringResource(Res.string.edit_expense_require_manual_confirmation_description)
            } else {
                null
            },
        checked = requireManualConfirmation,
        onCheckedChange = onRequireManualConfirmationChange,
        modifier = modifier,
    )
}
