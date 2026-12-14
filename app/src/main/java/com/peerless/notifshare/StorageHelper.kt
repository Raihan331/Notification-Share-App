package com.notifshare.app

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object StorageHelper {

    fun saveNotificationToDailyTxt(context: Context, appName: String, title: String, text: String, timeStr: String) {
        val dateStamp = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())
        val fileName = "Notif_$dateStamp.txt"
        val logEntry = "[$timeStr] ($appName) $title: $text\n----------------------------------------\n"

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = context.contentResolver
                val collection = MediaStore.Files.getContentUri("external")
                val selection = "${MediaStore.MediaColumns.DISPLAY_NAME}=? AND ${MediaStore.MediaColumns.RELATIVE_PATH}=?"
                val selectionArgs = arrayOf(fileName, "${Environment.DIRECTORY_DOCUMENTS}/NotifShare/")

                var existingUri: Uri? = null
                resolver.query(collection, arrayOf(MediaStore.MediaColumns._ID), selection, selectionArgs, null)?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val id = cursor.getLong(cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID))
                        existingUri = Uri.withAppendedPath(collection, id.toString())
                    }
                }

                if (existingUri != null) {
                    resolver.openOutputStream(existingUri!!, "wa")?.use { os ->
                        os.write(logEntry.toByteArray())
                    }
                } else {
                    val values = ContentValues().apply {
                        put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                        put(MediaStore.MediaColumns.MIME_TYPE, "text/plain")
                        put(MediaStore.MediaColumns.RELATIVE_PATH, "${Environment.DIRECTORY_DOCUMENTS}/NotifShare")
                    }
                    val newUri = resolver.insert(collection, values)
                    newUri?.let { uri ->
                        resolver.openOutputStream(uri, "w")?.use { os ->
                            os.write(logEntry.toByteArray())
                        }
                    }
                }
            } else {
                val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS), "NotifShare")
                if (!dir.exists()) dir.mkdirs()
                val file = File(dir, fileName)
                FileOutputStream(file, true).use { fos ->
                    fos.write(logEntry.toByteArray())
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }
}
