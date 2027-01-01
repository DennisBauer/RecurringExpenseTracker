package de.dbauer.expensetracker.shared.ui.editexpense

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import de.dbauer.expensetracker.shared.data.CurrencyValue
import de.dbauer.expensetracker.shared.data.Tag
import de.dbauer.expensetracker.shared.ui.ThemeMode
import de.dbauer.expensetracker.shared.ui.animatePlacement
import de.dbauer.expensetracker.shared.ui.elements.tagChipColorDefaults
import de.dbauer.expensetracker.shared.ui.tags.AddTagDialog
import de.dbauer.expensetracker.shared.ui.theme.ExpenseTrackerThemePreview
import de.dbauer.expensetracker.shared.viewmodel.TagsScreenViewModel
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import recurringexpensetracker.shared.generated.resources.Res
import recurringexpensetracker.shared.generated.resources.ic_add
import recurringexpensetracker.shared.generated.resources.ic_check
import recurringexpensetracker.shared.generated.resources.ic_edit
import recurringexpensetracker.shared.generated.resources.ic_info
import recurringexpensetracker.shared.generated.resources.ic_local_offer
import recurringexpensetracker.shared.generated.resources.tags_add_new
import recurringexpensetracker.shared.generated.resources.tags_edit
import recurringexpensetracker.shared.generated.resources.tags_screen_title
import recurringexpensetracker.shared.generated.resources.tags_show_more
import recurringexpensetracker.shared.generated.resources.tags_split_hint
import recurringexpensetracker.shared.generated.resources.tags_split_hint_amount

/** @param monthlyPricePerTag is part of the hint, unless it is null */
@Composable
fun TagsOption(
    tags: List<Pair<Tag, Boolean>>,
    onTagClick: (Tag) -> Unit,
    onEditTagsClick: () -> Unit,
    showSplitHint: Boolean,
    monthlyPricePerTag: CurrencyValue?,
    modifier: Modifier = Modifier,
    viewModel: TagsScreenViewModel = koinViewModel<TagsScreenViewModel>(),
) {
    EditCard(modifier = modifier) {
        EditRow(
            icon = Res.drawable.ic_local_offer,
            trailing = {
                Row(modifier = Modifier.offset(x = iconButtonOffset)) {
                    IconButton(onClick = onEditTagsClick) {
                        Icon(
                            painter = painterResource(Res.drawable.ic_edit),
                            contentDescription = stringResource(Res.string.tags_edit),
                        )
                    }
                    IconButton(onClick = viewModel::onAddNewTag) {
                        Icon(
                            painter = painterResource(Res.drawable.ic_add),
                            contentDescription = stringResource(Res.string.tags_add_new),
                        )
                    }
                }
            },
        ) {
            Text(
                text = stringResource(Res.string.tags_screen_title),
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        TagsList(
            tags = tags,
            onTagClick = onTagClick,
        )
        if (showSplitHint) SplitHint(monthlyPricePerTag = monthlyPricePerTag)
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
private fun SplitHint(
    monthlyPricePerTag: CurrencyValue?,
    modifier: Modifier = Modifier,
) {
    val hint = stringResource(Res.string.tags_split_hint)
    val amount =
        monthlyPricePerTag?.let {
            stringResource(Res.string.tags_split_hint_amount, it.toCurrencyString())
        }
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = modifier.fillMaxWidth().padding(top = 4.dp, bottom = 8.dp),
    ) {
        Icon(
            painter = painterResource(Res.drawable.ic_info),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = listOfNotNull(hint, amount).joinToString(" "),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TagsList(
    tags: List<Pair<Tag, Boolean>>,
    onTagClick: (Tag) -> Unit,
    modifier: Modifier = Modifier,
) {
    var isExpanded by remember { mutableStateOf(false) }
    var collapsedSize by remember { mutableStateOf(IntSize.Zero) }
    var fullSize by remember { mutableStateOf(IntSize.Zero) }
    val hasOverflow by remember(collapsedSize, fullSize) {
        derivedStateOf {
            fullSize.height > 0 && collapsedSize.height > 0 && fullSize.height > collapsedSize.height
        }
    }

    Column(modifier = modifier) {
        Box {
            FlowRow(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .animateContentSize()
                        .onSizeChanged { collapsedSize = it },
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                maxLines = if (isExpanded) Int.MAX_VALUE else 2,
            ) {
                tags.forEach { (tag, selected) ->
                    key(tag.id) {
                        FilterChip(
                            selected = selected,
                            onClick = { onTagClick(tag) },
                            label = { Text(text = tag.title) },
                            colors = tagChipColorDefaults(Color(tag.color)),
                            leadingIcon = {
                                if (selected) {
                                    Icon(
                                        painter = painterResource(Res.drawable.ic_check),
                                        contentDescription = null,
                                        Modifier.size(InputChipDefaults.AvatarSize),
                                    )
                                }
                            },
                            modifier =
                                Modifier
                                    .animatePlacement(),
                        )
                    }
                }
            }

            FlowRow(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .layout { measurable, constraints ->
                            val placeable = measurable.measure(constraints)
                            fullSize = IntSize(placeable.width, placeable.height)
                            layout(0, 0) {}
                        },
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                tags.forEach { (tag, selected) ->
                    FilterChip(
                        selected = selected,
                        onClick = { },
                        label = { Text(text = tag.title) },
                        leadingIcon = {
                            if (selected) {
                                Icon(
                                    painter = painterResource(Res.drawable.ic_check),
                                    contentDescription = null,
                                    Modifier.size(InputChipDefaults.AvatarSize),
                                )
                            }
                        },
                    )
                }
            }
        }

        if (hasOverflow) {
            TextButton(
                onClick = { isExpanded = true },
                border = BorderStroke(width = 1.dp, color = MaterialTheme.colorScheme.outline),
                modifier = Modifier.align(Alignment.End),
            ) {
                Text(text = stringResource(Res.string.tags_show_more))
            }
        }
    }
}

@Preview
@Composable
private fun TagsOptionPreview() {
    TagsOptionPreviewContent(ThemeMode.Light)
}

@Preview
@Composable
private fun TagsOptionDarkPreview() {
    TagsOptionPreviewContent(ThemeMode.Dark)
}

@Preview(locale = "de")
@Composable
private fun TagsOptionGermanPreview() {
    TagsOptionPreviewContent(ThemeMode.Light)
}

@Preview(fontScale = 2f)
@Composable
private fun TagsOptionLargeFontPreview() {
    TagsOptionPreviewContent(ThemeMode.Light)
}

@Composable
private fun TagsOptionPreviewContent(themeMode: ThemeMode) {
    val tags =
        listOf(
            Tag("Streaming", 0xFFF87171, id = 1),
            Tag("Household", 0xFF4ADE80, id = 2),
            Tag("Phone", 0xFF22D3EE, id = 3),
            Tag("Tag with a long name", 0xFFB99470, id = 4),
        )
    ExpenseTrackerThemePreview(themeMode = themeMode) {
        Surface {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(1, 2).forEach { selectedCount ->
                    TagsOption(
                        tags = tags.mapIndexed { index, tag -> tag to (index < selectedCount) },
                        onTagClick = {},
                        onEditTagsClick = {},
                        showSplitHint = selectedCount > 1,
                        monthlyPricePerTag = CurrencyValue(9f, "USD"),
                    )
                }
            }
        }
    }
}
