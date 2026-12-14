package com.example.jetpacknavigatepeopleroomcrudmediastarter

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File

private const val FILE_PROVIDER_AUTHORITY = "com.example.jetpacknavigatepeopleroomcrudmediastarter.fileprovider"

/**
 * Creates a new, empty JPEG file under this app's private
 * filesDir/photos/ (never external/shared storage — nothing here needs
 * to be visible to the system Gallery or to any other app), named after
 * the person it's for plus a timestamp so retaking a photo never
 * collides with, or silently reuses, a stale file from an earlier shot
 * of the same person.
 */
fun newPhotoFile(context: Context, personId: Int): File {
    val photosDir = File(context.filesDir, "photos").apply { mkdirs() }
    val fileName = "person_${personId}_${System.currentTimeMillis()}.jpg"
    return File(photosDir, fileName)
}

/**
 * Turns a private File into the content:// Uri the camera app needs: the
 * camera runs as a different app entirely, and Android (since API 29) no
 * longer lets one app hand a file:// path on another app's private
 * storage to anything outside that app — FileProvider is what mints a
 * Uri the camera is allowed to write through, scoped to exactly the
 * single file requested, without this app's private directory ever
 * becoming broadly readable.
 */
fun uriForPhotoFile(context: Context, file: File): Uri =
    FileProvider.getUriForFile(context, FILE_PROVIDER_AUTHORITY, file)
