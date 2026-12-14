package com.notifshare.app

import android.app.Notification
import android.content.pm.PackageManager
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.google.firebase.database.FirebaseDatabase
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class NotifListenerService : NotificationListenerService() {

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        super.onNotificationPosted(sbn)
        if (sbn == null) return

        val prefs = PrefsManager(this)
        if (prefs.role != "SENDER" || !prefs.isPaired || !prefs.isSendingActive) return

        val pkgName = sbn.packageName ?: return
        if (pkgName == packageName) return // নিজের অ্যাপের নোটিফিকেশন বাদ

        val extras = sbn.notification?.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: ""
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: ""

        if (title.isBlank() && text.isBlank()) return

        val appName = try {
            val appInfo = packageManager.getApplicationInfo(pkgName, 0)
            packageManager.getApplicationLabel(appInfo).toString()
        } catch (e: PackageManager.NameNotFoundException) {
            pkgName
        }

        val timeFormatted = SimpleDateFormat("hh:mm:ss a", Locale.getDefault()).format(Date())
        val code = prefs.pairingCode
        if (code.isEmpty()) return

        val dbRef = FirebaseDatabase.getInstance().getReference("sessions").child(code).child("notifications")
        val notifId = dbRef.push().key ?: return

        val notifData = NotifModel(
            id = notifId,
            packageName = pkgName,
            appName = appName,
            title = title,
            text = text,
            timestamp = System.currentTimeMillis(),
            timeFormatted = timeFormatted
        )

        dbRef.child(notifId).setValue(notifData)
    }
}
