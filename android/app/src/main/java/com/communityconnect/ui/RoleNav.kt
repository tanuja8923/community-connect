package com.communityconnect.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState

@Composable
fun RoleBar(nav: NavHostController, tabs: List<Triple<String, String, ImageVector>>) {
    val current = nav.currentBackStackEntryAsState().value?.destination?.route
    NavigationBar(windowInsets = WindowInsets(0, 0, 0, 0)) {
        tabs.forEach { (route, label, icon) ->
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
