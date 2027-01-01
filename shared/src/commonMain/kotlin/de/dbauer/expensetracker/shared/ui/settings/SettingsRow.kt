package de.dbauer.expensetracker.shared.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import de.dbauer.expensetracker.shared.ui.elements.SecondaryText
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource

/** A large text beside the title would leave so little space that the title breaks inside of words. */
private const val MIN_FONT_SCALE_VALUE_BELOW = 1.3f

/**
 * Layout of all rows in a [SettingsGroup]. [modifier] has the click, so that its effect fills the whole row.
 *
 * @param value at the end of the row, or below the title with a large font
 */
@Composable
internal fun SettingsRow(
    title: String,
    icon: DrawableResource,
    modifier: Modifier = Modifier,
    subtitle: String = "",
    value: String = "",
    trailingContent: @Composable RowScope.() -> Unit = {},
) {
    val isValueBelow = LocalDensity.current.fontScale >= MIN_FONT_SCALE_VALUE_BELOW
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier =
            modifier
                .fillMaxWidth()
                .heightIn(min = if (subtitle.isEmpty()) 56.dp else 72.dp)
                .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Icon(
            painter = painterResource(icon),
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle.isNotEmpty()) SecondaryText(text = subtitle)
            if (value.isNotEmpty() && isValueBelow) ValueText(value = value)
        }
        if (value.isNotEmpty() && !isValueBelow) {
            ValueText(value = value, textAlign = TextAlign.End, modifier = Modifier.widthIn(max = 160.dp))
        }
        trailingContent()
    }
}

@Composable
private fun ValueText(
    value: String,
    modifier: Modifier = Modifier,
    textAlign: TextAlign? = null,
) {
    Text(
        text = value,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = textAlign,
        modifier = modifier,
    )
}
