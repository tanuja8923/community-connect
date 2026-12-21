package com.communityconnect.student

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.communityconnect.data.Session
import com.communityconnect.ui.HomeScreen

@Composable
fun StudentApp(session: Session, onLogout: () -> Unit) {
    val nav = rememberNavController()
    // Keyed by token so one user's unsent draft never shows to another
    val form: SubmitViewModel = viewModel(key = session.token)
    val current = nav.currentBackStackEntryAsState().value?.destination?.route

    val bar: @Composable () -> Unit = {
        NavigationBar(windowInsets = WindowInsets(0, 0, 0, 0)) {
            listOf(
                Triple("home", "Home", Icons.Default.Home),
                Triple("programs", "Programs", Icons.Default.DateRange),
                Triple("history", "History", Icons.AutoMirrored.Filled.List),
                Triple("alerts", "Alerts", Icons.Default.Notifications),
                Triple("profile", "Profile", Icons.Default.Person)
            ).forEach { (route, label, icon) ->
                NavigationBarItem(
                    selected = current == route,
                    onClick = {
                        nav.navigate(route) {
                            popUpTo(nav.graph.findStartDestination().id)
                            launchSingleTop = true
                        }
                    },
                    icon = { Icon(icon, contentDescription = null) },
                    label = { Text(label) }
                )
            }
        }
    }

    NavHost(nav, startDestination = "home") {
        composable("home") {
            HomeScreen(session, onLogout, bottomNav = bar) {
                Button(onClick = { nav.navigate("submit") }) { Text("Submit activity") }
            }
        }
        composable("programs") { ProgramsScreen(session, onLogout, bar) }
        composable("history") { HistoryScreen(session, onLogout, { nav.navigate("activity/$it") }, bar) }
        composable("alerts") { AlertsScreen(session, onLogout, bar) }
        composable("profile") { ProfileScreen(session, onLogout, bar) }
        composable("activity/{id}") { entry ->
            DetailScreen(session, entry.arguments?.getString("id")?.toIntOrNull() ?: 0, onLogout) { nav.popBackStack() }
        }
        composable("submit") {
            SubmitScreen(
                session, form, onLogout,
                openCamera = { nav.navigate("camera") },
                back = { nav.popBackStack() },
                done = {
                    nav.popBackStack()
                    nav.navigate("history")
                }
            )
        }
        composable("camera") { CameraScreen(form) { nav.popBackStack("submit", inclusive = false) } }
    }
}
