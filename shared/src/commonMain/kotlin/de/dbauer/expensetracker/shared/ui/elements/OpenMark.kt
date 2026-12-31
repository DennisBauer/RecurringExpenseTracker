package de.dbauer.expensetracker.shared.ui.elements

import androidx.compose.material3.CardColors
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics

/** Background of the entry in a list whose page is open beside it. */
internal val openEntryColor: Color
    @Composable get() = MaterialTheme.colorScheme.primaryContainer

@Composable
internal fun openCardColors(): CardColors = CardDefaults.cardColors(containerColor = openEntryColor)

/** Tells screen readers what the color says. Other entries say nothing, because most of the time none is open. */
internal fun Modifier.markedAsOpen(isOpen: Boolean): Modifier = if (isOpen) semantics { selected = true } else this
