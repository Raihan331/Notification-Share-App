package com.notifshare.app

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.google.firebase.database.*

class ReceiverForegroundService : Service() {

    private var notifListener: ChildEventListener? = null
    private var dbRef: DatabaseReference? = null
    private lateinit var prefs: PrefsManager
    private val processedIds = mutableSetOf<String>()

    override fun onCreate() {
        super.onCreate()
        prefs = PrefsManager(this)
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val notification = NotificationCompat.Builder(this, "NotifShareServiceChannel")
            .setContentTitle("NotifShare")
            .setContentText("Receiving notifications in background...")
            .setSmallIcon(R.drawable.app_icon)
            .setOngoing(true)
            .build()

        startForeground(101, notification)
        startListeningFirebase()

        return START_STICKY
    }

    private fun startListeningFirebase() {
        val code = prefs.pairingCode
        if (code.isEmpty() || !prefs.isReceivingActive) return

        dbRef?.removeEventListener(notifListener ?: return)
        dbRef = FirebaseDatabase.getInstance().getReference("sessions").child(code).child("notifications")

        notifListener = object : ChildEventListener {
            override fun onChildAdded(snapshot: DataSnapshot, previousChildName: String?) {
                val item = snapshot.getValue(NotifModel::class.java) ?: return
                if (processedIds.contains(item.id)) return
                processedIds.add(item.id)

                // ব্লক করা অ্যাপ হলে ইগনোর করবে
                if (prefs.isPackageBlocked(item.packageName)) {
                    snapshot.ref.removeValue()
                    return
                }

                // ফোনের ইন্টার্নাল স্টোরেজে প্রতিদিন ১টি .txt ফাইলে সেভ
                StorageHelper.saveNotificationToDailyTxt(
                    this@ReceiverForegroundService,
                    item.appName,
                    item.title,
                    item.text,
                    item.timeFormatted
                )

                // রিসিভার ফোনে সিস্টেম নোটিফিকেশন শো করবে
                showSystemNotification(item)
            }

            override fun onChildChanged(snapshot: DataSnapshot, previousChildName: String?) {}
            override fun onChildRemoved(snapshot: DataSnapshot) {}
            override fun onChildMoved(snapshot: DataSnapshot, previousChildName: String?) {}
            override fun onCancelled(error: DatabaseError) {}
        }

        dbRef?.addChildEventListener(notifListener!!)
    }

    private fun showSystemNotification(item: NotifModel) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val notif = NotificationCompat.Builder(this, "NotifShareIncomingChannel")
            .setContentTitle("${item.appName}: ${item.title}")
            .setContentText(item.text)
            .setSmallIcon(R.drawable.app_icon)
            .setAutoCancel(true)
            .build()

        manager.notify(System.currentTimeMillis().toInt(), notif)
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            val serviceChannel = NotificationChannel(
                "NotifShareServiceChannel",
                "Background Service",
                NotificationManager.IMPORTANCE_LOW
            )
            val incomingChannel = NotificationChannel(
                "NotifShareIncomingChannel",
                "Transferred Notifications",
                NotificationManager.IMPORTANCE_HIGH
            )
            manager.createNotificationChannel(serviceChannel)
            manager.createNotificationChannel(incomingChannel)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (notifListener != null && dbRef != null) {
            dbRef?.removeEventListener(notifListener!!)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
