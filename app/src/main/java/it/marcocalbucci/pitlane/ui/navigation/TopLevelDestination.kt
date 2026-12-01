package it.marcocalbucci.pitlane.ui.navigation

import androidx.annotation.StringRes
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Handyman
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.Handyman
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Map
import androidx.compose.material.icons.outlined.Speed
import androidx.compose.ui.graphics.vector.ImageVector
import it.marcocalbucci.pitlane.R

/** The 5 bottom bar sections (ui-ux-v1.md, Navigazione), in display order. */
enum class TopLevelDestination(
    val route: Any,
    @StringRes val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    Home(HomeRoute, R.string.nav_home, Icons.Filled.Home, Icons.Outlined.Home),
    Maintenance(MaintenanceRoute, R.string.nav_maintenance, Icons.Filled.Build, Icons.Outlined.Build),
    Works(WorksRoute, R.string.nav_works, Icons.Filled.Handyman, Icons.Outlined.Handyman),
    Rides(RidesRoute, R.string.nav_rides, Icons.Filled.Map, Icons.Outlined.Map),
    Counters(CountersRoute, R.string.nav_counters, Icons.Filled.Speed, Icons.Outlined.Speed),
}
