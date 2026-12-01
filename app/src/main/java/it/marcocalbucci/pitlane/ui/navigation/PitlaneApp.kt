package it.marcocalbucci.pitlane.ui.navigation

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import it.marcocalbucci.pitlane.AppContainer
import it.marcocalbucci.pitlane.ui.screens.HomeScreen
import it.marcocalbucci.pitlane.ui.screens.SectionPlaceholderScreen
import it.marcocalbucci.pitlane.ui.screens.SettingsScreen

/**
 * App root: bottom bar with the 5 sections (shown only on them) and the navigation graph.
 * Each screen draws its own top bar.
 */
@Composable
fun PitlaneApp(container: AppContainer) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val showBottomBar = TopLevelDestination.entries.any { currentDestination.isOn(it) }

    Scaffold(
        // Insets are handled by the bottom bar and by each screen's top bar.
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    TopLevelDestination.entries.forEach { destination ->
                        val selected = currentDestination.isOn(destination)
                        NavigationBarItem(
                            selected = selected,
                            onClick = { navController.navigateToTopLevel(destination) },
                            icon = {
                                Icon(
                                    imageVector = if (selected) destination.selectedIcon else destination.unselectedIcon,
                                    contentDescription = null,
                                )
                            },
                            label = { Text(stringResource(destination.labelRes)) },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = HomeRoute,
            modifier = Modifier
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding),
        ) {
            composable<HomeRoute> {
                HomeScreen(onOpenSettings = { navController.navigate(SettingsRoute) })
            }
            composable<MaintenanceRoute> {
                SectionPlaceholderScreen(TopLevelDestination.Maintenance)
            }
            composable<WorksRoute> {
                SectionPlaceholderScreen(TopLevelDestination.Works)
            }
            composable<RidesRoute> {
                SectionPlaceholderScreen(TopLevelDestination.Rides)
            }
            composable<CountersRoute> {
                SectionPlaceholderScreen(TopLevelDestination.Counters)
            }
            composable<SettingsRoute> {
                SettingsScreen(
                    appVersionName = container.appVersionName,
                    onBack = { navController.popBackStack() },
                )
            }
        }
    }
}

private fun NavDestination?.isOn(destination: TopLevelDestination): Boolean =
    this?.hierarchy?.any { it.hasRoute(destination.route::class) } == true

/** Standard bottom bar behavior: one copy per section, state saved and restored. */
private fun NavHostController.navigateToTopLevel(destination: TopLevelDestination) {
    navigate(destination.route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
