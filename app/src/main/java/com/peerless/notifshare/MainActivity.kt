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
import android.view.Gravity
import android.view.View
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import org.json.JSONArray
import org.json.JSONObject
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
            loadSavedNotifications()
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
        val btnClearAll: Button = findViewById(R.id.btnClearAll)
        val btnManageBlocked: Button = findViewById(R.id.btnManageBlocked)

        checkAndRequestPermissions()

        val prefs = getSharedPreferences("notif_share", MODE_PRIVATE)

        // Share মোড
        btnModeShare.setOnClickListener {
            layoutShare.visibility = View.VISIBLE
            layoutReceive.visibility = View.GONE
            if (!isNotificationListenerEnabled()) {
                showListenerPermissionDialog()
            }
        }

        // Receive মোড
        btnModeReceive.setOnClickListener {
            layoutShare.visibility = View.GONE
            layoutReceive.visibility = View.VISIBLE
            prefs.edit().putBoolean("is_sharing", false).apply()

            var code = prefs.getString("receive_code", null)
            if (code == null) {
                code = generateSecretCode()
                prefs.edit().putString("receive_code", code).apply()
            }
            tvGeneratedCode.text = code
            startReceivingService(code)
            loadSavedNotifications()
        }

        // নতুন কোড জেনারেট
        btnNewCode.setOnClickListener {
            val newCode = generateSecretCode()
            prefs.edit().putString("receive_code", newCode).apply()
            tvGeneratedCode.text = newCode
            startReceivingService(newCode)
            Toast.makeText(this, "নতুন কোড তৈরি হয়েছে: $newCode", Toast.LENGTH_SHORT).show()
        }

        // নির্দিষ্ট অ্যাপ ব্লক করার ডায়ালগ
        btnManageBlocked.setOnClickListener {
            showBlockedAppsDialog()
        }

        // সব নোটিফিকেশন একসাথে ক্লিয়ার করা
        btnClearAll.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("সব ক্লিয়ার করবেন?")
                .setMessage("রিসিভ হওয়া সব নোটিফিকেশন একসাথে মুছে ফেলতে চান?")
                .setPositiveButton("হ্যাঁ, মুছুন") { _, _ ->
                    prefs.edit().putString("saved_notifs", "[]").apply()
                    loadSavedNotifications()
                    Toast.makeText(this, "সব নোটিফিকেশন ক্লিয়ার করা হয়েছে!", Toast.LENGTH_SHORT).show()
                }
                .setNegativeButton("না", null)
                .show()
        }

        // Share শুরু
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
            Toast.makeText(this, "কানেক্ট হয়েছে!", Toast.LENGTH_SHORT).show()
        }

        // Share বন্ধ
        btnStopShare.setOnClickListener {
            prefs.edit().putBoolean("is_sharing", false).apply()
            btnStartShare.visibility = View.VISIBLE
            btnStopShare.visibility = View.GONE
            tvStatus.text = "স্ট্যাটাস: 🔴 শেয়ারিং বন্ধ আছে"
        }

        // Receive বন্ধ
        btnStopReceive.setOnClickListener {
            stopService(Intent(this, NotifReceiverService::class.java))
            tvStatus.text = "স্ট্যাটাস: 🔴 রিসিভিং বন্ধ করা হয়েছে"
            Toast.makeText(this, "রিসিভিং বন্ধ হয়েছে", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showBlockedAppsDialog() {
        val prefs = getSharedPreferences("notif_share", MODE_PRIVATE)
        val blockedSet = prefs.getStringSet("blocked_apps", emptySet())?.toMutableSet() ?: mutableSetOf()

        val layout = LinearLayout(this)
        layout.orientation = LinearLayout.VERTICAL
        layout.setPadding(45, 30, 45, 20)

        val infoText = TextView(this)
        infoText.text = "যেই অ্যাপের নোটিফিকেশন বন্ধ করতে চান তার নাম লিখুন (যেমন: WhatsApp, YouTube, Chrome):"
        infoText.textSize = 13f
        layout.addView(infoText)

        val input = EditText(this)
        input.hint = "অ্যাপের নাম লিখুন..."
        layout.addView(input)

        val currentText = TextView(this)
        currentText.text = if (blockedSet.isEmpty()) "\nবর্তমানে কোনো অ্যাপ ব্লক করা নেই।"
                           else "\nব্লক করা অ্যাপসমূহ (ট্যাপ করলে আনব্লক হবে):\n• " + blockedSet.joinToString("\n• ")
        currentText.setTextColor(Color.parseColor("#B71C1C"))
        currentText.textSize = 14f
        layout.addView(currentText)

        val builder = AlertDialog.Builder(this)
            .setTitle("🚫 অ্যাপ ফিল্টার / ব্লক লিস্ট")
            .setView(layout)
            .setPositiveButton("ব্লক করুন") { _, _ ->
                val appName = input.text.toString().trim()
                if (appName.isNotEmpty()) {
                    blockedSet.add(appName)
                    prefs.edit().putStringSet("blocked_apps", blockedSet).apply()
                    Toast.makeText(this, "'$appName' ব্লক লিস্টে যোগ হয়েছে", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("বন্ধ করুন", null)

        if (blockedSet.isNotEmpty()) {
            builder.setNeutralButton("সব আনব্লক") { _, _ ->
                prefs.edit().putStringSet("blocked_apps", emptySet()).apply()
                Toast.makeText(this, "সব অ্যাপ আনব্লক করা হয়েছে", Toast.LENGTH_SHORT).show()
            }
        }
        builder.show()
    }

    private fun loadSavedNotifications() {
        receivedListLayout.removeAllViews()
        val prefs = getSharedPreferences("notif_share", MODE_PRIVATE)
        val arr = JSONArray(prefs.getString("saved_notifs", "[]") ?: "[]")

        if (arr.length() == 0) {
            val emptyTv = TextView(this)
            emptyTv.text = "এখনো কোনো নোটিফিকেশন জমা নেই।"
            emptyTv.setTextColor(Color.GRAY)
            receivedListLayout.addView(emptyTv)
            return
        }

        // নতুন নোটিফিকেশন সবার উপরে দেখানোর জন্য উল্টো লুপ
        for (i in arr.length() - 1 downTo 0) {
            val obj = arr.getJSONObject(i)
            val app = obj.optString("app", "App")
            val title = obj.optString("title", "")
            val text = obj.optString("text", "")
            val time = obj.optString("time", "")

            val card = LinearLayout(this)
            card.orientation = LinearLayout.VERTICAL
            card.setPadding(24, 20, 24, 16)
            card.setBackgroundColor(Color.parseColor("#E8F5E9"))
            val params = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            params.setMargins(0, 0, 0, 14)
            card.layoutParams = params

            val tv = TextView(this)
            tv.text = "📱 $app  ($time)\n📌 $title\n💬 $text"
            tv.setTextColor(Color.BLACK)
            tv.textSize = 14f
            card.addView(tv)

            // নিচে ডানদিকে Delete বাটন ও এই অ্যাপটি ব্লক করার বাটন
            val actionRow = LinearLayout(this)
            actionRow.orientation = LinearLayout.HORIZONTAL
            actionRow.gravity = Gravity.END
            val rowParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            rowParams.setMargins(0, 10, 0, 0)
            actionRow.layoutParams = rowParams

            // সরাসরি এই অ্যাপটি ব্লক করার শর্টকাট বাটন
            val btnBlockThis = Button(this)
            btnBlockThis.text = "🚫 Block App"
            btnBlockThis.textSize = 11f
            btnBlockThis.setBackgroundColor(Color.parseColor("#EF6C00"))
            btnBlockThis.setTextColor(Color.WHITE)
            val bParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, 85)
            bParams.setMargins(0, 0, 12, 0)
            btnBlockThis.layoutParams = bParams
            btnBlockThis.setOnClickListener {
                val blockedSet = prefs.getStringSet("blocked_apps", emptySet())?.toMutableSet() ?: mutableSetOf()
                blockedSet.add(app)
                prefs.edit().putStringSet("blocked_apps", blockedSet).apply()
                Toast.makeText(this, "'$app' ব্লক করা হয়েছে! আর নোটিফিকেশন আসবে না।", Toast.LENGTH_SHORT).show()
            }

            // সিঙ্গেল ডিলিট বাটন
            val btnDel = Button(this)
            btnDel.text = "🗑️ Delete"
            btnDel.textSize = 11f
            btnDel.setBackgroundColor(Color.parseColor("#D32F2F"))
            btnDel.setTextColor(Color.WHITE)
            val dParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, 85)
            btnDel.layoutParams = dParams
            btnDel.setOnClickListener {
                deleteSingleNotification(i)
            }

            actionRow.addView(btnBlockThis)
            actionRow.addView(btnDel)
            card.addView(actionRow)
            receivedListLayout.addView(card)
        }
    }

    private fun deleteSingleNotification(index: Int) {
        val prefs = getSharedPreferences("notif_share", MODE_PRIVATE)
        val arr = JSONArray(prefs.getString("saved_notifs", "[]") ?: "[]")
        val newArr = JSONArray()
        for (i in 0 until arr.length()) {
            if (i != index) {
                newArr.put(arr.getJSONObject(i))
            }
        }
        prefs.edit().putString("saved_notifs", newArr.toString()).apply()
        loadSavedNotifications()
        Toast.makeText(this, "ডিলিট করা হয়েছে", Toast.LENGTH_SHORT).show()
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
        loadSavedNotifications()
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
