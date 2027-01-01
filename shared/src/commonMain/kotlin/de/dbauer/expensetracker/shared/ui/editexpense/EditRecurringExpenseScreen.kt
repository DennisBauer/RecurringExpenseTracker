package de.dbauer.expensetracker.shared.ui.editexpense

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import de.dbauer.expensetracker.shared.ui.elements.PriceChangeHint
import de.dbauer.expensetracker.shared.ui.theme.ExpenseTrackerThemePreview
import de.dbauer.expensetracker.shared.viewmodel.EditRecurringExpenseViewModel
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf
import recurringexpensetracker.shared.generated.resources.Res
import recurringexpensetracker.shared.generated.resources.edit_expense_button_add
import recurringexpensetracker.shared.generated.resources.edit_expense_earlier_payments_leave_open
import recurringexpensetracker.shared.generated.resources.edit_expense_earlier_payments_text
import recurringexpensetracker.shared.generated.resources.edit_expense_earlier_payments_title
import recurringexpensetracker.shared.generated.resources.edit_expense_end_date
import recurringexpensetracker.shared.generated.resources.edit_expense_first_payment
import recurringexpensetracker.shared.generated.resources.edit_expense_title
import recurringexpensetracker.shared.generated.resources.ic_arrow_back
import recurringexpensetracker.shared.generated.resources.ic_calendar_today
import recurringexpensetracker.shared.generated.resources.ic_flag
import recurringexpensetracker.shared.generated.resources.save
import recurringexpensetracker.shared.generated.resources.top_app_bar_navigate_up_content_desc
import recurringexpensetracker.shared.generated.resources.upcoming_mark_as_paid

@OptIn(ExperimentalMaterial3Api::class, ExperimentalComposeUiApi::class)
@Composable
fun EditRecurringExpenseScreen(
    expenseId: Int?,
    canUseNotifications: Boolean,
    onDismiss: () -> Unit,
    onSaved: (expenseId: Int) -> Unit,
    onEditTagsClick: () -> Unit,
    registerForm: (hasUnsavedInput: () -> Boolean) -> Unit,
    snackbarHostState: SnackbarHostState,
    modifier: Modifier = Modifier,
    duplicateFromId: Int? = null,
    viewModel: EditRecurringExpenseViewModel = koinViewModel { parametersOf(expenseId, duplicateFromId) },
) {
    val backState =
        rememberNavigationEventState(
            currentInfo = NavigationEventInfo.None,
        )
    NavigationBackHandler(
        isBackEnabled = viewModel.hasUnsavedChanges,
        state = backState,
        onBackCompleted = viewModel::onBackPressedWithUnsavedChanges,
    )

    LaunchedEffect(viewModel) { viewModel.keepPreviewUpToDate() }

    val currentOnSaved by rememberUpdatedState(onSaved)
    LaunchedEffect(viewModel.savedExpenseId) { viewModel.savedExpenseId?.let { currentOnSaved(it) } }

    val currentRegisterForm by rememberUpdatedState(registerForm)
    LaunchedEffect(viewModel) { currentRegisterForm { viewModel.hasUnsavedChanges } }

    val scrollState = rememberScrollState()
    val scope = rememberCoroutineScope()
    val nameRequester = remember { BringIntoViewRequester() }
    val recurrenceRequester = remember { BringIntoViewRequester() }
    val focusManager = LocalFocusManager.current
    val nameFocusRequester = remember { FocusRequester() }
    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text =
                            stringResource(
                                if (viewModel.isNewExpense) {
                                    Res.string.edit_expense_button_add
                                } else {
                                    Res.string.edit_expense_title
                                },
                            ),
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            if (viewModel.hasUnsavedChanges) {
                                viewModel.onBackPressedWithUnsavedChanges()
                            } else {
                                onDismiss()
                            }
                        },
                    ) {
                        Icon(
                            painter = painterResource(Res.drawable.ic_arrow_back),
                            contentDescription = stringResource(Res.string.top_app_bar_navigate_up_content_desc),
                        )
                    }
                },
                actions = {
                    TextButton(
                        onClick = {
                            viewModel.updateExpense { successful ->
                                if (!successful) {
                                    // The button is always visible, so the invalid input may be out of sight.
                                    scope.launch {
                                        when {
                                            viewModel.hasPriceError -> scrollState.animateScrollTo(0)
                                            viewModel.nameInputError.value -> nameRequester.bringIntoView()
                                            else -> recurrenceRequester.bringIntoView()
                                        }
                                    }
                                }
                            }
                        },
                    ) {
                        Text(text = stringResource(Res.string.save))
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        modifier = modifier,
    ) { paddingValues ->
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier =
                Modifier
                    .padding(paddingValues)
                    .consumeWindowInsets(paddingValues)
                    .fillMaxSize()
                    .imePadding()
                    .verticalScroll(scrollState),
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.widthIn(max = 600.dp).padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                PriceOption(
                    price = viewModel.priceTextField,
                    priceInputError = viewModel.priceInputError.value,
                    selectedCurrencyOption = viewModel.selectedCurrencyOption,
                    availableCurrencyOptions = viewModel.availableCurrencyOptions,
                    onSelectCurrencyOption = { viewModel.selectedCurrencyOption = it },
                    onNext = { nameFocusRequester.requestFocus() },
                    currencyInputError = viewModel.currencyError,
                )
                viewModel.priceChangeInput?.let { input ->
                    PriceChangeOption(
                        input = input,
                        onSelectCorrection = viewModel::onSelectPriceCorrection,
                        onSelectStartDate = viewModel::onSelectPriceStartDate,
                    )
                }
                viewModel.nextPriceChange?.let {
                    PriceChangeHint(
                        change = it,
                        currencyCode = viewModel.selectedCurrencyOption.currencyCode,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                viewModel.preview?.let { PreviewCard(preview = it) }
                EditCard {
                    NameOption(
                        name = viewModel.nameTextField,
                        nameInputError = viewModel.nameInputError.value,
                        onNext = { focusManager.moveFocus(FocusDirection.Next) },
                        modifier =
                            Modifier
                                .bringIntoViewRequester(nameRequester)
                                .focusRequester(nameFocusRequester),
                    )
                    DescriptionOption(
                        description = viewModel.descriptionTextField,
                        onDone = { focusManager.clearFocus() },
                    )
                }
                EditCard {
                    RecurrenceOption(
                        selectedPreset = viewModel.recurrencePreset,
                        onSelectPreset = {
                            // The keyboard would cover the custom input.
                            focusManager.clearFocus()
                            viewModel.onSelectRecurrencePreset(it)
                        },
                        everyXRecurrence = viewModel.everyXRecurrenceState,
                        onEveryXRecurrenceChange = { viewModel.everyXRecurrenceState = it },
                        everyXRecurrenceInputError = viewModel.everyXRecurrenceInputError.value,
                        selectedRecurrence = viewModel.selectedRecurrence,
                        onSelectRecurrence = { viewModel.selectedRecurrence = it },
                        onDone = { focusManager.clearFocus() },
                        modifier = Modifier.bringIntoViewRequester(recurrenceRequester),
                    )
                    DateRow(
                        icon = Res.drawable.ic_calendar_today,
                        label = stringResource(Res.string.edit_expense_first_payment),
                        date = viewModel.firstPaymentDate,
                        onSelectDate = { viewModel.firstPaymentDate = it },
                    )
                    DateRow(
                        icon = Res.drawable.ic_flag,
                        label = stringResource(Res.string.edit_expense_end_date),
                        date = viewModel.endDate,
                        onSelectDate = { viewModel.endDate = it },
                    )
                }
                TagsOption(
                    tags = viewModel.tags,
                    onTagClick = viewModel::onTagClick,
                    onEditTagsClick = onEditTagsClick,
                    showSplitHint = viewModel.hasSeveralTags,
                    monthlyPricePerTag = viewModel.monthlyPricePerTag,
                )
                EditCard {
                    ManualConfirmationOption(
                        requireManualConfirmation = viewModel.requireManualConfirmation,
                        onRequireManualConfirmationChange = { viewModel.requireManualConfirmation = it },
                    )
                    if (canUseNotifications) {
                        MultipleRemindersOption(
                            expenseNotificationEnabledGlobally =
                                viewModel.expenseNotificationEnabledGlobally
                                    .collectAsStateWithLifecycle()
                                    .value,
                            notifyForExpense = viewModel.notifyForExpense,
                            onNotifyForExpenseChange = viewModel::onNotifyForExpenseChange,
                            reminders = viewModel.reminders,
                            onAddReminder = viewModel::addReminder,
                            onRemoveReminder = viewModel::removeReminder,
                        )
                    }
                }
            }
        }
    }
    if (viewModel.openEarlierPayments.isNotEmpty()) {
        AlertDialog(
            onDismissRequest = viewModel::onDismissEarlierPaymentsDialog,
            title = {
                Text(text = stringResource(Res.string.edit_expense_earlier_payments_title))
            },
            text = {
                Text(
                    text =
                        stringResource(
                            Res.string.edit_expense_earlier_payments_text,
                            viewModel.openEarlierPayments.size,
                        ),
                )
            },
            confirmButton = {
                TextButton(
                    onClick = { viewModel.saveWithEarlierPayments(arePaid = true) },
                ) {
                    Text(text = stringResource(Res.string.upcoming_mark_as_paid))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { viewModel.saveWithEarlierPayments(arePaid = false) },
                ) {
                    Text(text = stringResource(Res.string.edit_expense_earlier_payments_leave_open))
                }
            },
        )
    }
    if (viewModel.showDismissUnsavedChangesDialog) {
        UnsavedChangesDialog(
            onDiscard = { viewModel.onDiscardChanges(onDismiss) },
            onDismiss = viewModel::onDismissUnsavedChangesDialog,
        )
    }
}

private val EditRecurringExpenseViewModel.hasPriceError: Boolean
    get() = priceInputError.value || currencyError

@Preview
@Composable
private fun EditRecurringExpensePreview() {
    ExpenseTrackerThemePreview {
        Surface(modifier = Modifier.fillMaxSize()) {
            EditRecurringExpenseScreen(
                expenseId = 0,
                canUseNotifications = true,
                onDismiss = {},
                onSaved = {},
                onEditTagsClick = {},
                registerForm = {},
                snackbarHostState = remember { SnackbarHostState() },
            )
        }
    }
}
