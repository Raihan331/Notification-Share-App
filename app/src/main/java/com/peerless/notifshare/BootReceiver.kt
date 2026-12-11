package com.peerless.notifshare

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.service.notification.NotificationListenerService
import androidx.core.content.ContextCompat

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED ||
            intent.action == "android.intent.action.QUICKBOOT_POWERON"
        ) {
            val prefs = context.getSharedPreferences("PeerlessPrefs", Context.MODE_PRIVATE)
            val isReceiving = prefs.getBoolean("is_receiving", false)
            val receiveCode = prefs.getString("receive_code", null)
            val isSharing = prefs.getBoolean("is_sharing", false)

            if (isReceiving && !receiveCode.isNullOrEmpty()) {
                val serviceIntent = Intent(context, NotifReceiverService::class.java).apply {
                    putExtra("SECRET_CODE", receiveCode)
                }
                ContextCompat.startForegroundService(context, serviceIntent)
            }

            if (isSharing) {
                val listenerComponent = ComponentName(context, NotifSenderService::class.java)
                NotificationListenerService.requestRebind(listenerComponent)
            }
        }
    }
}
