package de.dbauer.expensetracker.shared.model.database

import kotlin.uuid.ExperimentalUuidApi
import kotlin.uuid.Uuid

/** 32 lowercase hex digits, the same form the database migration generates for existing rows. */
@OptIn(ExperimentalUuidApi::class)
internal fun newEntryUuid(): String = Uuid.random().toHexString()
