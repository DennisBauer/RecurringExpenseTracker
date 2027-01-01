package de.dbauer.expensetracker.shared.ui.editexpense

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import org.jetbrains.compose.resources.stringResource
import recurringexpensetracker.shared.generated.resources.Res
import recurringexpensetracker.shared.generated.resources.details_manual_confirmation
import recurringexpensetracker.shared.generated.resources.edit_expense_require_manual_confirmation_description
import recurringexpensetracker.shared.generated.resources.ic_check_circle

@Composable
fun ManualConfirmationOption(
    requireManualConfirmation: Boolean,
    onRequireManualConfirmationChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    SwitchRow(
        icon = Res.drawable.ic_check_circle,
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
