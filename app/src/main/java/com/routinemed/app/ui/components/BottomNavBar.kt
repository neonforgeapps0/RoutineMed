package com.routinemed.app.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Message
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController
import androidx.navigation.compose.currentBackStackEntryAsState
import com.routinemed.app.ui.navigation.Screen
import com.routinemed.app.ui.theme.LuminaNavy
import com.routinemed.app.ui.theme.LuminaYellow

private data class NavItem(val screen: Screen, val label: String, val icon: ImageVector)

private val patientNavItems = listOf(
    NavItem(Screen.Home,     "Home",     Icons.Default.Home),
    NavItem(Screen.Schedule, "Schedule", Icons.Default.CalendarMonth),
    NavItem(Screen.History,  "History",  Icons.Default.History),
    NavItem(Screen.Settings, "Settings", Icons.Default.Settings)
)

private val caregiverNavItems = listOf(
    NavItem(Screen.CaregiverDashboard, "Dashboard", Icons.Default.Dashboard),
    NavItem(Screen.CaregiverMessages,  "Messages",  Icons.Default.Message),
    NavItem(Screen.Settings,           "Settings",  Icons.Default.Settings)
)

@Composable
fun BottomNavBar(navController: NavController, isCaregiver: Boolean = false) {
    val currentEntry by navController.currentBackStackEntryAsState()
    val currentRoute = currentEntry?.destination?.route

    val items = if (isCaregiver) caregiverNavItems else patientNavItems
    val rootRoute = if (isCaregiver) Screen.CaregiverDashboard.route else Screen.Home.route

    NavigationBar(
        containerColor = LuminaNavy,
        tonalElevation = 0.dp
    ) {
        items.forEach { item ->
            val selected = currentRoute == item.screen.route
            NavigationBarItem(
                selected = selected,
                onClick = {
                    if (!selected) {
                        navController.navigate(item.screen.route) {
                            popUpTo(rootRoute) { saveState = true }
                            launchSingleTop = true
                            restoreState = true
                        }
                    }
                },
                icon = {
                    Icon(imageVector = item.icon, contentDescription = item.label)
                },
                label = {
                    Text(
                        text     = item.label,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Clip,
                        style    = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp)
                    )
                },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor   = LuminaNavy,
                    selectedTextColor   = LuminaYellow,
                    unselectedIconColor = LuminaYellow.copy(alpha = 0.55f),
                    unselectedTextColor = LuminaYellow.copy(alpha = 0.55f),
                    indicatorColor      = LuminaYellow
                )
            )
        }
    }
}
