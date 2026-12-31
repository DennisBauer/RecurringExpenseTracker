package de.dbauer.expensetracker.shared.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.dbauer.expensetracker.shared.data.Tag
import de.dbauer.expensetracker.shared.model.TagRingEntry
import de.dbauer.expensetracker.shared.ui.elements.ShrinkingText
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import recurringexpensetracker.shared.generated.resources.Res
import recurringexpensetracker.shared.generated.resources.home_tag_none
import recurringexpensetracker.shared.generated.resources.home_tag_other

/**
 * A tag of the legend with its share or its monthly cost. Selects the tag, or opens the smaller ones.
 *
 * @param isAmountBelow whether the amount is below the title, so that both fit into a narrow legend
 */
@Composable
internal fun LegendEntry(
    entry: TagRingEntry,
    isSelected: Boolean,
    showAmount: Boolean,
    isAmountBelow: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val containerColor = if (isSelected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier =
            modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.medium)
                .background(containerColor)
                .selectable(selected = isSelected, role = Role.Button, onClick = onClick)
                .heightIn(min = 48.dp)
                .padding(horizontal = 8.dp),
    ) {
        TagDot(entry = entry, size = 14.dp)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entry.getTitle(),
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (showAmount && isAmountBelow) LegendValue(entry.monthlyCost.toCurrencyString())
        }
        when {
            !showAmount -> LegendValue(entry.percentText())
            !isAmountBelow -> LegendValue(entry.monthlyCost.toCurrencyString())
        }
    }
}

@Composable
private fun LegendValue(
    text: String,
    modifier: Modifier = Modifier,
) {
    // A cut off amount would look like a smaller one.
    ShrinkingText(
        text = text,
        style = MaterialTheme.typography.labelLarge.copy(color = MaterialTheme.colorScheme.onSurfaceVariant),
        modifier = modifier,
    )
}

/** The smaller tags, which are only one entry in the ring. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun OtherTagsSheet(
    entries: List<TagRingEntry.Single>,
    onTagClick: (Tag?) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val sheetState =
        rememberBottomSheetState(
            initialValue = SheetValue.Hidden,
            enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
        )
    val scope = rememberCoroutineScope()
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState, modifier = modifier) {
        Text(
            text = stringResource(Res.string.home_tag_other),
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.padding(horizontal = 24.dp).padding(bottom = 8.dp),
        )
        LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
            items(entries) { entry ->
                OtherTagRow(
                    entry = entry,
                    onClick = {
                        onTagClick(entry.tag)
                        scope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss() }
                    },
                )
            }
        }
    }
}

@Composable
private fun OtherTagRow(
    entry: TagRingEntry.Single,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier =
            modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClick = onClick)
                .heightIn(min = 56.dp)
                .padding(horizontal = 24.dp, vertical = 8.dp),
    ) {
        TagDot(entry = entry, size = 24.dp)
        Text(
            text = entry.getTitle(),
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            text = entry.percentText(),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = entry.monthlyCost.toCurrencyString(),
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.End,
            modifier = Modifier.widthIn(min = 64.dp),
        )
    }
}

@Composable
private fun TagDot(
    entry: TagRingEntry,
    size: Dp,
    modifier: Modifier = Modifier,
) {
    val isUntagged = entry is TagRingEntry.Single && entry.tag == null
    val shape =
        if (isUntagged) {
            Modifier.border(2.dp, entry.getColor(), CircleShape)
        } else {
            Modifier.background(entry.getColor(), CircleShape)
        }
    Box(modifier = modifier.size(size).then(shape))
}

@Composable
internal fun TagRingEntry.getTitle(): String =
    when (this) {
        is TagRingEntry.Single -> tag?.title ?: stringResource(Res.string.home_tag_none)
        is TagRingEntry.Other -> stringResource(Res.string.home_tag_other)
    }

@Composable
internal fun TagRingEntry.getColor(): Color {
    val tag = (this as? TagRingEntry.Single)?.tag
    return if (tag == null) MaterialTheme.colorScheme.outline else Color(tag.color)
}

private fun TagRingEntry.percentText(): String = if (percent == 0) "<1%" else "$percent%"
