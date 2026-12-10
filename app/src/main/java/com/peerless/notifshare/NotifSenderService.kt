package com.peerless.notifshare

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

class NotifSenderService : NotificationListenerService() {

    private var lastSentHash = ""

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        super.onNotificationPosted(sbn)
        if (sbn == null) return

        // নিজের অ্যাপের নোটিফিকেশন ইগনোর করবে (লুপ বন্ধ রাখতে)
        if (sbn.packageName == packageName) return
        if ((sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return

        val prefs = getSharedPreferences("notif_share", MODE_PRIVATE)
        if (!prefs.getBoolean("is_sharing", false)) return

        val code = prefs.getString("share_code", "") ?: ""
        if (code.isEmpty()) return

        val extras = sbn.notification.extras
        val title = extras.getString(Notification.EXTRA_TITLE)?.trim() ?: return
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim() ?: return

        val appName = try {
            val pm = applicationContext.packageManager
            val ai = pm.getApplicationInfo(sbn.packageName, 0)
            pm.getApplicationLabel(ai).toString()
        } catch (e: Exception) {
            sbn.packageName
        }

        val currentHash = "$appName|$title|$text"
        if (currentHash == lastSentHash) return
        lastSentHash = currentHash

        // ক্লাউড রিলেতে নোটিফিকেশন পাঠানো
        thread {
            try {
                val topic = "peerless_notif_$code"
                val url = URL("https://ntfy.sh/$topic")
                val conn = url.openConnection() as HttpURLConnection
                conn.requestMethod = "POST"
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8")

                val json = JSONObject()
                json.put("app", appName)
                json.put("title", title)
                json.put("text", text)

                val writer = OutputStreamWriter(conn.outputStream, "UTF-8")
                writer.write(json.toString())
                writer.flush()
                writer.close()

                conn.responseCode
                conn.disconnect()
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }
}
