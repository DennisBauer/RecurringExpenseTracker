package de.dbauer.expensetracker.shared.model.backup

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow

class FakeBackupService : IBackupService {
    override val restored: Flow<Unit> = emptyFlow()

    override fun createFileName(): String = "backup.json"

    override suspend fun create(password: String?): ByteArray = ByteArray(0)

    override suspend fun inspect(
        bytes: ByteArray,
        password: String?,
    ): BackupInspection = BackupInspection.Invalid

    override suspend fun restore(backup: RestorableBackup): RestoreResult = RestoreResult.Success
}
