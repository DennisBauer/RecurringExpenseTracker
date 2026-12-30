package de.dbauer.expensetracker.shared.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import org.jetbrains.compose.resources.StringResource

/** A card with rows that belong together. The rows bring their own padding, so that a tap colors them up to the edge. */
@Composable
internal fun SettingsGroup(
    modifier: Modifier = Modifier,
    header: StringResource? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier = modifier) {
        header?.let { SettingsHeaderElement(header = it) }
        Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp), content = content)
    }
}
