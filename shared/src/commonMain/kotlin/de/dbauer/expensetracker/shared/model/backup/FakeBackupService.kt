package de.dbauer.expensetracker.shared.model.backup

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf

class FakeBackupService : IBackupService {
    override val restored: Flow<Unit> = emptyFlow()

    override fun createFileName(): String = "backup.json"

    override suspend fun canCreate(): Boolean = true

    override suspend fun create(): BackupCreation = BackupCreation.Success(ByteArray(0))

    override suspend fun inspect(
        bytes: ByteArray,
        password: String?,
    ): BackupInspection = BackupInspection.Invalid

    override suspend fun restore(backup: RestorableBackup): RestoreResult = RestoreResult.Success
}

class FakeBackupPasswordStore : BackupPasswordStore {
    override val isEncryptionEnabled: Flow<Boolean> = flowOf(true)

    override suspend fun getPassword(): String? = null

    override suspend fun setPassword(password: String) {}

    override suspend fun removePassword() {}
}
