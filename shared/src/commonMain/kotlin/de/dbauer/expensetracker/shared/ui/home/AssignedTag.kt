package de.dbauer.expensetracker.shared.ui.home

import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import de.dbauer.expensetracker.shared.data.Tag
import de.dbauer.expensetracker.shared.ui.elements.tagChipColorDefaults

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
