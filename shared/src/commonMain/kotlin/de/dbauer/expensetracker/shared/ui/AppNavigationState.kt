package de.dbauer.expensetracker.shared.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import de.dbauer.expensetracker.shared.data.BottomNavigation
import de.dbauer.expensetracker.shared.data.EditExpensePane
import de.dbauer.expensetracker.shared.data.ExpenseDetailsPane
import de.dbauer.expensetracker.shared.data.HomePane
import de.dbauer.expensetracker.shared.data.MainNavRoute
import de.dbauer.expensetracker.shared.data.PageRoute
import de.dbauer.expensetracker.shared.data.SettingsPane
import de.dbauer.expensetracker.shared.data.SettingsPaneAbout
import de.dbauer.expensetracker.shared.data.SettingsPaneDefaultCurrency
import de.dbauer.expensetracker.shared.data.SettingsPaneLibraries
import de.dbauer.expensetracker.shared.data.SettingsPaneSync
import de.dbauer.expensetracker.shared.data.TagsPane
import de.dbauer.expensetracker.shared.data.UpcomingPane
import de.dbauer.expensetracker.shared.data.WhatsNew
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** @property id is never used again, so the same page starts empty when it is opened another time */
@Serializable
internal data class OpenPage(
    val id: Int,
    val route: PageRoute,
)

/**
 * Tells whether the open form has input that isn't saved. Has to live as long as the view model of the form, which
 * survives rotating the device. That's why it isn't part of the saved state.
 */
internal class UnsavedInput {
    private var formId: Int? = null
    private var hasUnsavedInput: () -> Boolean = { false }

    fun register(
        formId: Int,
        hasUnsavedInput: () -> Boolean,
    ) {
        this.formId = formId
        this.hasUnsavedInput = hasUnsavedInput
    }

    fun isIn(formId: Int): Boolean = formId == this.formId && hasUnsavedInput()

    /** Releases the view model of a form that is no longer open. */
    fun releaseUnless(openFormId: Int?) {
        if (formId == openFormId) return
        formId = null
        hasUnsavedInput = { false }
    }
}

/**
 * What is open: one of the tabs, and the pages that were opened from there.
 */
@Stable
internal class AppNavigationState private constructor(
    initial: Saved,
    private val unsavedInput: UnsavedInput,
) {
    constructor(
        startTab: MainNavRoute,
        unsavedInput: UnsavedInput = UnsavedInput(),
    ) : this(Saved(startTab = startTab, selectedTab = startTab), unsavedInput)

    private val savedState = mutableStateOf(initial)
    private var saved: Saved
        get() = savedState.value
        set(value) {
            savedState.value = value
            unsavedInput.releaseUnless(openFormId = form?.id)
        }

    /** Going back from another tab leads here. */
    val startTab: MainNavRoute get() = saved.startTab
    val selectedTab: MainNavRoute get() = saved.selectedTab

    /** All of them, also the ones that aren't open. */
    val tabs: List<MainNavRoute>
        get() = mainDestinations.map { if (it.route.isSameTab(startTab)) startTab else it.route }

    /** The last one is shown, and going back leads to the start tab. */
    val openTabs: List<MainNavRoute> get() = listOf(startTab, selectedTab).distinct()

    /** The last one is on top. */
    val pages: List<OpenPage> get() = saved.pages

    /** Shown in the bottom bar or the side rail, also if a page is open. */
    val selectedDestination: BottomNavigation
        get() = mainDestinations.first { it.route.isSameTab(selectedTab) }

    /** The edit screen, also if the tags are open on top of it. */
    private val form: OpenPage? get() = pages.lastOrNull { it.route is EditExpensePane }
    private val formRoute: EditExpensePane? get() = form?.route as? EditExpensePane

    val isFormOpen: Boolean get() = form != null

    val hasUnsavedInput: Boolean get() = form?.let { unsavedInput.isIn(it.id) } == true

    /**
     * Does nothing if the form was already left, for example because it is still closing.
     *
     * @param hasUnsavedInput is asked whenever it matters, because the input can also change below the tags
     */
    fun registerForm(
        id: Int,
        hasUnsavedInput: () -> Boolean,
    ) {
        if (form?.id == id) unsavedInput.register(id, hasUnsavedInput)
    }

    /** Closes an open form without asking. */
    fun navigateTo(target: NavigationTarget) {
        when (target) {
            NavigationTarget.Home -> {
                selectTab(HomePane())
            }

            NavigationTarget.Upcoming -> {
                selectTab(UpcomingPane)
            }

            NavigationTarget.Settings -> {
                selectTab(SettingsPane)
            }

            NavigationTarget.NewExpense -> {
                openForm(EditExpensePane())
            }

            is NavigationTarget.ExpenseDetails -> {
                openPage(ExpenseDetailsPane(target.expenseId))
            }

            is NavigationTarget.EditExpense -> {
                openForm(EditExpensePane(expenseId = target.expenseId))
            }

            is NavigationTarget.DuplicateExpense -> {
                openForm(EditExpensePane(duplicateFromId = target.expenseId))
            }

            NavigationTarget.Tags -> {
                openPage(TagsPane)
            }

            NavigationTarget.DefaultCurrency -> {
                openPage(SettingsPaneDefaultCurrency)
            }

            NavigationTarget.About -> {
                openPage(SettingsPaneAbout)
            }

            NavigationTarget.Sync -> {
                // Selecting the tab again would close the sync page, which then loses its state.
                if (selectedTab != SettingsPane) selectTab(SettingsPane)
                openPage(SettingsPaneSync)
            }
        }
    }

    /** Opens a page on top of the others. */
    fun push(route: PageRoute) = show(pages, route)

    /** Closes the top page. Without one it returns to the start tab. */
    fun goBack() {
        if (pages.isNotEmpty()) closePage() else saved = saved.copy(selectedTab = startTab)
    }

    /** Does nothing if no page is open, for example after tapping the back arrow twice. */
    fun closePage() {
        saved = saved.copy(pages = pages.dropLast(1))
    }

    /** Does nothing if another page is on top, for example because this one is already closing. */
    fun closePage(id: Int) {
        if (pages.lastOrNull()?.id == id) closePage()
    }

    /** Closes the form and the tags on top of it. Does nothing if it was already left. */
    fun closeForm(id: Int) {
        if (form?.id == id) closeFrom(id)
    }

    /**
     * Closes the form after saving. Does nothing if it was already left, because saving takes a moment.
     *
     * @param showDetails if the saved expense should be shown, otherwise it returns to the previous page
     */
    fun closeSavedForm(
        id: Int,
        expenseId: Int,
        showDetails: Boolean,
    ) {
        if (form?.id != id) return
        closeFrom(id)
        if (showDetails) openPage(ExpenseDetailsPane(expenseId))
    }

    /** Closes the form of a deleted expense, and its details below. */
    fun closeFormOfDeletedExpense(expenseId: Int) {
        val form = form ?: return
        if (formRoute?.expenseId != expenseId) return
        closeFrom(form.id)
        pages.lastOrNull { it.route == ExpenseDetailsPane(expenseId) }?.let { closeFrom(it.id) }
    }

    /**
     * What is open beside the main pane, to mark it there. Null for a new or duplicated expense, because it isn't in
     * the lists yet, also if another page is open below the form.
     */
    fun findOpenTarget(): NavigationTarget? {
        // First, because the tags can be open on top of it.
        formRoute?.let { form -> return form.expenseId?.let { NavigationTarget.ExpenseDetails(it) } }
        return when (val route = pages.lastOrNull()?.route) {
            is ExpenseDetailsPane -> NavigationTarget.ExpenseDetails(route.expenseId)
            TagsPane -> NavigationTarget.Tags
            SettingsPaneDefaultCurrency -> NavigationTarget.DefaultCurrency
            SettingsPaneSync -> NavigationTarget.Sync
            SettingsPaneAbout, SettingsPaneLibraries -> NavigationTarget.About
            is EditExpensePane, WhatsNew, null -> null
        }
    }

    private fun selectTab(tab: MainNavRoute) {
        // The start tab can have arguments, for example to show the archived expenses.
        saved = saved.copy(selectedTab = if (tab.isSameTab(startTab)) startTab else tab, pages = emptyList())
    }

    /** Shows a page instead of the open ones. If it is already open, only pages on top of it are closed. */
    private fun openPage(route: PageRoute) {
        val openIndex = pages.indexOfLast { it.route == route }
        // The tags can also be open on top of a form, which has to be closed.
        val belongsToForm = route == TagsPane && form != null
        if (openIndex >= 0 && !belongsToForm) {
            saved = saved.copy(pages = pages.take(openIndex + 1))
        } else {
            show(emptyList(), route)
        }
    }

    /** Opens a form on top of the open page. It replaces an open one, whose input is lost. */
    private fun openForm(route: EditExpensePane) {
        val formIndex = pages.indexOfLast { it.route is EditExpensePane }
        when {
            formIndex < 0 -> push(route)

            // Only the tags can be open on top of it.
            formRoute == route && !hasUnsavedInput -> saved = saved.copy(pages = pages.take(formIndex + 1))

            else -> show(pages.take(formIndex), route)
        }
    }

    private fun closeFrom(id: Int) {
        saved = saved.copy(pages = pages.takeWhile { it.id != id })
    }

    private fun show(
        pagesBelow: List<OpenPage>,
        route: PageRoute,
    ) {
        saved = saved.copy(pages = pagesBelow + OpenPage(saved.nextId, route), nextId = saved.nextId + 1)
    }

    @Serializable
    private data class Saved(
        val startTab: MainNavRoute,
        val selectedTab: MainNavRoute,
        val pages: List<OpenPage> = emptyList(),
        val nextId: Int = 0,
    )

    companion object {
        fun saver(unsavedInput: UnsavedInput): Saver<AppNavigationState, String> =
            Saver(
                save = { Json.encodeToString(Saved.serializer(), it.saved) },
                restore = {
                    AppNavigationState(Json.decodeFromString(Saved.serializer(), it), unsavedInput)
                },
            )
    }
}

private fun MainNavRoute.isSameTab(other: MainNavRoute): Boolean = this::class == other::class

@Composable
internal fun rememberAppNavigationState(
    startTab: MainNavRoute,
    unsavedInput: UnsavedInput,
): AppNavigationState =
    rememberSaveable(saver = AppNavigationState.saver(unsavedInput)) {
        AppNavigationState(startTab, unsavedInput)
    }
