package de.dbauer.expensetracker.shared.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp

/** Below this height there is only little space, for example on phones in landscape. */
internal val minSpaciousHeight = 480.dp

/** Decides about the layout of the app. Only the size of the window counts, not the kind of device. */
enum class WindowWidth(private val minWidth: Dp) {
    /** Navigation at the bottom */
    Narrow(0.dp),

    /** Navigation at the side */
    Rail(600.dp),

    /** Navigation at the side and enough space for two panes. Not on phones in landscape, they get [Rail]. */
    TwoPanes(840.dp),
    ;

    val hasRail: Boolean
        get() = this != Narrow

    companion object {
        fun of(size: DpSize): WindowWidth {
            val widest = entries.last { size.width >= it.minWidth }
            return if (widest == TwoPanes && size.height < minSpaciousHeight) Rail else widest
        }
    }
}

@Composable
fun currentWindowWidth(): WindowWidth = WindowWidth.of(LocalWindowInfo.current.containerDpSize)
