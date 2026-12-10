package com.peerless.notifshare

import android.Manifest
import android.app.AlertDialog
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.TextUtils
import android.view.View
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import kotlin.random.Random

class MainActivity : AppCompatActivity() {

    private lateinit var layoutShare: LinearLayout
    private lateinit var layoutReceive: LinearLayout
    private lateinit var etSecretCode: EditText
    private lateinit var tvGeneratedCode: TextView
    private lateinit var tvStatus: TextView
    private lateinit var receivedListLayout: LinearLayout
    private lateinit var btnStartShare: Button
    private lateinit var btnStopShare: Button

    private val notifUpdateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val appName = intent?.getStringExtra("app") ?: "Notification"
            val title = intent?.getStringExtra("title") ?: ""
            val text = intent?.getStringExtra("text") ?: ""
            addNotificationCard(appName, title, text)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        layoutShare = findViewById(R.id.layoutShare)
        layoutReceive = findViewById(R.id.layoutReceive)
        etSecretCode = findViewById(R.id.etSecretCode)
        tvGeneratedCode = findViewById(R.id.tvGeneratedCode)
        tvStatus = findViewById(R.id.tvStatus)
        receivedListLayout = findViewById(R.id.receivedListLayout)
        btnStartShare = findViewById(R.id.btnStartShare)
        btnStopShare = findViewById(R.id.btnStopShare)

        val btnModeShare: Button = findViewById(R.id.btnModeShare)
        val btnModeReceive: Button = findViewById(R.id.btnModeReceive)
        val btnNewCode: Button = findViewById(R.id.btnNewCode)
        val btnStopReceive: Button = findViewById(R.id.btnStopReceive)

        // শুরুতেই পারমিশন পপ-আপ দেখানো
        checkAndRequestPermissions()

        val prefs = getSharedPreferences("notif_share", MODE_PRIVATE)

        // Share মোডে যাওয়া
        btnModeShare.setOnClickListener {
            layoutShare.visibility = View.VISIBLE
            layoutReceive.visibility = View.GONE
            if (!isNotificationListenerEnabled()) {
                showListenerPermissionDialog()
            }
        }

        // Receive মোডে চাপ দিলেই গোপন কোড জেনারেট হবে এবং রিসিভিং শুরু হবে
        btnModeReceive.setOnClickListener {
            layoutShare.visibility = View.GONE
            layoutReceive.visibility = View.VISIBLE

            // শেয়ারিং চালু থাকলে বন্ধ করা
            prefs.edit().putBoolean("is_sharing", false).apply()

            var code = prefs.getString("receive_code", null)
            if (code == null) {
                code = generateSecretCode()
                prefs.edit().putString("receive_code", code).apply()
            }
            tvGeneratedCode.text = code
            startReceivingService(code)
        }

        // নতুন কোড জেনারেট বাটন
        btnNewCode.setOnClickListener {
            val newCode = generateSecretCode()
            prefs.edit().putString("receive_code", newCode).apply()
            tvGeneratedCode.text = newCode
            startReceivingService(newCode)
            Toast.makeText(this, "নতুন কোড তৈরি হয়েছে: $newCode", Toast.LENGTH_SHORT).show()
        }

        // Share শুরু করা
        btnStartShare.setOnClickListener {
            if (!isNotificationListenerEnabled()) {
                showListenerPermissionDialog()
                return@setOnClickListener
            }
            val code = etSecretCode.text.toString().trim()
            if (code.length < 4) {
                Toast.makeText(this, "সঠিক গোপন কোডটি লিখুন", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            prefs.edit()
                .putString("share_code", code)
                .putBoolean("is_sharing", true)
                .apply()

            btnStartShare.visibility = View.GONE
            btnStopShare.visibility = View.VISIBLE
            tvStatus.text = "স্ট্যাটাস: 🟢 কোড [$code]-এ নোটিফিকেশন শেয়ার হচ্ছে..."
            Toast.makeText(this, "কানেক্ট হয়েছে! এখন নোটিফিকেশন শেয়ার হবে।", Toast.LENGTH_SHORT).show()
        }

        // Share বন্ধ করা
        btnStopShare.setOnClickListener {
            prefs.edit().putBoolean("is_sharing", false).apply()
            btnStartShare.visibility = View.VISIBLE
            btnStopShare.visibility = View.GONE
            tvStatus.text = "স্ট্যাটাস: 🔴 শেয়ারিং বন্ধ আছে"
        }

        // Receive বন্ধ করা
        btnStopReceive.setOnClickListener {
            stopService(Intent(this, NotifReceiverService::class.java))
            tvStatus.text = "স্ট্যাটাস: 🔴 রিসিভিং বন্ধ করা হয়েছে"
            Toast.makeText(this, "রিসিভিং বন্ধ হয়েছে", Toast.LENGTH_SHORT).show()
        }
    }

    private fun generateSecretCode(): String {
        return Random.nextInt(100000, 999999).toString()
    }

    private fun startReceivingService(code: String) {
        val intent = Intent(this, NotifReceiverService::class.java)
        intent.putExtra("code", code)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent)
        } else {
            startService(intent)
        }
        tvStatus.text = "স্ট্যাটাস: 🟢 কোড [$code] দিয়ে নোটিফিকেশন রিসিভ হচ্ছে..."
    }

    private fun addNotificationCard(app: String, title: String, text: String) {
        val card = LinearLayout(this)
        card.orientation = LinearLayout.VERTICAL
        card.setPadding(24, 20, 24, 20)
        card.setBackgroundColor(Color.parseColor("#E8F5E9"))
        val params = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        params.setMargins(0, 0, 0, 14)
        card.layoutParams = params

        val tv = TextView(this)
        tv.text = "📱 $app\n📌 $title\n💬 $text"
        tv.setTextColor(Color.BLACK)
        tv.textSize = 14f
        card.addView(tv)

        receivedListLayout.addView(card, 0)
    }

    // শুরুতেই পারমিশন পপ-আপ দেখানোর ফাংশন
    private fun checkAndRequestPermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 101)
            }
        }
        if (!isNotificationListenerEnabled()) {
            showListenerPermissionDialog()
        }
    }

    private fun showListenerPermissionDialog() {
        AlertDialog.Builder(this)
            .setTitle("পারমিশন প্রয়োজন")
            .setMessage("নোটিফিকেশন শেয়ার করার জন্য 'Peerless Notif Share' অ্যাপটির Notification Access পারমিশন অন করে দিন।")
            .setCancelable(false)
            .setPositiveButton("Allow করুন") { _, _ ->
                startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            }
            .setNegativeButton("পরে", null)
            .show()
    }

    private fun isNotificationListenerEnabled(): Boolean {
        val pkgName = packageName
        val flat = Settings.Secure.getString(contentResolver, "enabled_notification_listeners")
        if (!TextUtils.isEmpty(flat)) {
            val names = flat.split(":")
            for (name in names) {
                val cn = ComponentName.unflattenFromString(name)
                if (cn != null && TextUtils.equals(pkgName, cn.packageName)) {
                    return true
                }
            }
        }
        return false
    }

    override fun onResume() {
        super.onResume()
        val filter = IntentFilter("com.peerless.notifshare.NEW_NOTIF")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(notifUpdateReceiver, filter, RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(notifUpdateReceiver, filter)
        }
    }

    override fun onPause() {
        super.onPause()
        unregisterReceiver(notifUpdateReceiver)
    }
}
