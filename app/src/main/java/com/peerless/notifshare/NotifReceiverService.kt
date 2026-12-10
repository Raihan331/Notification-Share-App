package com.peerless.notifshare

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.concurrent.thread

class NotifReceiverService : Service() {

    @Volatile
    private var isRunning = false
    private var activeThread: Thread? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val code = intent?.getStringExtra("code") ?: return START_NOT_STICKY

        createChannels()
        val fgNotif = NotificationCompat.Builder(this, "fg_channel")
            .setContentTitle("Peerless Notif Receiver চালু আছে")
            .setContentText("গোপন কোড: $code")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .build()

        startForeground(1001, fgNotif)

        isRunning = false
        activeThread?.interrupt()

        isRunning = true
        activeThread = thread {
            listenToStream(code)
        }

        return START_STICKY
    }

    private fun listenToStream(code: String) {
        val topic = "peerless_notif_$code"
        while (isRunning) {
            try {
                val url = URL("https://ntfy.sh/$topic/json")
                val conn = url.openConnection() as HttpURLConnection
                conn.readTimeout = 0
                conn.connectTimeout = 15000

                val reader = BufferedReader(InputStreamReader(conn.inputStream, "UTF-8"))
                var line: String? = null
                while (isRunning && reader.readLine().also { line = it } != null) {
                    val currentLine = line ?: continue
                    if (currentLine.isBlank()) continue
                    val wrapper = JSONObject(currentLine)
                    if (wrapper.optString("event") == "message") {
                        val rawMsg = wrapper.optString("message")
                        try {
                            val data = JSONObject(rawMsg)
                            val app = data.optString("app", "Shared App")
                            val title = data.optString("title", "New Notification")
                            val text = data.optString("text", "")

                            // ১. ব্লক করা অ্যাপ কি না তা চেক করা
                            val prefs = getSharedPreferences("notif_share", MODE_PRIVATE)
                            val blockedSet = prefs.getStringSet("blocked_apps", emptySet()) ?: emptySet()
                            val isBlocked = blockedSet.any { blockedName ->
                                app.equals(blockedName.trim(), ignoreCase = true) ||
                                app.lowercase().contains(blockedName.trim().lowercase())
                            }
                            if (isBlocked) continue

                            // ২. নোটিফিকেশন ফোনে সেভ করা (ডিলিট ও ক্লিয়ার করার জন্য)
                            saveNotificationToStorage(app, title, text)

                            // ৩. স্ট্যাটাস বারে নোটিফিকেশন দেখানো
                            showReceivedNotification(app, title, text)

                            // ৪. অ্যাপ খোলা থাকলে UI রিফ্রেশ করা
                            val uiIntent = Intent("com.peerless.notifshare.NEW_NOTIF")
                            uiIntent.setPackage(packageName)
                            sendBroadcast(uiIntent)
                        } catch (_: Exception) { }
                    }
                }
                reader.close()
                conn.disconnect()
            } catch (e: Exception) {
                try { Thread.sleep(3000) } catch (_: InterruptedException) {}
            }
        }
    }

    private fun saveNotificationToStorage(app: String, title: String, text: String) {
        val prefs = getSharedPreferences("notif_share", MODE_PRIVATE)
        val arr = JSONArray(prefs.getString("saved_notifs", "[]") ?: "[]")
        val timeStr = SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date())

        val obj = JSONObject()
        obj.put("app", app)
        obj.put("title", title)
        obj.put("text", text)
        obj.put("time", timeStr)

        arr.put(obj)
        prefs.edit().putString("saved_notifs", arr.toString()).apply()
    }

    private fun showReceivedNotification(app: String, title: String, text: String) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val notif = NotificationCompat.Builder(this, "received_channel")
            .setContentTitle("[$app] $title")
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setSmallIcon(android.R.drawable.ic_popup_reminder)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()

        nm.notify(System.currentTimeMillis().toInt(), notif)
    }

    private fun createChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val fg = NotificationChannel("fg_channel", "Background Receiver", NotificationManager.IMPORTANCE_LOW)
            val rec = NotificationChannel("received_channel", "Shared Notifications", NotificationManager.IMPORTANCE_HIGH)
            nm.createNotificationChannel(fg)
            nm.createNotificationChannel(rec)
        }
    }

    override fun onDestroy() {
        isRunning = false
        activeThread?.interrupt()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
