package com.tailgunnerx.frameextractor

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import androidx.documentfile.provider.DocumentFile
import androidx.exifinterface.media.ExifInterface
import java.io.File
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

internal fun saveFrame(context: Context, bitmap: Bitmap, name: String, options: ExportOptions): String {
    fun compress(out: OutputStream) {
        check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) { "PNG encoding failed" }
    }

    // A document provider may supply a write-only pipe. Edit EXIF before copying to it.
    val temp = options.captureTime?.let { File.createTempFile("frame", ".png", context.cacheDir) }
    try {
        if (temp != null) {
            temp.outputStream().use(::compress)
            val date = Date(checkNotNull(options.captureTime))
            val format = SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            ExifInterface(temp.absolutePath).apply {
                setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, format.format(date))
                setAttribute(ExifInterface.TAG_OFFSET_TIME_ORIGINAL, "+00:00")
                setAttribute(ExifInterface.TAG_SUBSEC_TIME_ORIGINAL, "%03d".format(Locale.US, date.time % 1000))
                saveAttributes()
            }
        }
        val write: (OutputStream) -> Unit = { out ->
            if (temp == null) compress(out) else temp.inputStream().use { it.copyTo(out) }
        }
        return when {
            options.tree != null -> saveDocument(context, options.tree, options.folder, name, write)
            Build.VERSION.SDK_INT >= 29 -> saveMedia(context, options, name, write)
            else -> saveLegacy(context, options.folder, name, write)
        }
    } finally {
        temp?.delete()
    }
}

private fun saveDocument(
    context: Context, tree: String, folder: String?, name: String, write: (OutputStream) -> Unit
): String {
    val root = DocumentFile.fromTreeUri(context, Uri.parse(tree))
    check(root != null && root.canWrite()) { "Choose a writable export folder in Settings" }
    val dir = if (folder == null) root else root.findFile(folder) ?: root.createDirectory(folder)
    check(dir != null && dir.isDirectory) { "Cannot open video folder" }
    // Create a new document on every export. Never open an existing file for writing.
    val file = dir.createFile("image/png", name) ?: error("Cannot create frame")
    try {
        checkNotNull(context.contentResolver.openOutputStream(file.uri)).use(write)
        return file.name ?: name
    } catch (e: Exception) {
        file.delete()
        throw e
    }
}

@RequiresApi(29)
private fun saveMedia(
    context: Context, options: ExportOptions, name: String, write: (OutputStream) -> Unit
): String {
    val resolver = context.contentResolver
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, name)
        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
        put(MediaStore.Images.Media.RELATIVE_PATH,
            listOfNotNull(Environment.DIRECTORY_PICTURES, "FrameExtractor", options.folder).joinToString("/"))
        put(MediaStore.Images.Media.IS_PENDING, 1)
    }
    // MediaStore allocates a unique path on insertion, including for duplicate display names.
    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
        ?: error("Cannot create frame in Pictures")
    try {
        checkNotNull(resolver.openOutputStream(uri)).use(write)
        values.clear()
        values.put(MediaStore.Images.Media.IS_PENDING, 0)
        options.captureTime?.let { values.put(MediaStore.Images.Media.DATE_TAKEN, it) }
        check(resolver.update(uri, values, null, null) > 0) { "Cannot publish frame" }
    } catch (e: Exception) {
        resolver.delete(uri, null, null)
        throw e
    }
    return resolver.query(uri, arrayOf(MediaStore.Images.Media.DISPLAY_NAME), null, null, null)
        ?.use { if (it.moveToFirst()) it.getString(0) else null } ?: name
}

@Suppress("DEPRECATION")
private fun saveLegacy(
    context: Context, folder: String?, name: String, write: (OutputStream) -> Unit
): String {
    val root = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "FrameExtractor")
    val dir = if (folder == null) root else File(root, folder)
    check(dir.mkdirs() || dir.isDirectory) { "Cannot create export folder" }
    val file = File(dir, uniqueName(name) { File(dir, it).exists() })
    check(file.createNewFile()) { "File already exists" }
    try {
        file.outputStream().use(write)
    } catch (e: Exception) {
        file.delete()
        throw e
    }
    MediaScannerConnection.scanFile(context, arrayOf(file.absolutePath), arrayOf("image/png"), null)
    return file.name
}
