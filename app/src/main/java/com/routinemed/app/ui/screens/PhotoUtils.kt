package com.routinemed.app.ui.screens

import android.net.Uri
import java.io.File

internal fun photosDir(context: android.content.Context): File =
    File(context.filesDir, "photos").also { it.mkdirs() }

internal fun createPhotoFile(context: android.content.Context): File =
    File(photosDir(context), "med_${System.currentTimeMillis()}.jpg")

internal fun copyUriToInternalStorage(context: android.content.Context, uri: Uri): String? = try {
    val dest = createPhotoFile(context)
    context.contentResolver.openInputStream(uri)?.use { it.copyTo(dest.outputStream()) }
    dest.absolutePath
} catch (e: Exception) {
    null
}
