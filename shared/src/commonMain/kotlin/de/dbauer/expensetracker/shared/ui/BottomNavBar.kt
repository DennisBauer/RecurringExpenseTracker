package de.dbauer.expensetracker.shared.ui

import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import de.dbauer.expensetracker.shared.data.BottomNavigation
import de.dbauer.expensetracker.shared.data.MainNavRoute
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun BottomNavBar(
    selectedDestination: BottomNavigation?,
    onDestinationClick: (MainNavRoute) -> Unit,
    modifier: Modifier = Modifier,
) {
    NavigationBar(modifier = modifier) {
        mainDestinations.forEach { item ->
            NavigationBarItem(
                selected = item == selectedDestination,
                onClick = { onDestinationClick(item.route) },
                icon = {
                    Icon(
                        painter = painterResource(item.icon),
                        contentDescription = null,
                    )
                },
                label = {
                    Text(text = stringResource(item.name))
                },
            )
        }
    }
}
