package de.dbauer.expensetracker.shared.ui.editexpense

import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import org.jetbrains.compose.resources.stringResource
import recurringexpensetracker.shared.generated.resources.Res
import recurringexpensetracker.shared.generated.resources.edit_expense_name
import recurringexpensetracker.shared.generated.resources.edit_expense_name_placeholder
import recurringexpensetracker.shared.generated.resources.ic_credit_card

@Composable
fun NameOption(
    name: TextFieldState,
    nameInputError: Boolean,
    onNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    TextFieldRow(
        icon = Res.drawable.ic_credit_card,
        label = stringResource(Res.string.edit_expense_name),
        state = name,
        placeholder = stringResource(Res.string.edit_expense_name_placeholder),
        imeAction = ImeAction.Next,
        onImeAction = onNext,
        isError = nameInputError,
        modifier = modifier,
    )
}
