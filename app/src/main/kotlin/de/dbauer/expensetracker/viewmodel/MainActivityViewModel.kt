package de.dbauer.expensetracker.viewmodel

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel

class MainActivityViewModel : ViewModel() {
    var isUnlocked by mutableStateOf(false)

    /** The prompt stays open when the device is rotated. Asking again would cancel it. */
    var isPromptOpen = false
}
