package com.communityconnect.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.communityconnect.data.RegisterRequest

@Composable
private fun Messages(state: AuthState) {
    state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    state.info?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
}

@Composable
fun LoginScreen(vm: AuthViewModel, state: AuthState, onRegister: () -> Unit, onVerify: (String) -> Unit) {
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    AppScaffold("Community Connect") {
        Text("Welcome back", style = MaterialTheme.typography.headlineMedium)
        Field(email, { email = it }, "University email", KeyboardType.Email)
        Field(password, { password = it }, "Password", KeyboardType.Password, password = true)
        Messages(state)
        SubmitButton("Log in", state.loading) {
            if (email.isBlank() || password.isEmpty()) vm.showError("Enter email and password")
            else vm.login(email, password)
        }
        TextButton(onClick = onRegister) { Text("Create a new account") }
        TextButton(onClick = {
            if (email.isBlank()) vm.showError("Enter your email above first")
            else onVerify(email.trim().lowercase())
        }) { Text("Verify my email") }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RegisterScreen(vm: AuthViewModel, state: AuthState, onBack: () -> Unit, onSent: (String) -> Unit) {
    var faculty by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var idNumber by rememberSaveable { mutableStateOf("") }
    var batch by rememberSaveable { mutableStateOf("") }
    var semester by rememberSaveable { mutableStateOf("") }
    var branchId by rememberSaveable { mutableStateOf<Int?>(null) }
    var menu by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { vm.loadBranches() }

    AppScaffold("Create account", actions = { TextButton(onClick = onBack) { Text("Back") } }) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(!faculty, { faculty = false; idNumber = "" }, { Text("Student") })
            FilterChip(faculty, { faculty = true; idNumber = "" }, { Text("Faculty") })
        }
        Field(name, { name = it }, "Full name")
        Field(email, { email = it }, "University email", KeyboardType.Email)
        Field(password, { password = it }, "Password (8+ characters)", KeyboardType.Password, password = true)
        Field(idNumber, { idNumber = it }, if (faculty) "Employee ID" else "Roll number")
        ExposedDropdownMenuBox(expanded = menu, onExpandedChange = { menu = it }) {
            OutlinedTextField(
                value = state.branches.firstOrNull { it.id == branchId }?.name.orEmpty(),
                onValueChange = {}, readOnly = true, label = { Text("Branch") },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(menu) },
                modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
            )
            ExposedDropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                state.branches.forEach { branch ->
                    DropdownMenuItem(text = { Text(branch.name) }, onClick = { branchId = branch.id; menu = false })
                }
            }
        }
        if (state.branches.isEmpty() && !state.loading) {
            TextButton(onClick = { vm.loadBranches() }) { Text("Reload branches") }
        }
        if (!faculty) {
            Field(batch, { batch = it }, "Batch year (e.g. 2024)", KeyboardType.Number)
            Field(semester, { semester = it }, "Semester (1-12)", KeyboardType.Number)
        }
        Messages(state)
        SubmitButton("Send verification code", state.loading) {
            val year = batch.toIntOrNull()
            val sem = semester.toIntOrNull()
            val branch = branchId
            val problem = when {
                name.trim().length < 2 -> "Enter your name"
                !email.contains("@") -> "Enter your university email"
                password.length < 8 -> "Password needs 8 or more characters"
                idNumber.trim().length < (if (faculty) 2 else 3) -> "Check your ID number"
                branch == null -> "Choose a branch"
                !faculty && (year == null || year !in 2000..2100) -> "Enter a valid batch year"
                !faculty && (sem == null || sem !in 1..12) -> "Semester must be 1 to 12"
                else -> null
            }
            if (problem != null) vm.showError(problem)
            else {
                val address = email.trim().lowercase()
                val request = RegisterRequest(
                    role = if (faculty) "FACULTY" else "STUDENT",
                    name = name.trim(), email = address, password = password, branchId = branch!!,
                    rollNo = if (faculty) null else idNumber.trim(),
                    batchYear = if (faculty) null else year,
                    semester = if (faculty) null else sem,
                    employeeId = if (faculty) idNumber.trim() else null
                )
                vm.register(request) { onSent(address) }
            }
        }
    }
}

@Composable
fun VerifyScreen(vm: AuthViewModel, state: AuthState, email: String, onBack: () -> Unit, onDone: () -> Unit) {
    var otp by rememberSaveable { mutableStateOf("") }
    AppScaffold("Verify email", actions = { TextButton(onClick = onBack) { Text("Back") } }) {
        Text("Enter the 6 digit code sent to $email")
        Field(otp, { value -> otp = value.filter { it.isDigit() }.take(6) }, "Code", KeyboardType.NumberPassword)
        Messages(state)
        SubmitButton("Verify", state.loading) {
            if (otp.length != 6) vm.showError("Enter all 6 digits") else vm.verify(email, otp, onDone)
        }
        TextButton(onClick = { vm.resend(email) }, enabled = !state.loading) { Text("Resend code") }
    }
}
