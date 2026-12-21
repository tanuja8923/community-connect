package com.communityconnect.faculty

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.communityconnect.data.*
import com.communityconnect.student.*
import com.communityconnect.ui.*
import kotlinx.coroutines.launch

@Composable
fun FacultyApp(session: Session, onLogout: () -> Unit) {
    val nav = rememberNavController()
    var editing by remember { mutableStateOf<Program?>(null) }
    var selected by remember { mutableStateOf<Program?>(null) }
    val bar: @Composable () -> Unit = {
        RoleBar(nav, listOf(
            Triple("home", "Home", Icons.Default.Home),
            Triple("programs", "Programs", Icons.Default.DateRange),
            Triple("reviews", "Reviews", Icons.AutoMirrored.Filled.List),
            Triple("alerts", "Alerts", Icons.Default.Notifications)
        ))
    }

    NavHost(nav, startDestination = "home") {
        composable("home") { HomeScreen(session, onLogout, bottomNav = bar) }
        composable("alerts") { AlertsScreen(session, onLogout, bar) }
        composable("programs") {
            AppScaffold("My programs", bottomNav = bar) {
                Button(onClick = { editing = null; nav.navigate("form") }) { Text("Create program") }
                Load(Unit, onLogout, { Api.instance.programs(session.auth) }) { list ->
                    if (list.isEmpty()) Text("No programs yet.")
                    list.forEach { p ->
                        InfoCard(p.title, p.status, "${p.startDate} to ${p.endDate}") {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { editing = p; nav.navigate("form") }) { Text("Edit") }
                                Button(onClick = { selected = p; nav.navigate("program") }) { Text("Students") }
                            }
                        }
                    }
                }
            }
        }
        composable("form") { ProgramForm(session, editing) { nav.popBackStack() } }
        composable("program") {
            selected?.let { ProgramStudents(session, it, onLogout) { nav.popBackStack() } }
        }
        composable("reviews") {
            var status by remember { mutableStateOf("PENDING") }
            AppScaffold("Submissions", bottomNav = bar) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("PENDING", "APPROVED", "REJECTED").forEach { s ->
                        FilterChip(status == s, { status = s }, { Text(s) })
                    }
                }
                Load(Unit, onLogout, { Api.instance.activities(session.auth) }) { all ->
                    val list = all.filter { it.status == status }
                    if (list.isEmpty()) Text("Nothing here.")
                    list.forEach { a ->
                        InfoCard(a.title, a.student, a.program, a.activityDate, onClick = { nav.navigate("activity/${a.id}") })
                    }
                }
            }
        }
        composable("activity/{id}") { entry ->
            DetailScreen(
                session, entry.arguments?.getString("id")?.toIntOrNull() ?: 0, onLogout,
                review = { activity, reload ->
                    if (activity.status == "PENDING") ReviewBox(session, activity.id, reload)
                }
            ) { nav.popBackStack() }
        }
    }
}

@Composable
private fun ReviewBox(session: Session, id: Int, reload: () -> Unit) {
    var feedback by remember { mutableStateOf("") }
    val action = remember { Action() }
    val scope = rememberCoroutineScope()
    fun send(status: String) {
        if (status == "REJECTED" && feedback.isBlank()) action.message = "Feedback is required to reject"
        else scope.launch {
            action.perform {
                val result = Api.instance.review(session.auth, id, ReviewRequest(status, feedback.trim().ifEmpty { null }))
                reload()
                result.message
            }
        }
    }
    OutlinedTextField(feedback, { feedback = it }, Modifier.fillMaxWidth(), label = { Text("Feedback") }, minLines = 2)
    action.message?.let { Text(it) }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(enabled = !action.busy, onClick = { send("APPROVED") }) { Text("Approve") }
        OutlinedButton(enabled = !action.busy, onClick = { send("REJECTED") }) { Text("Reject") }
    }
}

@Composable
private fun ProgramStudents(session: Session, program: Program, onExpired: () -> Unit, back: () -> Unit) {
    val action = remember { Action() }
    val scope = rememberCoroutineScope()
    var award by remember { mutableStateOf("") }
    AppScaffold(program.title, actions = { TextButton(onClick = back) { Text("Back") } }) {
        SaveButton("Save PDF report", "program-report.pdf") {
            Api.instance.export(session.auth, mapOf("format" to "pdf", "programId" to "${program.id}"))
        }
        SaveButton("Save Excel report", "program-report.xlsx") {
            Api.instance.export(session.auth, mapOf("format" to "xlsx", "programId" to "${program.id}"))
        }
        Field(award, { award = it }, "Achievement title (to award a student)")
        action.message?.let { Text(it) }
        Load(program.id, onExpired, { Api.instance.participants(session.auth, program.id) }) { list ->
            if (list.isEmpty()) Text("No students have joined yet.")
            list.forEach { s ->
                InfoCard(s.name, "${s.roll_no}, ${s.branch}, semester ${s.semester}", s.email) {
                    OutlinedButton(enabled = !action.busy, onClick = {
                        if (award.trim().length < 3) action.message = "Type the achievement title first"
                        else scope.launch {
                            action.perform {
                                Api.instance.award(session.auth, program.id, AwardRequest(s.id, award.trim())).message
                            }
                        }
                    }) { Text("Award achievement") }
                }
            }
        }
    }
}
