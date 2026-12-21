package com.communityconnect.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.provider.OpenableColumns
import androidx.exifinterface.media.ExifInterface
import java.io.ByteArrayOutputStream

const val MAX_FILE_BYTES = 5 * 1024 * 1024

/** Shrinks a photo, applies its rotation and returns JPEG bytes (old metadata is dropped). */
fun preparePhoto(context: Context, uri: Uri): ByteArray {
    fun open() = requireNotNull(context.contentResolver.openInputStream(uri)) { "Cannot read photo" }
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    open().use { BitmapFactory.decodeStream(it, null, bounds) }
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 2048) sample *= 2
    val options = BitmapFactory.Options().apply { inSampleSize = sample }
    val bitmap = requireNotNull(open().use { BitmapFactory.decodeStream(it, null, options) }) { "Not an image" }
    val degrees = open().use { ExifInterface(it).rotationDegrees }
    val upright = if (degrees == 0) bitmap else Bitmap.createBitmap(
        bitmap, 0, 0, bitmap.width, bitmap.height, Matrix().apply { postRotate(degrees.toFloat()) }, true
    )
    return ByteArrayOutputStream().also { upright.compress(Bitmap.CompressFormat.JPEG, 80, it) }.toByteArray()
}

/** Returns file name and bytes; fails for files over 5 MB. */
fun readReport(context: Context, uri: Uri): Pair<String, ByteArray> {
    val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
        if (it.moveToFirst()) it.getString(0) else null
    } ?: "report"
    val bytes = requireNotNull(context.contentResolver.openInputStream(uri)) { "Cannot read file" }.use { input ->
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            out.write(buffer, 0, n)
            require(out.size() <= MAX_FILE_BYTES) { "Report must be 5 MB or smaller" }
        }
        out.toByteArray()
    }
    return name to bytes
}
