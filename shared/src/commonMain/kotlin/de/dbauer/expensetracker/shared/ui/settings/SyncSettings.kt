package de.dbauer.expensetracker.shared.ui.settings

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.dbauer.expensetracker.shared.model.sync.SyncState
import de.dbauer.expensetracker.shared.systemTimeZone
import de.dbauer.expensetracker.shared.toLocaleString
import de.dbauer.expensetracker.shared.viewmodel.SyncViewModel
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlinx.datetime.toLocalDateTime
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import recurringexpensetracker.shared.generated.resources.Res
import recurringexpensetracker.shared.generated.resources.sync_header
import recurringexpensetracker.shared.generated.resources.sync_last_synced
import recurringexpensetracker.shared.generated.resources.sync_needs_attention
import recurringexpensetracker.shared.generated.resources.sync_off
import recurringexpensetracker.shared.generated.resources.sync_title
import kotlin.time.Instant

/** The entry in the settings, everything else is on the [SyncScreen]. */
@Composable
fun SyncSettings(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isOpen: Boolean = false,
    viewModel: SyncViewModel = koinViewModel<SyncViewModel>(),
) {
    if (!viewModel.isSupported) return

    val state by viewModel.state.collectAsStateWithLifecycle()
    SettingsGroup(header = Res.string.sync_header, modifier = modifier) {
        SettingsClickableElement(
            title = stringResource(Res.string.sync_title),
            subtitle = syncSummary(state),
            onClick = onClick,
            icon = Icons.Rounded.Sync,
            isOpen = isOpen,
        )
    }
}

@Composable
private fun syncSummary(state: SyncState): String =
    when (state) {
        SyncState.Off -> {
            stringResource(Res.string.sync_off)
        }

        is SyncState.Active -> {
            state.lastSyncAt?.let { lastSyncedText(it) }.orEmpty()
        }

        else -> {
            val problem = state.problemMessage().takeIf { state.isTemporaryProblem }
            stringResource(problem ?: Res.string.sync_needs_attention)
        }
    }

@Composable
internal fun lastSyncedText(lastSyncAt: Instant): String =
    stringResource(Res.string.sync_last_synced, lastSyncAt.toDisplayString())

internal fun Instant.toDisplayString(): String {
    val local = toLocalDateTime(systemTimeZone())
    // toLocaleString() formats the day in UTC, so pass on the local day as such.
    val day = local.date.atStartOfDayIn(TimeZone.UTC).toLocaleString()
    return "$day ${local.hour.toString().padStart(2, '0')}:${local.minute.toString().padStart(2, '0')}"
}
