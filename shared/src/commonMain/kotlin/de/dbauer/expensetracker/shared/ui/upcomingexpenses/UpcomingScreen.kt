package de.dbauer.expensetracker.shared.ui.upcomingexpenses

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.dbauer.expensetracker.shared.viewmodel.UpcomingPaymentsViewModel
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import recurringexpensetracker.shared.generated.resources.Res
import recurringexpensetracker.shared.generated.resources.upcoming_go_to_today
import recurringexpensetracker.shared.generated.resources.upcoming_title

/**
 * @param banner below the top bar
 * @param openExpenseId the expense that is shown beside the list
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun UpcomingScreen(
    onExpenseClick: (expenseId: Int) -> Unit,
    onExpenseLongClick: (expenseId: Int) -> Unit,
    updateWidget: () -> Unit,
    banner: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    openExpenseId: Int? = null,
    viewModel: UpcomingPaymentsViewModel = koinViewModel<UpcomingPaymentsViewModel>(),
) {
    val upcomingPayments by viewModel.upcomingPayments.collectAsStateWithLifecycle()
    val listState = upcomingPayments?.let { rememberUpcomingListState(it) }
    val scope = rememberCoroutineScope()
    Scaffold(
        topBar = {
            Column {
                TopAppBar(
                    title = { Text(text = stringResource(Res.string.upcoming_title)) },
                    actions = {
                        if (listState?.isAtStart == false) {
                            TextButton(onClick = { scope.launch { listState.scrollToStart() } }) {
                                Text(text = stringResource(Res.string.upcoming_go_to_today))
                            }
                        }
                    },
                )
                banner()
            }
        },
        modifier = modifier,
    ) { paddingValues ->
        UpcomingPaymentsScreen(
            listState = listState,
            onExpenseClick = onExpenseClick,
            onExpenseLongClick = onExpenseLongClick,
            updateWidget = updateWidget,
            openExpenseId = openExpenseId,
            modifier = Modifier.padding(paddingValues),
        )
    }
}
