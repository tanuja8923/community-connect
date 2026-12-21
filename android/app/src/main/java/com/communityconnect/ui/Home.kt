package com.communityconnect.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.communityconnect.data.*
import kotlinx.coroutines.CancellationException
import retrofit2.HttpException

private sealed interface Stats {
    data object Loading : Stats
    data class Ready(val items: List<Pair<String, String>>) : Stats
    data class Failed(val message: String) : Stats
}

/** Live dashboard numbers for the signed-in role. Full role screens arrive in modules 5-7. */
@Composable
fun HomeScreen(
    session: Session,
    onLogout: () -> Unit,
    bottomNav: @Composable () -> Unit = {},
    extra: @Composable ColumnScope.() -> Unit = {}
) {
    var attempt by remember { mutableIntStateOf(0) }
    var stats by remember { mutableStateOf<Stats>(Stats.Loading) }

    LaunchedEffect(session.token, attempt) {
        stats = Stats.Loading
        stats = try {
            if (session.role == "ADMIN") {
                val t = Api.instance.analytics(session.auth).totals
                Stats.Ready(listOf(
                    "Students" to "${t.students}", "Faculty" to "${t.faculty}",
                    "Faculty waiting for approval" to "${t.pendingFaculty}", "Programs" to "${t.programs}",
                    "Activities" to "${t.activities}", "Approved hours" to "${t.approvedHours}"
                ))
            } else {
                val d = Api.instance.dashboard(session.auth)
                Stats.Ready(listOf(
                    "Total activities" to "${d.total}", "Pending" to "${d.pending}", "Approved" to "${d.approved}",
                    "Rejected" to "${d.rejected}", "Approved hours" to "${d.approvedHours}"
                ))
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (e is HttpException && e.code() == 401) onLogout()
            Stats.Failed(e.userMessage())
        }
    }

    val title = when (session.role) {
        "ADMIN" -> "Admin dashboard"
        "FACULTY" -> "Faculty dashboard"
        else -> "Student dashboard"
    }
    AppScaffold(title, actions = { TextButton(onClick = onLogout) { Text("Log out") } }, bottomNav = bottomNav) {
        Text("Hello, ${session.name}", style = MaterialTheme.typography.headlineMedium)
        extra()
        when (val s = stats) {
            Stats.Loading -> CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally))
            is Stats.Failed -> {
                Text(s.message, color = MaterialTheme.colorScheme.error)
                Button(onClick = { attempt++ }) { Text("Retry") }
            }
            is Stats.Ready -> s.items.forEach { (label, value) ->
                ElevatedCard(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                        Text(value, style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }
}
