package com.communityconnect.student

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.text.input.KeyboardType
import com.communityconnect.data.*
import com.communityconnect.ui.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun ProgramsScreen(session: Session, onExpired: () -> Unit, nav: @Composable () -> Unit) {
    var version by remember { mutableIntStateOf(0) }
    var message by remember { mutableStateOf<String?>(null) }
    var joining by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    AppScaffold("Programs", bottomNav = nav) {
        message?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
        Load(version, onExpired, { Api.instance.programs(session.auth) }) { list ->
            if (list.isEmpty()) Text("No programs are open yet.")
            list.forEach { p ->
                InfoCard(p.title, p.description, "Faculty: ${p.faculty}", "${p.startDate} to ${p.endDate}") {
                    if (p.joined == 1) Text("Joined", color = MaterialTheme.colorScheme.primary)
                    else Button(enabled = !joining, onClick = {
                        joining = true
                        scope.launch {
                            try {
                                message = Api.instance.join(session.auth, p.id).message
                                version++
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                message = e.userMessage()
                            } finally {
                                joining = false
                            }
                        }
                    }) { Text("Join") }
                }
            }
        }
    }
}

@Composable
fun HistoryScreen(session: Session, onExpired: () -> Unit, open: (Int) -> Unit, nav: @Composable () -> Unit) {
    AppScaffold("My activities", bottomNav = nav) {
        Load(Unit, onExpired, { Api.instance.activities(session.auth) }) { list ->
            if (list.isEmpty()) Text("Nothing submitted yet.")
            list.forEach { a ->
                InfoCard(a.title, a.program, "${a.activityDate}, ${a.hours} hours", a.status, onClick = { open(a.id) })
            }
        }
    }
}

@Composable
fun DetailScreen(
    session: Session, id: Int, onExpired: () -> Unit,
    review: @Composable ColumnScope.(ActivityItem, () -> Unit) -> Unit = { _, _ -> },
    back: () -> Unit
) {
    var version by remember { mutableIntStateOf(0) }
    AppScaffold("Activity details", actions = { TextButton(onClick = back) { Text("Back") } }) {
        Load(id to version, onExpired, { Api.instance.activity(session.auth, id) }) { a ->
            InfoCard(a.title, "Student: ${a.student}", "Status: ${a.status}", "Program: ${a.program}", "Category: ${a.category}",
                "Date: ${a.activityDate}", "Hours: ${a.hours}")
            Text(a.description)
            a.feedback?.let { InfoCard("Faculty feedback", it) }
            a.files.orEmpty().forEach { f ->
                val place = if (f.latitude != null && f.longitude != null) "GPS: ${f.latitude}, ${f.longitude}"
                else "No GPS data"
                if (f.kind == "PHOTO") {
                    InfoCard("Photo", place) { RemotePhoto(session, f.id) }
                } else {
                    InfoCard("Report: ${f.name}") {
                        SaveButton("Save report", f.name) { Api.instance.file(session.auth, f.id) }
                    }
                }
            }
            review(a) { version++ }
        }
    }
}

@Composable
fun AlertsScreen(session: Session, onExpired: () -> Unit, nav: @Composable () -> Unit) {
    var version by remember { mutableIntStateOf(0) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    AppScaffold("Notifications", bottomNav = nav) {
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Load(version, onExpired, { Api.instance.notifications(session.auth) }) { list ->
            if (list.isEmpty()) Text("No notifications.")
            list.forEach { n ->
                InfoCard(n.message) {
                    if (n.isRead == 0) TextButton(onClick = {
                        scope.launch {
                            try {
                                Api.instance.markRead(session.auth, n.id)
                                error = null
                                version++
                            } catch (e: CancellationException) {
                                throw e
                            } catch (e: Exception) {
                                error = e.userMessage()
                            }
                        }
                    }) { Text("Mark as read") }
                }
            }
        }
    }
}

@Composable
fun ProfileScreen(session: Session, onExpired: () -> Unit, nav: @Composable () -> Unit) {
    var version by remember { mutableIntStateOf(0) }
    var message by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    AppScaffold("Profile", bottomNav = nav) {
        Load(version, onExpired, { Api.instance.profile(session.auth) }) { p ->
            InfoCard(p.name, p.email, "Roll number: ${p.rollNo}", "Branch: ${p.branch}", "Batch: ${p.batchYear}")
            var semester by remember(p) { mutableStateOf("${p.semester}") }
            Field(semester, { semester = it }, "Semester", KeyboardType.Number)
            Button(onClick = {
                val value = semester.toIntOrNull()
                if (value == null || value !in 1..12) message = "Semester must be 1 to 12"
                else scope.launch {
                    try {
                        message = Api.instance.updateProfile(session.auth, SemesterRequest(value)).message
                        version++
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        message = e.userMessage()
                    }
                }
            }) { Text("Save semester") }
            message?.let { Text(it) }
        }
        Text("Achievements and participation", style = MaterialTheme.typography.titleMedium)
        Load("records", onExpired, {
            Api.instance.achievements(session.auth) to Api.instance.programs(session.auth).filter { it.joined == 1 }
        }) { (awards, programs) ->
            if (awards.isEmpty() && programs.isEmpty()) Text("No records yet.")
            awards.forEach { InfoCard(it.title, "Awarded on ${it.awardedOn}") }
            programs.forEach { InfoCard(it.title, "Participated: ${it.startDate} to ${it.endDate}") }
        }
    }
}
