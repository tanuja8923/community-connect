package com.communityconnect

import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.communityconnect.data.Session
import com.communityconnect.data.SessionStore
import com.communityconnect.admin.AdminApp
import com.communityconnect.faculty.FacultyApp
import com.communityconnect.student.StudentApp
import com.communityconnect.ui.*
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

private data class Loaded(val session: Session?)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val store = SessionStore(applicationContext)
        val sessions = store.session.map { Loaded(it) }
        setContent {
            val loaded by sessions.collectAsStateWithLifecycle(initialValue = null)
            val scope = rememberCoroutineScope()
            val session = loaded?.session
            AppTheme(session?.role ?: "STUDENT") {
                when {
                    loaded == null -> Loading()
                    session?.role == "STUDENT" -> StudentApp(session) { scope.launch { store.clear() } }
                    session?.role == "FACULTY" -> FacultyApp(session) { scope.launch { store.clear() } }
                    session?.role == "ADMIN" -> AdminApp(session) { scope.launch { store.clear() } }
                    else -> AuthNavigation()
                }
            }
        }
    }
}

@Composable
private fun Loading() {
    Scaffold(bottomBar = { AppFooter() }) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
    }
}

@Composable
private fun AuthNavigation() {
    val nav = rememberNavController()
    val vm: AuthViewModel = viewModel()
    val state by vm.state.collectAsStateWithLifecycle()
    fun go(route: String) { vm.clearMessages(); nav.navigate(route) }
    fun back() { vm.clearMessages(); nav.popBackStack() }

    NavHost(nav, startDestination = "login") {
        composable("login") {
            LoginScreen(vm, state, onRegister = { go("register") }, onVerify = { go("verify/${Uri.encode(it)}") })
        }
        composable("register") {
            RegisterScreen(vm, state, onBack = { back() }, onSent = { go("verify/${Uri.encode(it)}") })
        }
        composable("verify/{email}") { entry ->
            VerifyScreen(
                vm, state, entry.arguments?.getString("email").orEmpty(),
                onBack = { back() },
                onDone = { nav.popBackStack("login", inclusive = false) }
            )
        }
    }
}
