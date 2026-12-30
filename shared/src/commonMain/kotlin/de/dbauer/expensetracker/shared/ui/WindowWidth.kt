package de.dbauer.expensetracker.shared.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Decides about the layout of the app. Only the width counts, not the kind of device. */
enum class WindowWidth(private val minWidth: Dp) {
    /** Navigation at the bottom */
    Narrow(0.dp),

    /** Navigation at the side */
    Rail(600.dp),

    /** Navigation at the side and enough space for two panes */
    TwoPanes(840.dp),
    ;

    val hasRail: Boolean
        get() = this != Narrow

    companion object {
        fun of(width: Dp): WindowWidth = entries.last { width >= it.minWidth }
    }
}

@Composable
fun currentWindowWidth(): WindowWidth = WindowWidth.of(LocalWindowInfo.current.containerDpSize.width)
