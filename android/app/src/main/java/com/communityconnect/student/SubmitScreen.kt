package com.communityconnect.student

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.communityconnect.data.*
import com.communityconnect.ui.*
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SubmitScreen(
    session: Session, vm: SubmitViewModel, onExpired: () -> Unit,
    openCamera: () -> Unit, back: () -> Unit, done: () -> Unit
) {
    var showDate by remember { mutableStateOf(false) }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { it?.let(vm::addFromGallery) }
    val document = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(vm::attachReport) }
    // The camera opens even if location is refused; the photo is then saved without GPS
    val permissions = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result[Manifest.permission.CAMERA] == true) openCamera()
        else vm.error = "Camera permission was refused. You can upload a photo instead."
    }

    AppScaffold("Submit activity", actions = { TextButton(onClick = back) { Text("Back") } }) {
        Load(Unit, onExpired, {
            Api.instance.programs(session.auth).filter { it.joined == 1 && it.status == "OPEN" } to
                Api.instance.categories(session.auth)
        }) { (programs, categories) ->
            if (programs.isEmpty()) Text("Join a program first from the Programs tab.")
            Dropdown("Program", programs.map { it.id to it.title }, vm.programId) { vm.programId = it }
            Dropdown("Category", categories.map { it.id to it.name } + (0 to "Other"), vm.categoryId) { vm.categoryId = it }
        }
        if (vm.categoryId == 0) Field(vm.customCategory, { vm.customCategory = it }, "Your category")
        Field(vm.title, { vm.title = it }, "Activity title")
        OutlinedTextField(vm.description, { vm.description = it }, Modifier.fillMaxWidth(),
            label = { Text("What did you do?") }, minLines = 3)
        OutlinedButton(onClick = { showDate = true }, Modifier.fillMaxWidth()) {
            Text(if (vm.date.isEmpty()) "Pick activity date" else "Date: ${vm.date}")
        }
        Field(vm.hours, { vm.hours = it }, "Hours spent", KeyboardType.Decimal)

        Text("Photos (${vm.photos.size}/4)", style = MaterialTheme.typography.titleMedium)
        vm.photos.forEachIndexed { index, photo ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                val preview = remember(photo) {
                    android.graphics.BitmapFactory.decodeByteArray(photo.bytes, 0, photo.bytes.size,
                        android.graphics.BitmapFactory.Options().apply { inSampleSize = 8 }).asImageBitmap()
                }
                Image(preview, "Photo ${index + 1}", Modifier.size(72.dp))
                Text(
                    when {
                        photo.source == "UPLOAD" -> "Uploaded"
                        photo.latitude != null -> "Camera, GPS saved"
                        else -> "Camera, no GPS"
                    }, Modifier.weight(1f).padding(horizontal = 8.dp)
                )
                TextButton(onClick = { vm.photos.remove(photo) }) { Text("Remove") }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(enabled = vm.photos.size < 4 && !vm.busy, onClick = {
                permissions.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION))
            }) { Text("Take photo") }
            OutlinedButton(enabled = vm.photos.size < 4 && !vm.busy, onClick = {
                gallery.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            }) { Text("Upload photo") }
        }
        OutlinedButton(enabled = !vm.busy, onClick = {
            document.launch(arrayOf("application/pdf",
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document"))
        }) { Text(vm.report?.first ?: "Attach report (PDF/DOCX, optional)") }
        if (vm.report != null) TextButton(onClick = { vm.report = null }) { Text("Remove report") }

        vm.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        SubmitButton("Submit", vm.busy) { vm.submit(session.auth, done) }
    }

    if (showDate) {
        val picker = rememberDatePickerState()
        DatePickerDialog(
            onDismissRequest = { showDate = false },
            confirmButton = {
                TextButton(onClick = {
                    picker.selectedDateMillis?.let {
                        val day = Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()
                        if (day.isAfter(LocalDate.now())) vm.error = "Date cannot be in the future"
                        else { vm.date = day.toString(); vm.error = null }
                    }
                    showDate = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showDate = false }) { Text("Cancel") } }
        ) { DatePicker(picker) }
    }
}
