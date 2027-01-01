package de.dbauer.expensetracker.shared.ui.tags

import Constants
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.dbauer.expensetracker.shared.data.CurrencyTotal
import de.dbauer.expensetracker.shared.data.Tag
import de.dbauer.expensetracker.shared.ui.ThemeMode
import de.dbauer.expensetracker.shared.ui.elements.CenteredContent
import de.dbauer.expensetracker.shared.ui.elements.EmptyText
import de.dbauer.expensetracker.shared.ui.elements.MissingRateText
import de.dbauer.expensetracker.shared.ui.elements.SecondaryText
import de.dbauer.expensetracker.shared.ui.theme.ExpenseTrackerThemePreview
import de.dbauer.expensetracker.shared.viewmodel.TagWithUsage
import de.dbauer.expensetracker.shared.viewmodel.TagsScreenViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import recurringexpensetracker.shared.generated.resources.Res
import recurringexpensetracker.shared.generated.resources.delete
import recurringexpensetracker.shared.generated.resources.home_summary_monthly
import recurringexpensetracker.shared.generated.resources.ic_add
import recurringexpensetracker.shared.generated.resources.ic_arrow_back
import recurringexpensetracker.shared.generated.resources.ic_delete
import recurringexpensetracker.shared.generated.resources.ic_local_offer
import recurringexpensetracker.shared.generated.resources.tags_add_new
import recurringexpensetracker.shared.generated.resources.tags_delete_undo
import recurringexpensetracker.shared.generated.resources.tags_deleted
import recurringexpensetracker.shared.generated.resources.tags_empty_description
import recurringexpensetracker.shared.generated.resources.tags_empty_title
import recurringexpensetracker.shared.generated.resources.tags_expense_count
import recurringexpensetracker.shared.generated.resources.tags_screen_title
import recurringexpensetracker.shared.generated.resources.top_app_bar_navigate_up_content_desc

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TagsScreen(
    onNavigateBack: () -> Unit,
    snackbarHostState: SnackbarHostState,
    modifier: Modifier = Modifier,
    viewModel: TagsScreenViewModel = koinViewModel<TagsScreenViewModel>(),
) {
    val coroutineScope = rememberCoroutineScope()
    val snackbarDeleteMessage = stringResource(Res.string.tags_deleted)
    val snackbarDeleteAction = stringResource(Res.string.tags_delete_undo)
    val tags by viewModel.tags.collectAsStateWithLifecycle()

    val onDeleteTag = { tag: Tag ->
        snackbarHostState.currentSnackbarData?.dismiss()
        coroutineScope.launch {
            delay(200)
            viewModel.onDeleteTag(tag)
            try {
                val result =
                    snackbarHostState.showSnackbar(
                        message = snackbarDeleteMessage,
                        actionLabel = snackbarDeleteAction,
                        duration = SnackbarDuration.Long,
                    )
                if (result == SnackbarResult.ActionPerformed) {
                    viewModel.onUndoDeleteTag(tag)
                }
            } finally {
                // Also if the screen is closed, because the snackbar disappears with it.
                viewModel.onConfirmDeleteTag(tag)
            }
        }
        Unit
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(Res.string.tags_screen_title),
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                    ) {
                        Icon(
                            painter = painterResource(Res.drawable.ic_arrow_back),
                            contentDescription = stringResource(Res.string.top_app_bar_navigate_up_content_desc),
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = viewModel::onAddNewTag,
                    ) {
                        Icon(
                            painter = painterResource(Res.drawable.ic_add),
                            contentDescription = stringResource(Res.string.tags_add_new),
                        )
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        modifier = modifier,
    ) { paddingValues ->
        val contentModifier = Modifier.padding(paddingValues)
        tags?.let {
            if (it.isEmpty()) {
                EmptyTags(onAddTag = viewModel::onAddNewTag, modifier = contentModifier)
            } else {
                TagList(
                    tags = it,
                    onEditTag = viewModel::onEditTag,
                    onDeleteTag = onDeleteTag,
                    modifier = contentModifier,
                )
            }
        }
    }
    if (viewModel.showAddOrEditTagDialog) {
        AddTagDialog(
            isNewTag = viewModel.isNewTag,
            tagTitle = viewModel.tagTitle,
            tagTitleError = viewModel.tagTitleError,
            onTagTitleChange = viewModel::onTagTitleChange,
            tagColor = viewModel.tagColor,
            tagColorError = viewModel.tagColorError,
            onTagColorChange = viewModel::onTagColorChange,
            onConfirmAddNewTag = viewModel::onConfirmAddNewTag,
            onDismissAddNewTagDialog = viewModel::onDismissAddNewTagDialog,
        )
    }
}

@Composable
private fun EmptyTags(
    onAddTag: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier =
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp)
                    .padding(top = this.maxHeight * 0.2f, bottom = 16.dp),
        ) {
            Icon(
                painter = painterResource(Res.drawable.ic_local_offer),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(64.dp),
            )
            EmptyText(
                title = stringResource(Res.string.tags_empty_title),
                description = stringResource(Res.string.tags_empty_description),
            )
            Button(onClick = onAddTag, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(text = stringResource(Res.string.tags_add_new))
            }
        }
    }
}

/** Looks like one card, but every row can be swiped on its own. */
@Composable
private fun TagList(
    tags: List<TagWithUsage>,
    onEditTag: (Tag) -> Unit,
    onDeleteTag: (Tag) -> Unit,
    modifier: Modifier = Modifier,
) {
    CenteredContent(modifier = modifier) { sideSpace ->
        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp + sideSpace, vertical = 8.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            itemsIndexed(tags, key = { _, item -> item.tag.id }) { index, item ->
                SwipeableTagRow(
                    item = item,
                    onClick = { onEditTag(item.tag) },
                    onDelete = { onDeleteTag(item.tag) },
                    modifier = Modifier.clip(getRowShape(isFirst = index == 0, isLast = index == tags.lastIndex)),
                )
            }
            if (tags.any { it.isIncomplete }) {
                item { MissingRateText(modifier = Modifier.padding(top = 16.dp)) }
            }
        }
    }
}

@Composable
private fun getRowShape(
    isFirst: Boolean,
    isLast: Boolean,
): Shape {
    val none = CornerSize(0.dp)
    val shape = MaterialTheme.shapes.medium
    return shape.copy(
        topStart = if (isFirst) shape.topStart else none,
        topEnd = if (isFirst) shape.topEnd else none,
        bottomStart = if (isLast) shape.bottomStart else none,
        bottomEnd = if (isLast) shape.bottomEnd else none,
    )
}

@Composable
private fun SwipeableTagRow(
    item: TagWithUsage,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val currentOnDelete = rememberUpdatedState(onDelete)
    val dismissState =
        rememberSwipeToDismissBoxState(
            positionalThreshold = { it * .25f },
        )

    LaunchedEffect(dismissState.targetValue) {
        when (dismissState.targetValue) {
            SwipeToDismissBoxValue.StartToEnd,
            SwipeToDismissBoxValue.EndToStart,
            -> {
                currentOnDelete.value()
                delay(200) // Small delay to allow swipe animation to complete

                // Reset the state back to Settled to prevent re-triggering on undo
                dismissState.snapTo(SwipeToDismissBoxValue.Settled)
            }

            SwipeToDismissBoxValue.Settled -> {}
        }
    }

    val deleteLabel = stringResource(Res.string.delete)
    SwipeToDismissBox(
        state = dismissState,
        backgroundContent = { DismissBackground(direction = dismissState.dismissDirection) },
        modifier = modifier,
    ) {
        TagRow(
            item = item,
            modifier =
                Modifier
                    .background(CardDefaults.cardColors().containerColor)
                    .clickable(role = Role.Button, onClick = onClick)
                    .semantics {
                        // Swiping is not possible with a screen reader.
                        customActions =
                            listOf(
                                CustomAccessibilityAction(deleteLabel) {
                                    currentOnDelete.value()
                                    true
                                },
                            )
                    },
        )
    }
}

@Composable
private fun TagRow(
    item: TagWithUsage,
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier =
            modifier
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Box(modifier = Modifier.size(32.dp).background(Color(item.tag.color), CircleShape))
        Column(modifier = Modifier.weight(1f)) {
            Text(text = item.tag.title, style = MaterialTheme.typography.bodyLarge)
            SecondaryText(
                text = pluralStringResource(Res.plurals.tags_expense_count, item.expenseCount, item.expenseCount),
            )
        }
        if (item.expenseCount > 0) {
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = item.monthlyCost?.toCurrencyString() ?: Constants.UNAVAILABLE_SUM,
                    style = MaterialTheme.typography.titleMedium,
                )
                SecondaryText(text = stringResource(Res.string.home_summary_monthly))
            }
        }
    }
}

@Composable
private fun DismissBackground(
    direction: SwipeToDismissBoxValue,
    modifier: Modifier = Modifier,
) {
    // Otherwise it would shine through at the rounded corners.
    if (direction == SwipeToDismissBoxValue.Settled) return
    Box(
        contentAlignment =
            if (direction == SwipeToDismissBoxValue.EndToStart) Alignment.CenterEnd else Alignment.CenterStart,
        modifier =
            modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.error)
                .padding(horizontal = 16.dp),
    ) {
        Icon(
            painter = painterResource(Res.drawable.ic_delete),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onError,
        )
    }
}

@Preview
@Composable
private fun TagsScreenPreview() {
    TagsScreenPreviewContent(ThemeMode.Light)
}

@Preview
@Composable
private fun TagsScreenDarkPreview() {
    TagsScreenPreviewContent(ThemeMode.Dark)
}

@Preview(locale = "de")
@Composable
private fun TagsScreenGermanPreview() {
    TagsScreenPreviewContent(ThemeMode.Light)
}

@Preview(fontScale = 2f)
@Composable
private fun TagsScreenLargeFontPreview() {
    TagsScreenPreviewContent(ThemeMode.Light)
}

@Composable
private fun TagsScreenPreviewContent(themeMode: ThemeMode) {
    val phone = Tag("Phone", 0xFF22D3EE, id = 1)
    val streaming = Tag("Streaming", 0xFFF87171, id = 2)
    val travel = Tag("Travel", 0xFF4ADE80, id = 3)
    val unused = Tag("Unused", 0xFFFBBF24, id = 4)
    ExpenseTrackerThemePreview(themeMode = themeMode) {
        Surface {
            Column {
                TagList(
                    tags =
                        listOf(
                            TagWithUsage(phone, 1, CurrencyTotal(34.99, "USD"), isIncomplete = false),
                            TagWithUsage(streaming, 2, CurrencyTotal(25.41, "USD", true), isIncomplete = true),
                            TagWithUsage(travel, 1, null, isIncomplete = true),
                            TagWithUsage(unused, 0, CurrencyTotal(0.0, "USD"), isIncomplete = false),
                        ),
                    onEditTag = {},
                    onDeleteTag = {},
                )
                EmptyTags(onAddTag = {})
            }
        }
    }
}
