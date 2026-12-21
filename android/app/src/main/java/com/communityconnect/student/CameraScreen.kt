package com.communityconnect.student

import android.net.Uri
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.view.LifecycleCameraController
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.communityconnect.ui.AppFooter
import com.communityconnect.ui.SubmitButton
import java.io.File

@Composable
fun CameraScreen(vm: SubmitViewModel, back: () -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val controller = remember { LifecycleCameraController(context) }
    var capturing by remember { mutableStateOf(false) }
    DisposableEffect(owner) {
        controller.bindToLifecycle(owner)
        onDispose { controller.unbind() }
    }
    Scaffold(bottomBar = { AppFooter() }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            AndroidView(
                factory = { PreviewView(it).apply { this.controller = controller } },
                modifier = Modifier.weight(1f).fillMaxWidth()
            )
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                vm.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                SubmitButton("Capture with GPS", capturing || vm.busy) {
                    capturing = true
                    val file = File(context.cacheDir, "capture-${System.currentTimeMillis()}.jpg")
                    try {
                        controller.takePicture(
                            ImageCapture.OutputFileOptions.Builder(file).build(),
                            ContextCompat.getMainExecutor(context),
                            object : ImageCapture.OnImageSavedCallback {
                                override fun onImageSaved(results: ImageCapture.OutputFileResults) {
                                    capturing = false
                                    vm.addFromCamera(Uri.fromFile(file), back)
                                }
                                override fun onError(exception: ImageCaptureException) {
                                    capturing = false
                                    vm.error = "Could not take the photo. Try again."
                                }
                            }
                        )
                    } catch (e: IllegalStateException) {
                        capturing = false
                        vm.error = "Camera is not ready yet. Try again."
                    }
                }
                TextButton(onClick = back) { Text("Cancel") }
            }
        }
    }
}
