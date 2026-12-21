package com.communityconnect.student

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.communityconnect.data.userMessage
import kotlinx.coroutines.CancellationException
import retrofit2.HttpException

/** Loading, error and retry states for any screen that reads from the server. */
@Composable
fun <T : Any> ColumnScope.Load(
    key: Any,
    onExpired: () -> Unit,
    fetch: suspend () -> T,
    content: @Composable ColumnScope.(T) -> Unit
) {
    var attempt by remember { mutableIntStateOf(0) }
    var data by remember(key) { mutableStateOf<T?>(null) }
    var error by remember(key) { mutableStateOf<String?>(null) }
    LaunchedEffect(key, attempt) {
        error = null
        try {
            data = fetch()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (e is HttpException && e.code() == 401) onExpired()
            error = e.userMessage()
        }
    }
    val value = data
    val problem = error
    when {
        problem != null -> {
            Text(problem, color = MaterialTheme.colorScheme.error)
            Button(onClick = { attempt++ }) { Text("Retry") }
        }
        value == null -> CircularProgressIndicator(Modifier.align(Alignment.CenterHorizontally))
        else -> content(value)
    }
}

@Composable
fun InfoCard(title: String, vararg lines: String, onClick: (() -> Unit)? = null, extra: @Composable ColumnScope.() -> Unit = {}) {
    val body: @Composable ColumnScope.() -> Unit = {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            lines.forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
            extra()
        }
    }
    if (onClick == null) ElevatedCard(Modifier.fillMaxWidth(), content = body)
    else ElevatedCard(onClick = onClick, modifier = Modifier.fillMaxWidth(), content = body)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Dropdown(label: String, options: List<Pair<Int, String>>, selected: Int?, onSelect: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = open, onExpandedChange = { open = it }) {
        OutlinedTextField(
            value = options.firstOrNull { it.first == selected }?.second.orEmpty(),
            onValueChange = {}, readOnly = true, label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(open) },
            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
        )
        ExposedDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { (id, name) ->
                DropdownMenuItem(text = { Text(name) }, onClick = { onSelect(id); open = false })
            }
        }
    }
}
