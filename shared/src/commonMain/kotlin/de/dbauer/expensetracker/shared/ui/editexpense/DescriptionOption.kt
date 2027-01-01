package de.dbauer.expensetracker.shared.ui.editexpense

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import org.jetbrains.compose.resources.stringResource
import recurringexpensetracker.shared.generated.resources.Res
import recurringexpensetracker.shared.generated.resources.edit_expense_description
import recurringexpensetracker.shared.generated.resources.edit_expense_description_placeholder
import recurringexpensetracker.shared.generated.resources.ic_notes

@Composable
fun DescriptionOption(
    description: TextFieldState,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    TextFieldRow(
        icon = Res.drawable.ic_notes,
        label = stringResource(Res.string.edit_expense_description),
        state = description,
        placeholder = stringResource(Res.string.edit_expense_description_placeholder),
        imeAction = ImeAction.Done,
        onImeAction = onDone,
        maxLines = 2,
        modifier = modifier,
    )
}
