package de.dbauer.expensetracker.shared.ui.elements

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.material3.Card
import androidx.compose.material3.CardColors
import androidx.compose.material3.CardDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import org.jetbrains.compose.resources.stringResource
import recurringexpensetracker.shared.generated.resources.Res
import recurringexpensetracker.shared.generated.resources.expense_more_options

/**
 * Opens an expense when clicked and more options with a long press.
 *
 * @param isOpen if the expense is shown beside the list
 */
@Composable
fun ExpenseCard(
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    isOpen: Boolean = false,
    colors: CardColors = if (isOpen) openCardColors() else CardDefaults.cardColors(),
    content: @Composable ColumnScope.() -> Unit,
) {
    Card(
        colors = colors,
        modifier =
            modifier
                .clip(CardDefaults.shape)
                .combinedClickable(
                    onLongClickLabel = stringResource(Res.string.expense_more_options),
                    onLongClick = onLongClick,
                    onClick = onClick,
                ).markedAsOpen(isOpen),
        content = content,
    )
}
