package de.dbauer.expensetracker.shared.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import de.dbauer.expensetracker.shared.data.Tag
import de.dbauer.expensetracker.shared.ui.elements.HorizontalLazyRowWithGradient
import de.dbauer.expensetracker.shared.ui.elements.tagChipColorDefaults

@Composable
fun HorizontalAssignedTagList(
    tags: List<Tag>,
    onTagClick: (Tag) -> Unit,
    modifier: Modifier = Modifier,
    horizontalArrangement: Arrangement.Horizontal = Arrangement.spacedBy(8.dp),
    gradientColor: Color = MaterialTheme.colorScheme.surfaceContainerHighest,
) {
    HorizontalLazyRowWithGradient(
        gradientColor = gradientColor,
        horizontalArrangement = horizontalArrangement,
        modifier = modifier,
    ) {
        items(tags, key = { it.id }) { tag ->
            AssignedTag(tag = tag, onClick = { onTagClick(tag) })
        }
    }
}

@Composable
fun AssignedTag(
    tag: Tag,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    FilterChip(
        selected = true,
        onClick = onClick,
        label = { Text(text = tag.title) },
        colors = tagChipColorDefaults(Color(tag.color)),
        modifier = modifier,
    )
}
