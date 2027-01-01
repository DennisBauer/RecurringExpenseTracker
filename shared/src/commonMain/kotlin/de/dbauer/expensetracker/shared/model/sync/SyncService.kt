package de.dbauer.expensetracker.shared.model.sync

import de.dbauer.expensetracker.shared.getAppVersion
import de.dbauer.expensetracker.shared.model.backup.BackupCodec
import de.dbauer.expensetracker.shared.model.backup.BackupContent
import de.dbauer.expensetracker.shared.model.backup.BackupSettings
import de.dbauer.expensetracker.shared.model.backup.BackupSyncInfo
import de.dbauer.expensetracker.shared.model.backup.DecodedBackup
import de.dbauer.expensetracker.shared.model.backup.isValid
import de.dbauer.expensetracker.shared.model.backup.pricesByDay
import de.dbauer.expensetracker.shared.model.backup.toBackupDeletions
import de.dbauer.expensetracker.shared.model.backup.toBackupExpenses
import de.dbauer.expensetracker.shared.model.backup.toBackupTags
import de.dbauer.expensetracker.shared.model.backup.toExpensesToRestore
import de.dbauer.expensetracker.shared.model.backup.toTagsToRestore
import de.dbauer.expensetracker.shared.model.database.BackupSnapshot
import de.dbauer.expensetracker.shared.model.database.DeletionEntry
import de.dbauer.expensetracker.shared.model.database.RecurringExpenseDao
import de.dbauer.expensetracker.shared.model.database.SafetyCopyEntry
import de.dbauer.expensetracker.shared.model.database.SafetyCopyReason
import de.dbauer.expensetracker.shared.model.datastore.IUserPreferencesRepository
import de.dbauer.expensetracker.shared.model.getSystemCurrencyCode
import de.dbauer.expensetracker.shared.systemTimeZone
import io.github.vinceglb.filekit.PlatformFile
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Clock
import kotlin.time.Instant

sealed interface SyncState {
    data object Off : SyncState

    data class Active(
        val fileName: String,
        val lastSyncAt: Instant?,
        val isEncrypted: Boolean,
    ) : SyncState

    /** The file already has data. The user decides how this device starts. */
    data class NeedsJoinChoice(
        val fileName: String,
        val fileExpenseCount: Int,
        val localExpenseCount: Int,
    ) : SyncState

    /** Applying the file would remove many expenses. Nothing was changed. */
    data class NeedsConfirmation(
        val removedExpenseCount: Int,
        val localExpenseCount: Int,
    ) : SyncState

    data class NeedsPassword(val wasWrong: Boolean) : SyncState

    /** Another device removed the password of the file. */
    data object EncryptionRemoved : SyncState

    data class Failed(
        val error: SyncError,
        val lastSyncAt: Instant?,
    ) : SyncState
}

enum class JoinChoice {
    /** Keep the data of both and combine it. */
    Merge,

    /** Use the data of the file only. */
    ReplaceThisDevice,

    /** Use the data of this device only, also on all other devices. */
    OverwriteFile,
}

data class SafetyCopyInfo(
    val id: Int,
    val createdAt: Instant,
    /** One of the values of [SafetyCopyReason]. */
    val reason: String,
    val expenseCount: Int,
)

interface ISyncService {
    /** False on platforms that can't keep a file to write to. */
    val isSupported: Boolean
    val state: StateFlow<SyncState>
    val isSyncing: StateFlow<Boolean>

    /** Emits after data from another device was applied. */
    val changesApplied: Flow<Unit>

    /** Loads what is saved, so that the state is right before the first sync. */
    suspend fun refresh()

    /** False if syncing is off or setting it up failed before a file was connected. */
    suspend fun hasFile(): Boolean

    /** Emits when something that is synced changes on this device. */
    fun localChanges(): Flow<Unit>

    /** Starts syncing with a new file. Without a [password] it is not encrypted. */
    suspend fun create(
        file: PlatformFile,
        password: String?,
    )

    /** Starts syncing with a file that another device already uses. */
    suspend fun enable(file: PlatformFile)

    suspend fun join(choice: JoinChoice)

    /**
     * Syncs once. If something waits for the user, an automatic sync only checks whether it still
     * applies and never decides it. The choice how to join a file is left alone until it is made.
     */
    suspend fun sync(userInitiated: Boolean = false)

    suspend fun confirmRemovals()

    /** Keeps the expenses that were deleted elsewhere and brings them back on all devices. */
    suspend fun undoRemovals()

    /** Continues with another file, because the previous one was moved, deleted or damaged. */
    suspend fun relink(file: PlatformFile)

    suspend fun submitPassword(password: String)

    /** Null removes the password. Returns false if it could not be changed and the old one stays. */
    suspend fun changePassword(password: String?): Boolean

    /** [keepPassword]: encrypt the file again, otherwise continue without a password. */
    suspend fun resolveEncryptionRemoved(keepPassword: Boolean)

    suspend fun turnOff()

    /**
     * Expenses in the default currency normally follow it. While syncing they keep the currency they
     * have, because changing a setting on one device must not change amounts on all others.
     */
    suspend fun beforeDefaultCurrencyChange()

    suspend fun safetyCopies(): List<SafetyCopyInfo>

    /**
     * Replaces the data with a safety copy, either [everywhere] or only on this device, which turns
     * sync off. Returns false if nothing was changed.
     */
    suspend fun restoreSafetyCopy(
        id: Int,
        everywhere: Boolean,
    ): Boolean
}

private enum class Plan { Normal, JoinMerge, JoinReplace, JoinOverwrite, Restore }

/** What the user wants from a sync. Kept while it waits for a decision. */
private data class Request(
    val plan: Plan = Plan.Normal,
    val removals: Removals = Removals.Ask,
    /** The expenses the user was asked about. [Removals.Apply] only covers these. */
    val askedRemovals: Set<String> = emptySet(),
    /** The data to go back to on all devices, for [Plan.Restore]. */
    val restore: BackupContent? = null,
    val typedPassword: String? = null,
    /** Encrypt the file again although another device removed the password. */
    val keepPassword: Boolean = false,
    val passwordChange: PasswordChange? = null,
)

/** What to do if other devices deleted many expenses. */
private enum class Removals { Ask, Apply, Undo }

private class PasswordChange(
    /** Null to write the file without encryption. */
    val password: String?,
)

/** Stops a sync until the user decided something. */
private class Pause(
    val state: SyncState,
    /** The expenses a [SyncState.NeedsConfirmation] is about. */
    val askedRemovals: Set<String>? = null,
) : Exception()

private class RemoteFile(
    val content: BackupContent,
    /** Null if the file is not encrypted. */
    val password: String?,
)

class SyncService(
    private val dao: RecurringExpenseDao,
    private val userPreferences: IUserPreferencesRepository,
    private val configStore: SyncConfigStore,
    private val resolver: SyncFileResolver?,
    private val now: () -> Instant = { Clock.System.now() },
) : ISyncService {
    override val isSupported: Boolean = resolver != null

    private val _state = MutableStateFlow<SyncState>(SyncState.Off)
    override val state: StateFlow<SyncState> = _state.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    override val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _changesApplied = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    override val changesApplied: Flow<Unit> = _changesApplied.asSharedFlow()

    private val mutex = Mutex()

    // Only kept in memory. A typed password is saved once it was shown to work.
    private var pending = Request()
    private var restoreApplied = false

    /** The password for a new file that could not be connected, so that trying again still uses it. */
    private var unusedPassword: String? = null

    override suspend fun refresh() {
        if (!isSupported) return
        mutex.withLock {
            if (_state.value != SyncState.Off) return
            val config = configStore.get()
            if (config.fileReference != null && config.joined) {
                _state.value =
                    SyncState.Active(config.fileName.orEmpty(), config.lastSyncAt?.toInstant(), config.encrypted)
            }
        }
    }

    override suspend fun hasFile(): Boolean = configStore.get().fileReference != null

    override fun localChanges(): Flow<Unit> =
        combine(
            listOf<Flow<Any?>>(
                dao.observeActiveAndArchivedExpenses(),
                dao.getAllTags(),
                dao.observePaymentRecords(),
                dao.observeDeletions(),
            ),
        ) { }

    override suspend fun create(
        file: PlatformFile,
        password: String?,
    ) = mutex.withLock { connect(file, password) }

    override suspend fun enable(file: PlatformFile) = mutex.withLock { connect(file, password = null) }

    private suspend fun connect(
        file: PlatformFile,
        password: String?,
    ) {
        val resolver = resolver ?: return
        unusedPassword = password
        try {
            val reference = resolver.toReference(file)
            configStore.setPassword(password)
            configStore.set(
                SyncConfig(
                    fileReference = reference.reference,
                    fileName = reference.displayName,
                    encrypted = password != null,
                ),
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            e.printStackTrace()
            _state.value = SyncState.Failed((e as? SyncFileException)?.error ?: SyncError.AccessDenied, null)
            return
        }
        unusedPassword = null
        cycle(Request())
    }

    override suspend fun join(choice: JoinChoice) {
        mutex.withLock {
            val plan =
                when (choice) {
                    JoinChoice.Merge -> Plan.JoinMerge
                    JoinChoice.ReplaceThisDevice -> Plan.JoinReplace
                    JoinChoice.OverwriteFile -> Plan.JoinOverwrite
                }
            cycle(Request(plan))
        }
    }

    override suspend fun sync(userInitiated: Boolean) {
        if (!isSupported) return
        mutex.withLock {
            val before = _state.value
            val request =
                when (before) {
                    is SyncState.NeedsJoinChoice -> {
                        if (!userInitiated) return
                        pending.copy(removals = Removals.Ask, typedPassword = null)
                    }

                    // Another device may have changed the file since the user was asked.
                    is SyncState.NeedsConfirmation,
                    is SyncState.NeedsPassword,
                    SyncState.EncryptionRemoved,
                    -> {
                        pending.copy(removals = Removals.Ask, typedPassword = null)
                    }

                    SyncState.Off,
                    is SyncState.Active,
                    is SyncState.Failed,
                    -> {
                        Request()
                    }
                }
            cycle(request)
            // The user has not entered another password yet, so the message stays.
            if (!userInitiated && before is SyncState.NeedsPassword && _state.value is SyncState.NeedsPassword) {
                _state.value = before
            }
        }
    }

    override suspend fun confirmRemovals() {
        mutex.withLock { cycle(pending.copy(removals = Removals.Apply)) }
    }

    override suspend fun undoRemovals() {
        mutex.withLock { cycle(pending.copy(removals = Removals.Undo)) }
    }

    override suspend fun relink(file: PlatformFile) {
        val resolver = resolver ?: return
        mutex.withLock {
            val config = configStore.get()
            // Setting up failed before, so there is no previous file to continue from.
            if (config.fileReference == null) return connect(file, unusedPassword)
            try {
                val reference = resolver.toReference(file)
                configStore.set(
                    config.copy(
                        fileReference = reference.reference,
                        fileName = reference.displayName,
                        // Checked like any file the user picks. It must not be overwritten if it is a wrong one.
                        joined = false,
                        relinking = config.joined || config.relinking,
                        lastFileHash = null,
                        lastContentHash = null,
                    ),
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                e.printStackTrace()
                val error = (e as? SyncFileException)?.error ?: SyncError.AccessDenied
                _state.value = SyncState.Failed(error, config.lastSyncAt?.toInstant())
                return
            }
            cycle(Request())
        }
    }

    override suspend fun submitPassword(password: String) {
        mutex.withLock { cycle(pending.copy(typedPassword = password)) }
    }

    override suspend fun changePassword(password: String?): Boolean =
        mutex.withLock {
            cycle(Request(passwordChange = PasswordChange(password)))
            val config = configStore.get()
            _state.value is SyncState.Active && config.encrypted == (password != null) &&
                configStore.getPassword() == password
        }

    override suspend fun resolveEncryptionRemoved(keepPassword: Boolean) {
        mutex.withLock {
            if (_state.value != SyncState.EncryptionRemoved) return
            if (!keepPassword) {
                configStore.set(configStore.get().copy(encrypted = false))
                configStore.setPassword(null)
            }
            cycle(pending.copy(keepPassword = keepPassword))
        }
    }

    override suspend fun turnOff() {
        // Waiting for a running sync can be cancelled, turning off halfway can't.
        mutex.withLock { withContext(NonCancellable) { turnOffLocked() } }
    }

    private suspend fun turnOffLocked() {
        // Without sync, expenses in the default currency follow it again when it changes.
        if (configStore.get().fileReference != null) dao.followDefaultCurrency(effectiveDefaultCurrency())
        configStore.clear()
        pending = Request()
        unusedPassword = null
        _state.value = SyncState.Off
    }

    // Doesn't wait for a running sync, which notices the change and starts again.
    override suspend fun beforeDefaultCurrencyChange() {
        if (configStore.get().fileReference != null) dao.keepCurrency(effectiveDefaultCurrency())
    }

    override suspend fun safetyCopies(): List<SafetyCopyInfo> =
        dao.getSafetyCopies().map {
            SafetyCopyInfo(it.id, Instant.fromEpochMilliseconds(it.createdAt), it.reason, it.expenseCount)
        }

    override suspend fun restoreSafetyCopy(
        id: Int,
        everywhere: Boolean,
    ): Boolean =
        mutex.withLock {
            val text = dao.getSafetyCopy(id)?.content ?: return false
            val content = (BackupCodec.decode(text, null) as? DecodedBackup.Content)?.content
            if (content == null || !content.isValid()) return false
            if (everywhere) {
                restoreApplied = false
                cycle(Request(Plan.Restore, restore = content))
                restoreApplied
            } else {
                restoreOnlyHere(content)
            }
        }

    private suspend fun restoreOnlyHere(content: BackupContent): Boolean {
        val restored =
            withContext(NonCancellable) {
                val config = configStore.get()
                try {
                    val current = buildLocal(dao.getBackupSnapshot())
                    dao.insertSafetyCopy(createSafetyCopy(current, SafetyCopyReason.RESTORE))
                    // If the app is killed before sync is off, the next sync has to ask how to go on
                    // instead of sending the restored data to the other devices.
                    configStore.set(config.copy(joined = false, relinking = false))
                    val timestamp = now().toEpochMilliseconds()
                    dao.replaceAll(content.toTagsToRestore(timestamp), content.toExpensesToRestore(timestamp))
                } catch (e: Exception) {
                    // For example if the storage is full. Syncing continues with the unchanged data.
                    e.printStackTrace()
                    configStore.set(config)
                    return@withContext false
                }
                turnOffLocked()
                deleteOldSafetyCopies()
                dao.followDefaultCurrency(effectiveDefaultCurrency())
                true
            }
        if (restored) _changesApplied.tryEmit(Unit)
        return restored
    }

    private suspend fun cycle(request: Request) {
        val resolver = resolver ?: return
        val config = configStore.get()
        val reference = config.fileReference ?: return run { _state.value = SyncState.Off }
        _isSyncing.value = true
        try {
            runCycle(resolver.resolve(reference), config, request)
        } catch (e: Pause) {
            // A restore or a new password is not continued later, the user was told that it didn't work.
            pending =
                if (request.plan == Plan.Restore) {
                    Request()
                } else {
                    request.copy(
                        passwordChange = null,
                        askedRemovals = e.askedRemovals ?: request.askedRemovals,
                    )
                }
            _state.value = e.state
        } catch (e: SyncFileException) {
            _state.value = SyncState.Failed(e.error, config.lastSyncAt?.toInstant())
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            e.printStackTrace()
            _state.value = SyncState.Failed(SyncError.Unreadable, config.lastSyncAt?.toInstant())
        } finally {
            _isSyncing.value = false
        }
    }

    private suspend fun runCycle(
        file: SyncFile,
        startConfig: SyncConfig,
        request: Request,
    ) {
        var config = startConfig
        var plan = request.plan
        val bytes = file.read()
        val bytesHash = sha256Hex(bytes)

        // What is in the file is known if this device wrote or read exactly these bytes before.
        val fileUnchanged =
            plan == Plan.Normal &&
                config.joined &&
                bytes.isNotEmpty() &&
                bytesHash == config.lastFileHash &&
                config.lastContentHash != null &&
                request.typedPassword == null
        val remote = if (bytes.isEmpty() || fileUnchanged) null else readRemote(bytes, config, request)

        if (remote?.password != null) {
            // Saved right away, so that it isn't asked for again if the user has to decide something else.
            if (remote.password != configStore.getPassword()) configStore.setPassword(remote.password)
            if (!config.encrypted) {
                config = config.copy(encrypted = true)
                configStore.set(config)
            }
        } else if (remote != null && (config.joined || config.relinking) && config.encrypted &&
            !request.keepPassword && request.passwordChange == null
        ) {
            throw Pause(SyncState.EncryptionRemoved)
        }

        if (!config.joined && plan == Plan.Normal && remote != null) {
            val expenseCount = dao.getActiveAndArchivedExpenses().size
            val hasLocalData = expenseCount > 0 || dao.getTags().isNotEmpty()
            val hasRemoteData = remote.content.expenses.isNotEmpty() || remote.content.tags.isNotEmpty()
            val isSameData =
                config.relinking &&
                    dao.getActiveAndArchivedExpenses().map { it.expense.uuid }.any { uuid ->
                        remote.content.expenses.any { it.uuid == uuid }
                    }
            if (hasLocalData && hasRemoteData && !isSameData) {
                throw Pause(
                    SyncState.NeedsJoinChoice(
                        config.fileName.orEmpty(),
                        remote.content.expenses.size,
                        expenseCount,
                    ),
                )
            }
            // There is nothing to decide if only one side has data.
            plan = if (hasLocalData) Plan.JoinMerge else Plan.JoinReplace
        }

        // Combining brings back what was deleted here while syncing was off. Deletions made on other
        // devices still apply. After the same file was only chosen again, deletions made here still
        // have to reach the other devices.
        val ignoreDeletions =
            plan == Plan.JoinMerge && (request.plan == Plan.JoinMerge || !config.relinking)
        val merged = mergeIntoDatabase(remote, plan, request, ignoreDeletions)

        val savedPassword = configStore.getPassword()
        // There was nothing to check it against, for example because the file is new.
        val enteredPassword =
            request.typedPassword.takeIf {
                request.passwordChange == null && config.encrypted && savedPassword == null
            }
        val passwordLost =
            request.passwordChange == null && config.encrypted && savedPassword == null && enteredPassword == null
        val password =
            if (request.passwordChange != null) {
                request.passwordChange.password
            } else {
                (savedPassword ?: enteredPassword).takeIf { config.encrypted }
            }
        val contentHash = sha256Hex(BackupCodec.canonicalText(merged).encodeToByteArray())
        val needsWrite =
            if (remote == null) {
                !fileUnchanged || contentHash != config.lastContentHash || request.passwordChange != null
            } else {
                contentHash != sha256Hex(BackupCodec.canonicalText(remote.content).encodeToByteArray()) ||
                    remote.password != password || passwordLost
            }

        var fileHash = bytesHash
        if (needsWrite) {
            // For example after the key store of the device was reset. Never write it unencrypted instead.
            if (passwordLost) throw Pause(SyncState.NeedsPassword(wasWrong = false))
            val output =
                BackupCodec
                    .encode(merged.copy(createdAt = now(), appVersion = getAppVersion()), password)
                    .encodeToByteArray()
            // A write that stops halfway would damage the file for every device.
            withContext(NonCancellable) {
                try {
                    file.write(output)
                } catch (e: SyncFileException) {
                    throw e
                } catch (e: Exception) {
                    throw SyncFileException(SyncError.WriteFailed, e)
                }
            }
            fileHash = sha256Hex(output)
        }

        val syncedAt = now()
        withContext(NonCancellable) {
            // Only now, so that a password that never made it into the file is not kept.
            if (request.passwordChange != null || enteredPassword != null) configStore.setPassword(password)
            config =
                config.copy(
                    joined = true,
                    relinking = false,
                    lastFileHash = fileHash,
                    lastContentHash = contentHash,
                    encrypted = password != null || passwordLost,
                    lastSyncAt = syncedAt.toEpochMilliseconds(),
                )
            configStore.set(config)
        }
        pending = Request()
        _state.value = SyncState.Active(config.fileName.orEmpty(), syncedAt, config.encrypted)
    }

    /** Null if the file is damaged and this device can write it again. */
    private suspend fun readRemote(
        bytes: ByteArray,
        config: SyncConfig,
        request: Request,
    ): RemoteFile? {
        val text = bytes.decodeToString().removePrefix("\uFEFF")
        return try {
            decodeRemote(text, request.typedPassword)
        } catch (e: SyncFileException) {
            // An interrupted write or upload. This device has the data, so it writes the file again.
            // Changes only other devices have are added when they sync the next time. If another
            // device just encrypted the file, this one must not replace it with an unencrypted one.
            val canRepair =
                e.error == SyncError.Invalid && config.joined &&
                    (request.plan == Plan.Normal || request.plan == Plan.Restore) &&
                    (config.encrypted || !encryptionPattern.containsMatchIn(text))
            if (canRepair) null else throw e
        }
    }

    /**
     * Merges the file into the database. If the user changes something meanwhile, it starts again
     * with the new data, because applying the outdated result would undo that change.
     */
    private suspend fun mergeIntoDatabase(
        remote: RemoteFile?,
        plan: Plan,
        request: Request,
        ignoreDeletions: Boolean,
    ): BackupContent {
        repeat(MAX_MERGE_ATTEMPTS) {
            dao.keepCurrency(effectiveDefaultCurrency())
            if (plan == Plan.JoinMerge && remote != null) {
                // Otherwise an expense that is edited in between would get the id of a different one.
                dao.runInTransaction { alignWithFile(buildLocal(dao.getBackupSnapshot()), remote.content) }
            }
            val snapshot = dao.getBackupSnapshot()
            val local = buildLocal(snapshot)
            val localToMerge = if (ignoreDeletions) local.copy(sync = BackupSyncInfo()) else local
            // The file may be an ordinary backup. Settings are a matter of each device.
            val remoteContent = remote?.content?.normalized()?.copy(settings = BackupSettings())
            val merged =
                when {
                    plan == Plan.Restore && request.restore != null -> {
                        val current = if (remoteContent == null) local else SyncMerger.merge(local, remoteContent)
                        SyncMerger.overwrite(request.restore, current, now())
                    }

                    remoteContent == null -> {
                        local
                    }

                    plan == Plan.JoinReplace -> {
                        remoteContent.copy(sync = remoteContent.sync ?: BackupSyncInfo())
                    }

                    plan == Plan.JoinOverwrite -> {
                        SyncMerger.overwrite(local, remoteContent, now())
                    }

                    request.removals == Removals.Undo -> {
                        SyncMerger.mergeKeepingLocal(localToMerge, remoteContent, now())
                    }

                    else -> {
                        SyncMerger.merge(localToMerge, remoteContent)
                    }
                }
            if (applyMerged(snapshot, local, merged, plan, request)) {
                if (plan == Plan.Restore) restoreApplied = true
                if (merged.expenses != local.expenses || merged.tags != local.tags) _changesApplied.tryEmit(Unit)
                return merged
            }
        }
        // Nothing was changed. The next sync tries again.
        throw SyncFileException(SyncError.Unreadable)
    }

    /** False if the database no longer contains [snapshot]. Nothing was changed then. */
    private suspend fun applyMerged(
        snapshot: BackupSnapshot,
        local: BackupContent,
        merged: BackupContent,
        plan: Plan,
        request: Request,
    ): Boolean {
        val localExpenses = local.expenses.associateBy { it.uuid }
        val localTags = local.tags.associateBy { it.uuid }
        val removedExpenses = localExpenses.keys - merged.expenses.map { it.uuid }.toSet()
        val removedTags = localTags.keys - merged.tags.map { it.uuid }.toSet()
        val changedExpenses = merged.expenses.filter { localExpenses[it.uuid] != it }
        val changedTags = merged.tags.filter { localTags[it.uuid] != it }

        val removesMany =
            removedExpenses.size > MAX_SILENT_REMOVALS && removedExpenses.size * 4 > localExpenses.size
        val asksBeforeRemoving = plan == Plan.Normal || plan == Plan.JoinMerge
        // More may have been deleted since the user was asked.
        val isApproved = request.removals == Removals.Apply && request.askedRemovals.containsAll(removedExpenses)
        if (asksBeforeRemoving && !isApproved && removesMany) {
            throw Pause(SyncState.NeedsConfirmation(removedExpenses.size, localExpenses.size), removedExpenses)
        }

        val dataChanged =
            removedExpenses.isNotEmpty() || removedTags.isNotEmpty() || changedExpenses.isNotEmpty() ||
                changedTags.isNotEmpty()
        if (!dataChanged && merged.sync?.deletions == local.sync?.deletions) return true

        val timestamp = now().toEpochMilliseconds()
        val hasLocalData = localExpenses.isNotEmpty() || localTags.isNotEmpty()
        val reason =
            when (plan) {
                Plan.Normal -> if (removesMany) SafetyCopyReason.REMOVAL else SafetyCopyReason.CHANGES
                Plan.JoinMerge, Plan.JoinReplace, Plan.JoinOverwrite -> SafetyCopyReason.JOIN
                Plan.Restore -> SafetyCopyReason.RESTORE
            }
        val needsCopy = dataChanged && hasLocalData && !(reason == SafetyCopyReason.CHANGES && hasCopyOfToday())
        val applied =
            dao.applySync(
                expected = snapshot,
                safetyCopy = if (needsCopy) createSafetyCopy(local, reason) else null,
                tags = merged.copy(tags = changedTags).toTagsToRestore(timestamp),
                removedTagUuids = removedTags,
                expenses = merged.copy(expenses = changedExpenses).toExpensesToRestore(timestamp),
                removedExpenseUuids = removedExpenses,
                deletions =
                    merged.sync?.deletions.orEmpty().map {
                        DeletionEntry(it.kind, it.key, it.deletedAt.toEpochMilliseconds())
                    },
            )
        if (applied) deleteOldSafetyCopies()
        return applied
    }

    private suspend fun decodeRemote(
        text: String,
        typedPassword: String?,
    ): RemoteFile {
        val encrypted = BackupCodec.isEncrypted(text)
        if (encrypted == null) {
            // Half a file of a newer app version must not be replaced by this one either.
            throw SyncFileException(if (text.looksTooNew()) SyncError.TooNew else SyncError.Invalid)
        }
        val candidates =
            if (encrypted) listOfNotNull(typedPassword, configStore.getPassword()).distinct() else listOf(null)
        if (candidates.isEmpty()) throw Pause(SyncState.NeedsPassword(wasWrong = false))

        var result: DecodedBackup = DecodedBackup.Invalid
        var used: String? = null
        for (candidate in candidates) {
            result = BackupCodec.decode(text, candidate)
            used = candidate
            if (result !is DecodedBackup.WrongPassword) break
        }
        val content =
            when (val decoded = result) {
                is DecodedBackup.Content -> {
                    decoded.content
                }

                DecodedBackup.PasswordRequired -> {
                    throw Pause(SyncState.NeedsPassword(wasWrong = false))
                }

                DecodedBackup.WrongPassword -> {
                    throw Pause(
                        SyncState.NeedsPassword(wasWrong = typedPassword != null),
                    )
                }

                DecodedBackup.TooNew -> {
                    throw SyncFileException(SyncError.TooNew)
                }

                DecodedBackup.Invalid -> {
                    throw SyncFileException(SyncError.Invalid)
                }
            }
        if ((content.sync?.syncVersion ?: SYNC_VERSION) > SYNC_VERSION) throw SyncFileException(SyncError.TooNew)
        if (!content.isValid()) throw SyncFileException(SyncError.Invalid)

        return RemoteFile(content, used)
    }

    private suspend fun buildLocal(snapshot: BackupSnapshot): BackupContent =
        BackupContent(
            expenses = snapshot.toBackupExpenses(effectiveDefaultCurrency(), forSync = true),
            tags = snapshot.toBackupTags(),
            sync =
                BackupSyncInfo(
                    syncVersion = SYNC_VERSION,
                    deletions = snapshot.toBackupDeletions(),
                ),
        ).normalized()

    /** Expenses and tags that exist on both devices from before syncing get the same id. */
    private suspend fun alignWithFile(
        local: BackupContent,
        remote: BackupContent,
    ) {
        val remoteTagUuids = remote.tags.map { it.uuid }.toSet()
        val unmatchedRemoteTags =
            remote.tags.filter { it.uuid !in local.tags.map { tag -> tag.uuid }.toSet() }.toMutableList()
        local.tags.filter { it.uuid !in remoteTagUuids }.forEach { tag ->
            val match = unmatchedRemoteTags.firstOrNull { it.title == tag.title && it.color == tag.color }
            if (match != null) {
                unmatchedRemoteTags.remove(match)
                dao.changeTagUuid(tag.uuid, match.uuid)
            }
        }

        val remoteExpenseUuids = remote.expenses.map { it.uuid }.toSet()
        val localExpenseUuids = local.expenses.map { it.uuid }.toSet()
        val unmatchedRemote = remote.expenses.filter { it.uuid !in localExpenseUuids }.toMutableList()
        local.expenses.filter { it.uuid !in remoteExpenseUuids }.forEach { expense ->
            val match =
                unmatchedRemote.firstOrNull {
                    it.name == expense.name &&
                        it.price == expense.price &&
                        // Otherwise the newer copy would silently replace the prices of the other one.
                        it.pricesByDay() == expense.pricesByDay() &&
                        it.currency == expense.currency &&
                        it.every == expense.every &&
                        it.recurrence == expense.recurrence &&
                        it.firstPayment == expense.firstPayment
                }
            if (match != null) {
                unmatchedRemote.remove(match)
                dao.changeExpenseUuid(expense.uuid, match.uuid)
            }
        }
    }

    /** Of the copies made before ordinary changes, the first one of each day is enough. */
    private suspend fun hasCopyOfToday(): Boolean {
        val timeZone = systemTimeZone()
        val today = now().toLocalDateTime(timeZone).date
        return dao.getSafetyCopies().any {
            it.reason == SafetyCopyReason.CHANGES &&
                Instant.fromEpochMilliseconds(it.createdAt).toLocalDateTime(timeZone).date == today
        }
    }

    /** Only tidies up. The data was already changed, so failing must not look like a failed sync. */
    private suspend fun deleteOldSafetyCopies() {
        try {
            dao.deleteSafetyCopiesBeyond(keepChanges = KEEP_DAILY_COPIES, keepOthers = KEEP_OTHER_COPIES)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private suspend fun createSafetyCopy(
        local: BackupContent,
        reason: String,
    ): SafetyCopyEntry {
        val createdAt = now()
        val content =
            local.copy(
                createdAt = createdAt,
                appVersion = getAppVersion(),
                settings = BackupSettings(),
                sync = null,
            )
        return SafetyCopyEntry(
            createdAt = createdAt.toEpochMilliseconds(),
            content = BackupCodec.encode(content, null),
            reason = reason,
            expenseCount = local.expenses.size,
        )
    }

    private suspend fun effectiveDefaultCurrency(): String =
        userPreferences.defaultCurrency
            .get()
            .first()
            .ifBlank { getSystemCurrencyCode() }

    private fun String.looksTooNew(): Boolean =
        versionPattern.findAll(this).any { match ->
            val supported = if (match.groupValues[1] == "syncVersion") SYNC_VERSION else BackupCodec.FORMAT_VERSION
            (match.groupValues[2].toIntOrNull() ?: Int.MAX_VALUE) > supported
        }

    private fun Long.toInstant(): Instant = Instant.fromEpochMilliseconds(this)

    private companion object {
        const val MAX_SILENT_REMOVALS = 3
        const val KEEP_DAILY_COPIES = 5
        const val KEEP_OTHER_COPIES = 3
        const val MAX_MERGE_ATTEMPTS = 5
        val encryptionPattern = Regex("\"encryption\"\\s*:\\s*\\{")
        val versionPattern = Regex("\"(formatVersion|syncVersion)\"\\s*:\\s*(\\d+)")
    }
}
