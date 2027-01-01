package de.dbauer.expensetracker.shared.ui.editexpense

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import recurringexpensetracker.shared.generated.resources.Res
import recurringexpensetracker.shared.generated.resources.edit_expense_invalid_input
import recurringexpensetracker.shared.generated.resources.ic_error_outline

/** Groups inputs that belong together. */
@Composable
internal fun EditCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp), content = content)
    }
}

@Composable
internal fun EditRow(
    icon: DrawableResource,
    modifier: Modifier = Modifier,
    trailing: @Composable () -> Unit = {},
    content: @Composable ColumnScope.() -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.fillMaxWidth().heightIn(min = 56.dp),
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Column(modifier = Modifier.weight(1f).padding(vertical = 4.dp), content = content)
        trailing()
    }
}

/** Aligns the icon of an icon button at the end of a row with the switches of the other rows. */
internal val iconButtonOffset = 12.dp

/** The whole row toggles the switch. */
@Composable
internal fun SwitchRow(
    icon: DrawableResource,
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null,
    enabled: Boolean = true,
) {
    EditRow(
        icon = icon,
        trailing = { Switch(checked = checked, onCheckedChange = null, enabled = enabled) },
        modifier =
            modifier.toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                onValueChange = onCheckedChange,
            ),
    ) {
        Text(text = label, style = MaterialTheme.typography.bodyLarge)
        description?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** A text field without its own background. The label is part of it, so that it can be tapped as well. */
@Composable
internal fun TextFieldRow(
    icon: DrawableResource,
    label: String,
    state: TextFieldState,
    placeholder: String,
    imeAction: ImeAction,
    onImeAction: () -> Unit,
    modifier: Modifier = Modifier,
    maxLines: Int = 1,
    isError: Boolean = false,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val colors = MaterialTheme.colorScheme
    EditRow(
        icon = icon,
        trailing = {
            if (isError) {
                Icon(
                    painter = painterResource(Res.drawable.ic_error_outline),
                    contentDescription = null,
                    tint = colors.error,
                )
            }
        },
    ) {
        BasicTextField(
            state = state,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = colors.onSurface),
            cursorBrush = SolidColor(if (isError) colors.error else colors.primary),
            keyboardOptions =
                KeyboardOptions(
                    capitalization = KeyboardCapitalization.Words,
                    imeAction = imeAction,
                ),
            onKeyboardAction = { onImeAction() },
            lineLimits =
                if (maxLines == 1) {
                    TextFieldLineLimits.SingleLine
                } else {
                    TextFieldLineLimits.MultiLine(maxHeightInLines = maxLines)
                },
            interactionSource = interactionSource,
            decorator = { innerTextField ->
                Column {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodySmall,
                        color =
                            when {
                                isError -> colors.error
                                isFocused -> colors.primary
                                else -> colors.onSurfaceVariant
                            },
                    )
                    Box {
                        if (state.text.isEmpty()) {
                            Text(
                                text = placeholder,
                                style = MaterialTheme.typography.bodyLarge,
                                color = colors.onSurfaceVariant,
                            )
                        }
                        innerTextField()
                    }
                    if (isError) InvalidInputText()
                }
            },
            modifier = modifier.fillMaxWidth(),
        )
    }
}

@Composable
internal fun InvalidInputText(modifier: Modifier = Modifier) {
    Text(
        text = stringResource(Res.string.edit_expense_invalid_input),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.error,
        modifier = modifier,
    )
}
