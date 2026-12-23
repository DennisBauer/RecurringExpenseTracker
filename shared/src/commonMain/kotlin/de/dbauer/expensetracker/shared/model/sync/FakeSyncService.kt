package de.dbauer.expensetracker.shared.model.sync

import io.github.vinceglb.filekit.PlatformFile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emptyFlow

class FakeSyncService(
    override val isSupported: Boolean = false,
) : ISyncService {
    override val state: StateFlow<SyncState> = MutableStateFlow(SyncState.Off)
    override val isSyncing: StateFlow<Boolean> = MutableStateFlow(false)
    override val changesApplied: Flow<Unit> = emptyFlow()

    override suspend fun refresh() {}

    override suspend fun hasFile(): Boolean = false

    override fun localChanges(): Flow<Unit> = emptyFlow()

    override suspend fun create(
        file: PlatformFile,
        password: String?,
    ) {}

    override suspend fun enable(file: PlatformFile) {}

    override suspend fun join(choice: JoinChoice) {}

    override suspend fun sync(userInitiated: Boolean) {}

    override suspend fun confirmRemovals() {}

    override suspend fun undoRemovals() {}

    override suspend fun relink(file: PlatformFile) {}

    override suspend fun submitPassword(password: String) {}

    override suspend fun changePassword(password: String?): Boolean = true

    override suspend fun resolveEncryptionRemoved(keepPassword: Boolean) {}

    override suspend fun turnOff() {}

    override suspend fun beforeDefaultCurrencyChange() {}

    override suspend fun safetyCopies(): List<SafetyCopyInfo> = emptyList()

    override suspend fun restoreSafetyCopy(
        id: Int,
        everywhere: Boolean,
    ): Boolean = true
}
