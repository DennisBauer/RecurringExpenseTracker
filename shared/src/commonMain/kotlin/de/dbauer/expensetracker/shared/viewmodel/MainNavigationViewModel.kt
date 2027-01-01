package de.dbauer.expensetracker.shared.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.dbauer.expensetracker.shared.ui.UnsavedInput
import de.dbauer.expensetracker.shared.ui.whatsnew.IWhatsNew
import kotlinx.coroutines.launch

class MainNavigationViewModel(
    private val whatsNew: IWhatsNew,
) : ViewModel() {
    /** Here, because it has to survive the same as the view model of the form. */
    internal val unsavedInput = UnsavedInput()

    var shouldShowWhatsNew by mutableStateOf(false)
        private set

    init {
        viewModelScope.launch {
            shouldShowWhatsNew = whatsNew.shouldShowWhatsNew()
        }
    }

    fun onWhatsNewShown() {
        viewModelScope.launch {
            whatsNew.markAsShown()
            shouldShowWhatsNew = false
        }
    }
}
