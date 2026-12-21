package com.communityconnect.ui

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.communityconnect.data.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.ResponseBody

/** Runs one server call at a time and keeps its result message. */
class Action {
    var busy by mutableStateOf(false)
        private set
    var message by mutableStateOf<String?>(null)

    suspend fun perform(block: suspend () -> String) {
        if (busy) return
        busy = true
        message = null
        try {
            message = block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            message = e.userMessage()
        } finally {
            busy = false
        }
    }
}

@Composable
fun RemotePhoto(session: Session, fileId: Int) {
    var image by remember(fileId) { mutableStateOf<ImageBitmap?>(null) }
    var failed by remember(fileId) { mutableStateOf(false) }
    LaunchedEffect(fileId) {
        try {
            val body = Api.instance.file(session.auth, fileId)
            image = withContext(Dispatchers.IO) {
                val bytes = body.use { it.bytes() }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
            }
            failed = image == null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            failed = true
        }
    }
    val value = image
    when {
        value != null -> Image(value, "Activity photo", Modifier.fillMaxWidth().height(220.dp), contentScale = ContentScale.Fit)
        failed -> Text("Could not load photo")
        else -> CircularProgressIndicator()
    }
}

/** Lets the user choose where to save, then downloads into that file. */
@Composable
fun SaveButton(label: String, fileName: String, download: suspend () -> ResponseBody) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val action = remember { Action() }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri: Uri? ->
        if (uri != null) scope.launch {
            action.perform {
                val body = download()
                withContext(Dispatchers.IO) {
                    body.use { source ->
                        requireNotNull(context.contentResolver.openOutputStream(uri)).use { source.byteStream().copyTo(it) }
                    }
                }
                "Saved"
            }
        }
    }
    OutlinedButton(enabled = !action.busy, onClick = { picker.launch(fileName) }) { Text(label) }
    action.message?.let { Text(it) }
}
