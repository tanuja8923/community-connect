package com.communityconnect.admin

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.communityconnect.data.*
import com.communityconnect.student.*
import com.communityconnect.ui.*
import kotlinx.coroutines.launch

@Composable
fun AdminApp(session: Session, onLogout: () -> Unit) {
    val nav = rememberNavController()
    var editing by remember { mutableStateOf<Program?>(null) }
    val bar: @Composable () -> Unit = {
        RoleBar(nav, listOf(
            Triple("home", "Home", Icons.Default.Home),
            Triple("users", "Users", Icons.Default.Person),
            Triple("programs", "Programs", Icons.Default.DateRange),
            Triple("activities", "Activity", Icons.AutoMirrored.Filled.List),
            Triple("manage", "Manage", Icons.Default.Settings)
        ))
    }

    NavHost(nav, startDestination = "home") {
        composable("home") {
            HomeScreen(session, onLogout, bottomNav = bar) {
                Button(onClick = { nav.navigate("analytics") }) { Text("Analytics and reports") }
            }
        }
        composable("analytics") { AnalyticsScreen(session, onLogout) { nav.popBackStack() } }
        composable("users") { UsersScreen(session, onLogout, bar) }
        composable("manage") { ManageScreen(session, onLogout, bar) }
        composable("programs") {
            AppScaffold("Programs", bottomNav = bar) {
                Button(onClick = { editing = null; nav.navigate("form") }) { Text("Create program") }
                Load(Unit, onLogout, { Api.instance.programs(session.auth) }) { list ->
                    if (list.isEmpty()) Text("No programs yet.")
                    list.forEach { p ->
                        InfoCard(p.title, "Faculty: ${p.faculty}", p.status, "${p.startDate} to ${p.endDate}",
                            onClick = { editing = p; nav.navigate("form") })
                    }
                }
            }
        }
        composable("form") { ProgramForm(session, editing) { nav.popBackStack() } }
        composable("activities") {
            AppScaffold("All activities", bottomNav = bar) {
                Load(Unit, onLogout, { Api.instance.activities(session.auth) }) { list ->
                    if (list.isEmpty()) Text("No activities yet.")
                    list.forEach { a ->
                        InfoCard(a.title, a.student, a.program, a.status, onClick = { nav.navigate("activity/${a.id}") })
                    }
                }
            }
        }
        composable("activity/{id}") { entry ->
            DetailScreen(session, entry.arguments?.getString("id")?.toIntOrNull() ?: 0, onLogout) { nav.popBackStack() }
        }
    }
}

@Composable
private fun UsersScreen(session: Session, onExpired: () -> Unit, nav: @Composable () -> Unit) {
    var role by remember { mutableStateOf("STUDENT") }
    var branch by remember { mutableStateOf<Int?>(null) } // 0 means all
    var batch by remember { mutableStateOf("") }
    var semester by remember { mutableStateOf("") }
    var version by remember { mutableIntStateOf(0) }
    val action = remember { Action() }
    val scope = rememberCoroutineScope()

    AppScaffold("Users", bottomNav = nav) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(role == "STUDENT", { role = "STUDENT" }, { Text("Students") })
            FilterChip(role == "FACULTY", { role = "FACULTY"; batch = ""; semester = "" }, { Text("Faculty") })
        }
        Load("branches", onExpired, { Api.instance.items(session.auth, "branches") }) { list ->
            Dropdown("Branch", listOf(0 to "All") + list.map { it.id to it.name }, branch) { branch = it }
        }
        if (role == "STUDENT") {
            Field(batch, { batch = it }, "Batch year (optional)", KeyboardType.Number)
            Field(semester, { semester = it }, "Semester (optional)", KeyboardType.Number)
        }
        action.message?.let { Text(it) }
        val key = listOf(role, branch, batch, semester, version)
        Load(key, onExpired, {
            Api.instance.users(session.auth, role, null, branch?.takeIf { it > 0 },
                batch.toIntOrNull()?.takeIf { it > 0 }, semester.toIntOrNull()?.takeIf { it > 0 })
        }) { list ->
            if (list.isEmpty()) Text("No users found.")
            list.forEach { u ->
                val id = u.roll_no ?: u.employee_id.orEmpty()
                InfoCard(u.name, u.email, "$id, ${u.branch.orEmpty()}", "Status: ${u.status}") {
                    if (u.email_verified == 0) Text("Email not verified yet")
                    else {
                        val next = if (u.status == "ACTIVE") "BLOCKED" else "ACTIVE"
                        OutlinedButton(enabled = !action.busy, onClick = {
                            scope.launch {
                                action.perform {
                                    Api.instance.setStatus(session.auth, u.id, StatusRequest(next)).message
                                }
                                version++
                            }
                        }) {
                            Text(if (next == "BLOCKED") "Block" else if (u.status == "PENDING") "Approve" else "Unblock")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ManageScreen(session: Session, onExpired: () -> Unit, nav: @Composable () -> Unit) {
    var kind by remember { mutableStateOf("branches") }
    var name by remember { mutableStateOf("") }
    var editId by remember { mutableStateOf<Int?>(null) }
    var version by remember { mutableIntStateOf(0) }
    val action = remember { Action() }
    val scope = rememberCoroutineScope()

    fun change(block: suspend () -> Unit) {
        scope.launch {
            action.perform {
                block()
                name = ""
                editId = null
                "Saved"
            }
            version++
        }
    }

    AppScaffold("Branches and categories", bottomNav = nav) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(kind == "branches", { kind = "branches"; editId = null; name = "" }, { Text("Branches") })
            FilterChip(kind == "categories", { kind = "categories"; editId = null; name = "" }, { Text("Categories") })
        }
        Field(name, { name = it }, if (editId == null) "New name" else "Rename to")
        action.message?.let { Text(it) }
        SubmitButton(if (editId == null) "Add" else "Save name", action.busy) {
            val value = name.trim()
            val target = editId
            if (value.length < 2) action.message = "Name is too short"
            else change {
                if (target == null) Api.instance.addItem(session.auth, kind, NameRequest(value))
                else Api.instance.editItem(session.auth, kind, target, NameRequest(value))
            }
        }
        if (editId != null) TextButton(onClick = { editId = null; name = "" }) { Text("Cancel rename") }
        Load(kind to version, onExpired, { Api.instance.items(session.auth, kind) }) { list ->
            list.forEach { item ->
                InfoCard(item.name, if (item.active == 1) "Visible" else "Hidden") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = { editId = item.id; name = item.name }) { Text("Rename") }
                        TextButton(enabled = !action.busy, onClick = {
                            change { Api.instance.editItem(session.auth, kind, item.id, NameRequest(active = item.active == 0)) }
                        }) { Text(if (item.active == 1) "Hide" else "Show") }
                    }
                }
            }
        }
    }
}

@Composable
private fun AnalyticsScreen(session: Session, onExpired: () -> Unit, back: () -> Unit) {
    var branch by remember { mutableStateOf<Int?>(null) }
    var batch by remember { mutableStateOf("") }
    var semester by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }

    fun query(format: String) = buildMap {
        put("format", format)
        branch?.takeIf { it > 0 }?.let { put("branchId", "$it") }
        batch.toIntOrNull()?.takeIf { it > 0 }?.let { put("batchYear", "$it") }
        semester.toIntOrNull()?.takeIf { it > 0 }?.let { put("semester", "$it") }
        if (status.isNotEmpty()) put("status", status)
    }

    AppScaffold("Analytics and reports", actions = { TextButton(onClick = back) { Text("Back") } }) {
        Load(Unit, onExpired, { Api.instance.analytics(session.auth) }) { data ->
            listOf("By status" to data.byStatus, "By category" to data.byCategory, "By branch" to data.byBranch)
                .forEach { (title, rows) ->
                    Text(title, style = MaterialTheme.typography.titleMedium)
                    if (rows.isEmpty()) Text("No data yet.")
                    val top = rows.maxOfOrNull { it.value } ?: 1
                    rows.forEach { row ->
                        Text("${row.label}: ${row.value}")
                        LinearProgressIndicator(progress = { row.value.toFloat() / top })
                    }
                }
        }
        Text("Consolidated report", style = MaterialTheme.typography.titleMedium)
        Load("branches", onExpired, { Api.instance.items(session.auth, "branches") }) { list ->
            Dropdown("Branch", listOf(0 to "All") + list.map { it.id to it.name }, branch) { branch = it }
        }
        Field(batch, { batch = it }, "Batch year (optional)", KeyboardType.Number)
        Field(semester, { semester = it }, "Semester (optional)", KeyboardType.Number)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("" to "All", "PENDING" to "Pending", "APPROVED" to "Approved", "REJECTED" to "Rejected")
                .forEach { (value, label) -> FilterChip(status == value, { status = value }, { Text(label) }) }
        }
        SaveButton("Save PDF", "community-connect.pdf") { Api.instance.export(session.auth, query("pdf")) }
        SaveButton("Save Excel", "community-connect.xlsx") { Api.instance.export(session.auth, query("xlsx")) }
    }
}
