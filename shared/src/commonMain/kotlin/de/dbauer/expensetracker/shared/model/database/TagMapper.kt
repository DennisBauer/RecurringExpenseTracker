package de.dbauer.expensetracker.shared.model.database

import de.dbauer.expensetracker.shared.data.Tag

internal fun TagEntry.toTag(): Tag {
    return Tag(title, color, id)
}

internal fun Tag.toTagEntry(
    uuid: String,
    modifiedAt: Long,
): TagEntry {
    return TagEntry(id = id, title = title, color = color, uuid = uuid, modifiedAt = modifiedAt)
}

internal fun List<TagEntry>.toTags(): List<Tag> = map { it.toTag() }
