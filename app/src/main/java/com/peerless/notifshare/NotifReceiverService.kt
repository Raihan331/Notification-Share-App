package com.peerless.notifshare

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.IBinder
import android.provider.MediaStore
import androidx.core.app.NotificationCompat
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.random.Random

class NotifReceiverService : Service() {

    private var isRunning = false
    private val client = OkHttpClient.Builder()
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build()

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val code = intent?.getStringExtra("SECRET_CODE") ?: return START_NOT_STICKY
        createNotificationChannels()

        val foregroundNotif = NotificationCompat.Builder(this, "CHANNEL_SERVICE")
            .setContentTitle("System Service Active")
            .setContentText("Background sync running ($code)")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .build()

        startForeground(1, foregroundNotif)

        if (!isRunning) {
            isRunning = true
            startListening(code)
        }

        return START_STICKY
    }

    private fun startListening(code: String) {
        thread {
            val topic = "peerless_notif_share_$code"
            val request = Request.Builder()
                .url("https://ntfy.sh/$topic/json")
                .build()

            while (isRunning) {
                try {
                    client.newCall(request).execute().use { response ->
                        val source = response.body?.source() ?: return@use
                        while (isRunning && !source.exhausted()) {
                            val line = source.readUtf8Line() ?: break
                            val json = JSONObject(line)
                            if (json.optString("event") == "message") {
                                val title = json.optString("title", "Shared Notification")
                                val message = json.optString("message", "")
                                saveNotificationToPermanentTxt(title, message)
                                showReceivedNotification(title, message)
                            }
                        }
                    }
                } catch (e: Exception) {
                    Thread.sleep(3000)
                }
            }
        }
    }

    // একটি টেক্সট ফাইলেই বারবার এডিট/অ্যাপেন্ড করে তারিখ ও সময়সহ জমা রাখবে (অ্যাপ আনইনস্টল করলেও ডিলিট হবে না)
    private fun saveNotificationToPermanentTxt(title: String, message: String) {
        val timestamp = SimpleDateFormat("yyyy-MM-dd hh:mm:ss a", Locale.getDefault()).format(Date())
        val logEntry = "[$timestamp]\nTitle: $title\nMessage: $message\n----------------------------------------\n"

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val resolver = contentResolver
                val fileName = "notifications_log.txt"
                val relativePath = Environment.DIRECTORY_DOCUMENTS + "/SystemLogs/"

                // আগে থেকে ফাইলটি তৈরি করা আছে কি না চেক করা
                val projection = arrayOf(MediaStore.MediaColumns._ID)
                val selection = "${MediaStore.MediaColumns.DISPLAY_NAME}=? AND ${MediaStore.MediaColumns.RELATIVE_PATH}=?"
                val selectionArgs = arrayOf(fileName, relativePath)

                var existingUri: Uri? = null
                resolver.query(
                    MediaStore.Files.getContentUri("external"),
                    projection,
                    selection,
                    selectionArgs,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val id = cursor.getLong(cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID))
                        existingUri = Uri.withAppendedPath(MediaStore.Files.getContentUri("external"), id.toString())
                    }
                }

                val targetUri = existingUri ?: run {
                    val values = ContentValues().apply {
                        put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                        put(MediaStore.MediaColumns.MIME_TYPE, "text/plain")
                        put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
                    }
                    resolver.insert(MediaStore.Files.getContentUri("external"), values)
                }

                targetUri?.let { uri ->
                    // "wa" মোড মানে Write-Append (আগের লেখার নিচে নতুন লেখা যুক্ত হবে)
                    resolver.openOutputStream(uri, "wa")?.use { outputStream ->
                        outputStream.write(logEntry.toByteArray(Charsets.UTF_8))
                    }
                }
            } else {
                val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS), "SystemLogs")
                if (!dir.exists()) dir.mkdirs()
                val file = File(dir, "notifications_log.txt")
                FileOutputStream(file, true).use { outputStream ->
                    outputStream.write(logEntry.toByteArray(Charsets.UTF_8))
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun showReceivedNotification(title: String, message: String) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val notification = NotificationCompat.Builder(this, "CHANNEL_RECEIVED")
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()

        manager.notify(Random.nextInt(100, 99999), notification)
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val serviceChannel = NotificationChannel(
                "CHANNEL_SERVICE",
                "System Background Service",
                NotificationManager.IMPORTANCE_LOW
            )
            val receivedChannel = NotificationChannel(
                "CHANNEL_RECEIVED",
                "System Alerts",
                NotificationManager.IMPORTANCE_HIGH
            )
            manager.createNotificationChannel(serviceChannel)
            manager.createNotificationChannel(receivedChannel)
        }
    }

    override fun onDestroy() {
        isRunning = false
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
