package com.peerless.notifshare

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.TextUtils
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import kotlin.random.Random

class MainActivity : AppCompatActivity() {

    private lateinit var tvSecretCode: TextView
    private lateinit var etTargetCode: EditText
    private lateinit var tvStatus: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        tvSecretCode = findViewById(R.id.tvSecretCode)
        etTargetCode = findViewById(R.id.etTargetCode)
        tvStatus = findViewById(R.id.tvStatus)

        val btnStartReceive = findViewById<Button>(R.id.btnStartReceive)
        val btnStartShare = findViewById<Button>(R.id.btnStartShare)

        checkPermissions()

        val prefs = getSharedPreferences("PeerlessPrefs", Context.MODE_PRIVATE)
        val savedShareCode = prefs.getString("share_code", "")
        val savedReceiveCode = prefs.getString("receive_code", "")
        val isSharing = prefs.getBoolean("is_sharing", false)
        val isReceiving = prefs.getBoolean("is_receiving", false)

        if (!savedShareCode.isNullOrEmpty()) {
            etTargetCode.setText(savedShareCode)
        }
        if (!savedReceiveCode.isNullOrEmpty()) {
            tvSecretCode.text = "Connection Code: $savedReceiveCode"
        }

        if (isSharing && !savedShareCode.isNullOrEmpty()) {
            tvStatus.text = "Status: Sharing to Code $savedShareCode"
        } else if (isReceiving && !savedReceiveCode.isNullOrEmpty()) {
            tvStatus.text = "Status: Receiving on Code $savedReceiveCode"
        }

        btnStartReceive.setOnClickListener {
            val code = Random.nextInt(100000, 999999).toString()
            tvSecretCode.text = "Connection Code: $code"

            prefs.edit()
                .putBoolean("is_sharing", false)
                .putBoolean("is_receiving", true)
                .putString("receive_code", code)
                .apply()

            val serviceIntent = Intent(this, NotifReceiverService::class.java).apply {
                putExtra("SECRET_CODE", code)
            }
            ContextCompat.startForegroundService(this, serviceIntent)
            tvStatus.text = "Status: Receiving on Code $code"
        }

        btnStartShare.setOnClickListener {
            if (!isNotificationListenerEnabled()) {
                promptNotificationListenerPermission()
                return@setOnClickListener
            }

            val targetCode = etTargetCode.text.toString().trim()
            if (targetCode.length != 6) {
                Toast.makeText(this, "সঠিক ৬-সংখ্যার কোড দিন", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            prefs.edit()
                .putString("share_code", targetCode)
                .putBoolean("is_sharing", true)
                .putBoolean("is_receiving", false)
                .apply()

            stopService(Intent(this, NotifReceiverService::class.java))
            tvStatus.text = "Status: Sharing to Code $targetCode"
            Toast.makeText(this, "Sharing চালু হয়েছে!", Toast.LENGTH_SHORT).show()
        }
    }

    private fun checkPermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED
            ) {
                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                    101
                )
            }
        }
        if (!isNotificationListenerEnabled()) {
            promptNotificationListenerPermission()
        }
    }

    private fun isNotificationListenerEnabled(): Boolean {
        val pkgName = packageName
        val flat = Settings.Secure.getString(contentResolver, "enabled_notification_listeners")
        if (!TextUtils.isEmpty(flat)) {
            val names = flat.split(":").toTypedArray()
            for (name in names) {
                val cn = ComponentName.unflattenFromString(name)
                if (cn != null && TextUtils.equals(pkgName, cn.packageName)) {
                    return true
                }
            }
        }
        return false
    }

    private fun promptNotificationListenerPermission() {
        AlertDialog.Builder(this)
            .setTitle("Notification Access প্রয়োজন")
            .setMessage("নোটিফিকেশন শেয়ার করার জন্য 'PEERLESS Notif Share'-এর Notification Access অনুমতি দিন।")
            .setPositiveButton("Settings-এ যান") { _, _ ->
                startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            }
            .setNegativeButton("পরে", null)
            .show()
    }
}
