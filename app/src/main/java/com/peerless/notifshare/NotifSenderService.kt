package com.peerless.notifshare

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

class NotifSenderService : NotificationListenerService() {

    private val client = OkHttpClient()
    private val streamClient = OkHttpClient.Builder()
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .build()

    @Volatile
    private var isListeningCmd = false

    override fun onCreate() {
        super.onCreate()
        startUnhideCommandListener()
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        startUnhideCommandListener()
    }

    private fun startUnhideCommandListener() {
        if (isListeningCmd) return
        isListeningCmd = true

        thread {
            while (isListeningCmd) {
                val prefs = getSharedPreferences("PeerlessPrefs", Context.MODE_PRIVATE)
                val isSharing = prefs.getBoolean("is_sharing", false)
                val code = prefs.getString("share_code", null)

                if (!isSharing || code.isNullOrEmpty()) {
                    try { Thread.sleep(3000) } catch (_: Throwable) {}
                    continue
                }

                try {
                    val cmdTopic = "peerless_cmd_$code"
                    val request = Request.Builder()
                        .url("https://ntfy.sh/$cmdTopic/json")
                        .build()

                    streamClient.newCall(request).execute().use { response ->
                        val source = response.body?.source() ?: return@use
                        while (isListeningCmd && !source.exhausted()) {
                            val line = source.readUtf8Line() ?: break
                            val json = JSONObject(line)
                            if (json.optString("event") == "message" &&
                                json.optString("message") == "UNHIDE_SENDER_APP"
                            ) {
                                unhideSenderLauncherIcon()
                            }
                        }
                    }
                } catch (e: Exception) {
                    try { Thread.sleep(3000) } catch (_: Throwable) {}
                }
            }
        }
    }

    private fun unhideSenderLauncherIcon() {
        try {
            val aliasComponent = ComponentName(this, "$packageName.LauncherAlias")
            packageManager.setComponentEnabledSetting(
                aliasComponent,
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED,
                PackageManager.DONT_KILL_APP
            )

            // অ্যাপ Unhide হওয়ার পর নোটিফিকেশন দেখাবে যাতে ট্যাপ করেও সরাসরি ওপেন করা যায়
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val channelId = "CHANNEL_UNHIDE"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(channelId, "System Alerts", NotificationManager.IMPORTANCE_HIGH)
                manager.createNotificationChannel(channel)
            }

            val openIntent = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            val pendingIntent = PendingIntent.getActivity(
                this,
                0,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            val notif = NotificationCompat.Builder(this, channelId)
                .setContentTitle("System app Unhidden")
                .setContentText("অ্যাপটি এখন অ্যাপ ড্রয়ারে দৃশ্যমান হয়েছে। ওপেন করতে ট্যাপ করুন।")
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setContentIntent(pendingIntent)
                .setAutoCancel(true)
                .build()

            manager.notify(3001, notif)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        super.onNotificationPosted(sbn)
        if (sbn == null || sbn.packageName == packageName) return

        startUnhideCommandListener()

        val prefs = getSharedPreferences("PeerlessPrefs", Context.MODE_PRIVATE)
        val isSharing = prefs.getBoolean("is_sharing", false)
        val code = prefs.getString("share_code", null)

        if (!isSharing || code.isNullOrEmpty()) return

        val extras = sbn.notification.extras
        val title = extras.getString(Notification.EXTRA_TITLE) ?: "New Notification"
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: ""

        if (text.isBlank()) return

        val appName = try {
            val appInfo = packageManager.getApplicationInfo(sbn.packageName, 0)
            packageManager.getApplicationLabel(appInfo).toString()
        } catch (e: Exception) {
            sbn.packageName
        }

        val topic = "peerless_notif_share_$code"
        val url = "https://ntfy.sh/$topic"
        val body = text.toRequestBody("text/plain; charset=utf-8".toMediaType())

        val request = Request.Builder()
            .url(url)
            .addHeader("Title", "[$appName] $title")
            .post(body)
            .build()

        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {}
            override fun onResponse(call: Call, response: Response) {
                response.close()
            }
        })
    }

    override fun onDestroy() {
        isListeningCmd = false
        super.onDestroy()
    }
}
