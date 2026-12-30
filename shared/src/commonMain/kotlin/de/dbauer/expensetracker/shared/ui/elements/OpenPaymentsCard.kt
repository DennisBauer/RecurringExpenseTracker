package de.dbauer.expensetracker.shared.ui.elements

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import org.jetbrains.compose.resources.stringResource
import recurringexpensetracker.shared.generated.resources.Res
import recurringexpensetracker.shared.generated.resources.details_open_payments

/** @param pointsUp true if the payments are above the card */
@Composable
internal fun OpenPaymentsCard(
    openCount: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    pointsUp: Boolean = false,
) {
    IconCard(
        icon = Icons.Outlined.WarningAmber,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
        modifier = modifier,
        onClick = onClick,
    ) {
        Text(
            text = stringResource(Res.string.details_open_payments, openCount),
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f),
        )
        Icon(
            imageVector = if (pointsUp) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
            contentDescription = null,
        )
    }
}
