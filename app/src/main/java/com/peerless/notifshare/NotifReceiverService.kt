package com.peerless.notifshare

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread
import kotlin.random.Random

class NotifReceiverService : Service() {

    @Volatile
    private var isRunning = false
    private val client = OkHttpClient.Builder()
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build()

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val prefs = getSharedPreferences("PeerlessPrefs", Context.MODE_PRIVATE)
        val code = intent?.getStringExtra("SECRET_CODE")
            ?: prefs.getString("receive_code", null)
            ?: return START_NOT_STICKY

        createNotificationChannels()

        val foregroundNotif = NotificationCompat.Builder(this, "CHANNEL_SERVICE")
            .setContentTitle("Receiver Active")
            .setContentText("Listening on code: $code")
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
                                val title = json.optString("title", "Notification")
                                val message = json.optString("message", "")
                                showReceivedNotification(title, message)
                            }
                        }
                    }
                } catch (e: Exception) {
                    try { Thread.sleep(3000) } catch (_: Throwable) {}
                }
            }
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
                "Receiver Background Service",
                NotificationManager.IMPORTANCE_LOW
            )
            val receivedChannel = NotificationChannel(
                "CHANNEL_RECEIVED",
                "Shared Notifications",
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
