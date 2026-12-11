package com.peerless.notifshare

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action == Intent.ACTION_BOOT_COMPLETED ||
            action == "android.intent.action.QUICKBOOT_POWERON" ||
            action == "com.htc.intent.action.QUICKBOOT_POWERON"
        ) {
            try {
                val prefs = context.getSharedPreferences("PeerlessPrefs", Context.MODE_PRIVATE)
                val isReceiving = prefs.getBoolean("is_receiving", false)
                val receiveCode = prefs.getString("receive_code", null)

                if (isReceiving && !receiveCode.isNullOrEmpty() && receiveCode.length == 6) {
                    val serviceIntent = Intent(context, NotifReceiverService::class.java).apply {
                        putExtra("SECRET_CODE", receiveCode)
                    }
                    ContextCompat.startForegroundService(context, serviceIntent)
                }
            } catch (t: Throwable) {
                t.printStackTrace()
            }
        }
    }
}
