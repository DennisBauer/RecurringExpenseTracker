package de.dbauer.expensetracker.shared.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.dbauer.expensetracker.shared.data.CurrencyTotal
import de.dbauer.expensetracker.shared.data.Tag
import de.dbauer.expensetracker.shared.ioDispatcher
import de.dbauer.expensetracker.shared.model.IExchangeRateProvider
import de.dbauer.expensetracker.shared.model.TagShareCalculator
import de.dbauer.expensetracker.shared.model.database.IExpenseRepository
import de.dbauer.expensetracker.shared.model.datastore.IUserPreferencesRepository
import de.dbauer.expensetracker.shared.model.getSystemCurrencyCode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * A tag and what its active expenses cost per month. An expense with several tags is split evenly between them.
 *
 * @property monthlyCost in the default currency, or null if no expense has an exchange rate
 * @property isIncomplete true if an expense is missing in [monthlyCost], because it has no exchange rate
 */
data class TagWithUsage(
    val tag: Tag,
    val expenseCount: Int,
    val monthlyCost: CurrencyTotal?,
    val isIncomplete: Boolean,
)

/** @param deletionScope outlives the screen, so that closing it doesn't cancel a deletion */
class TagsScreenViewModel(
    private val expenseRepository: IExpenseRepository,
    private val exchangeRateProvider: IExchangeRateProvider,
    userPreferencesRepository: IUserPreferencesRepository,
    private val deletionScope: CoroutineScope = CoroutineScope(ioDispatcher),
) : ViewModel() {
    /** The deleted tags that can still be restored. */
    private val pendingDeletions = mutableSetOf<Tag>()

    /** Also has the tags that are already deleted, because the database takes a moment to remove them. */
    private val hiddenTagIds = MutableStateFlow<Set<Int>>(emptySet())

    /** Sorted by title. Null until they are loaded. */
    val tags: StateFlow<List<TagWithUsage>?> =
        combine(
            expenseRepository.allTags,
            expenseRepository.allRecurringExpenses,
            userPreferencesRepository.defaultCurrency.get(),
            hiddenTagIds,
        ) { tags, expenses, currency, hiddenIds ->
            val currencyCode = currency.ifBlank { getSystemCurrencyCode() }
            val usages = TagShareCalculator.calculate(expenses, currencyCode, exchangeRateProvider).usages
            tags
                .filter { it.id !in hiddenIds }
                .sortedBy { it.title }
                .map { tag ->
                    val usage = usages.firstOrNull { it.tag?.id == tag.id }
                    TagWithUsage(
                        tag = tag,
                        expenseCount = usage?.expenseCount ?: 0,
                        monthlyCost =
                            if (usage == null) {
                                CurrencyTotal(0.0, currencyCode)
                            } else {
                                usage.monthlyCost.takeIf { usage.isCostAvailable }
                            },
                        isIncomplete = usage?.isIncomplete == true,
                    )
                }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    var showAddOrEditTagDialog by mutableStateOf(false)
        private set
    private var tagToEdit by mutableStateOf<Tag?>(null)
    val isNewTag: Boolean
        get() = tagToEdit == null

    var tagTitle by mutableStateOf("")
        private set
    var tagTitleError by mutableStateOf(false)
        private set
    var tagColor by mutableLongStateOf(0L)
        private set
    var tagColorError by mutableStateOf(false)
        private set

    fun onAddNewTag() {
        showAddOrEditTagDialog = true
    }

    fun onDismissAddNewTagDialog() {
        showAddOrEditTagDialog = false
        tagTitle = ""
        tagTitleError = false
        tagColor = 0L
        tagColorError = false
        tagToEdit = null
    }

    fun onTagTitleChange(title: String) {
        tagTitle = title
        tagTitleError = false
    }

    fun onTagColorChange(color: Long) {
        tagColor = color
        tagColorError = false
    }

    fun onConfirmAddNewTag() {
        tagTitleError = tagTitle.isBlank()
        tagColorError = tagColor == 0L
        if (!tagTitleError && !tagColorError) {
            viewModelScope.launch {
                if (isNewTag) {
                    val newTag = Tag(tagTitle, tagColor)
                    expenseRepository.insert(newTag)
                } else {
                    tagToEdit?.copy(title = tagTitle, color = tagColor)?.let { tag ->
                        expenseRepository.update(tag)
                    }
                }
            }
            onDismissAddNewTagDialog()
        }
    }

    fun onEditTag(tag: Tag) {
        tagTitle = tag.title
        tagColor = tag.color
        tagToEdit = tag
        showAddOrEditTagDialog = true
    }

    /** Hides the tag until either [onUndoDeleteTag] or [onConfirmDeleteTag] is called. */
    fun onDeleteTag(tag: Tag) {
        pendingDeletions += tag
        hiddenTagIds.update { it + tag.id }
    }

    fun onUndoDeleteTag(tag: Tag) {
        if (pendingDeletions.remove(tag)) hiddenTagIds.update { it - tag.id }
    }

    /** Deletes the tag, unless that was undone. */
    fun onConfirmDeleteTag(tag: Tag) {
        if (pendingDeletions.remove(tag)) deletionScope.launch { expenseRepository.delete(tag) }
    }

    override fun onCleared() {
        super.onCleared()
        pendingDeletions.toList().forEach(::onConfirmDeleteTag)
    }
}
