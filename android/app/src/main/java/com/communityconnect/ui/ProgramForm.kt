package com.communityconnect.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.communityconnect.data.*
import com.communityconnect.student.Dropdown
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Create (existing = null) or edit a program. Admin also picks the faculty when creating. */
@Composable
fun ProgramForm(session: Session, existing: Program?, back: () -> Unit) {
    var title by rememberSaveable { mutableStateOf(existing?.title.orEmpty()) }
    var description by rememberSaveable { mutableStateOf(existing?.description.orEmpty()) }
    var start by rememberSaveable { mutableStateOf(existing?.startDate.orEmpty()) }
    var end by rememberSaveable { mutableStateOf(existing?.endDate.orEmpty()) }
    var status by rememberSaveable { mutableStateOf(existing?.status ?: "OPEN") }
    var facultyId by rememberSaveable { mutableStateOf<Int?>(null) }
    var faculty by remember { mutableStateOf<List<ManagedUser>>(emptyList()) }
    val needsFaculty = session.role == "ADMIN" && existing == null
    val action = remember { Action() }
    val scope = rememberCoroutineScope()

    if (needsFaculty) LaunchedEffect(Unit) {
        action.perform {
            faculty = Api.instance.users(session.auth, "FACULTY", "ACTIVE", null, null, null)
            if (faculty.isEmpty()) "Approve a faculty account first" else ""
        }
    }

    AppScaffold(if (existing == null) "New program" else "Edit program",
        actions = { TextButton(onClick = back) { Text("Back") } }) {
        Field(title, { title = it }, "Title")
        OutlinedTextField(description, { description = it }, Modifier.fillMaxWidth(),
            label = { Text("Description") }, minLines = 3)
        Field(start, { start = it }, "Start date (YYYY-MM-DD)")
        Field(end, { end = it }, "End date (YYYY-MM-DD)")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("DRAFT", "OPEN", "CLOSED").forEach { s -> FilterChip(status == s, { status = s }, { Text(s) }) }
        }
        if (needsFaculty) Dropdown("Faculty", faculty.map { it.id to it.name }, facultyId) { facultyId = it }
        action.message?.takeIf { it.isNotEmpty() }?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        SubmitButton("Save", action.busy) {
            val from = runCatching { LocalDate.parse(start.trim()) }.getOrNull()
            val to = runCatching { LocalDate.parse(end.trim()) }.getOrNull()
            val problem = when {
                title.trim().length < 3 -> "Title is too short"
                description.trim().length < 5 -> "Description is too short"
                from == null || to == null -> "Dates must look like 2026-01-31"
                to.isBefore(from) -> "End date is before start date"
                needsFaculty && facultyId == null -> "Choose a faculty member"
                else -> null
            }
            if (problem != null) action.message = problem
            else scope.launch {
                action.perform {
                    val request = ProgramRequest(title.trim(), description.trim(), start.trim(), end.trim(), status, facultyId)
                    if (existing == null) Api.instance.createProgram(session.auth, request)
                    else Api.instance.updateProgram(session.auth, existing.id, request)
                    back()
                    ""
                }
            }
        }
    }
}
