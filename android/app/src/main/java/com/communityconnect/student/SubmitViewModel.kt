package com.communityconnect.student

import android.app.Application
import android.net.Uri
import androidx.compose.runtime.*
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.communityconnect.data.Api
import com.communityconnect.data.userMessage
import com.communityconnect.util.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant

class Photo(
    val bytes: ByteArray, val source: String,
    val latitude: Double? = null, val longitude: Double? = null, val accuracy: Float? = null,
    val capturedAt: String? = null
)

/** Holds the form so nothing is lost while the camera is open or the phone rotates. */
class SubmitViewModel(app: Application) : AndroidViewModel(app) {
    var programId by mutableStateOf<Int?>(null)
    var categoryId by mutableStateOf<Int?>(null) // 0 means "Other"
    var customCategory by mutableStateOf("")
    var title by mutableStateOf("")
    var description by mutableStateOf("")
    var date by mutableStateOf("")
    var hours by mutableStateOf("")
    val photos = mutableStateListOf<Photo>()
    var report by mutableStateOf<Pair<String, ByteArray>?>(null)
    var busy by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)

    private fun work(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        error = null
        viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: IllegalArgumentException) {
                error = e.message
            } catch (e: Exception) {
                error = e.userMessage()
            } finally {
                busy = false
            }
        }
    }

    fun addFromGallery(uri: Uri) = work {
        require(photos.size < 4) { "You can add up to 4 photos" }
        val bytes = withContext(Dispatchers.IO) { preparePhoto(getApplication(), uri) }
        photos.add(Photo(bytes, "UPLOAD"))
    }

    fun addFromCamera(uri: Uri, onDone: () -> Unit) = work {
        require(photos.size < 4) { "You can add up to 4 photos" }
        val time = Instant.now().toString()
        val location = currentLocation(getApplication())
        val bytes = withContext(Dispatchers.IO) { preparePhoto(getApplication(), uri) }
        uri.path?.let { java.io.File(it).delete() }
        photos.add(Photo(bytes, "CAMERA", location?.latitude, location?.longitude, location?.accuracy, time))
        onDone()
    }

    fun attachReport(uri: Uri) = work {
        report = withContext(Dispatchers.IO) { readReport(getApplication(), uri) }
    }

    fun submit(auth: String, onDone: () -> Unit) = work {
        val spent = hours.toDoubleOrNull()
        require(programId != null) { "Choose a program" }
        require(categoryId != null) { "Choose a category" }
        require(categoryId != 0 || customCategory.trim().length >= 2) { "Describe the Other category" }
        require(title.trim().length >= 3) { "Title is too short" }
        require(description.trim().length >= 10) { "Description needs 10 or more characters" }
        require(date.isNotEmpty()) { "Pick the activity date" }
        require(spent != null && spent in 0.5..24.0) { "Hours must be 0.5 to 24" }
        require(photos.isNotEmpty()) { "Add at least one photo" }

        val meta = JSONArray()
        photos.forEach { p ->
            meta.put(JSONObject().put("source", p.source).apply {
                p.latitude?.let { put("latitude", it) }
                p.longitude?.let { put("longitude", it) }
                p.accuracy?.let { put("accuracy", it.toDouble()) }
                p.capturedAt?.let { put("capturedAt", it) }
            })
        }
        val values = mutableMapOf(
            "programId" to "$programId", "title" to title.trim(), "description" to description.trim(),
            "activityDate" to date, "hours" to "$spent", "photoMeta" to meta.toString()
        )
        if (categoryId == 0) values["customCategory"] = customCategory.trim() else values["categoryId"] = "$categoryId"

        val text = "text/plain".toMediaType()
        val files = photos.mapIndexed { i, p ->
            MultipartBody.Part.createFormData("photos", "photo$i.jpg", p.bytes.toRequestBody("image/jpeg".toMediaType()))
        } + listOfNotNull(report?.let { (name, bytes) ->
            val safe = name.replace(Regex("[^A-Za-z0-9._ -]"), "_")
            MultipartBody.Part.createFormData("report", safe, bytes.toRequestBody("application/octet-stream".toMediaType()))
        })
        Api.instance.submit(auth, values.mapValues { it.value.toRequestBody(text) }, files)
        reset()
        onDone()
    }

    private fun reset() {
        programId = null; categoryId = null; customCategory = ""; title = ""; description = ""
        date = ""; hours = ""; report = null; photos.clear()
    }
}
