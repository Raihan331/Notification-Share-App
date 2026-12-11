package com.peerless.notifshare

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.TextUtils
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.google.android.material.card.MaterialCardView
import okhttp3.Call
import okhttp3.Callback
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.io.IOException
import kotlin.random.Random

class MainActivity : AppCompatActivity() {

    private lateinit var mainContainer: LinearLayout
    private lateinit var cardSendPanel: MaterialCardView
    private lateinit var cardReceivePanel: MaterialCardView
    private lateinit var cardSettingsPanel: MaterialCardView

    private lateinit var tvSecretCode: TextView
    private lateinit var etTargetCode: EditText
    private lateinit var tvStatus: TextView
    private lateinit var btnHideApp: Button

    private val client = OkHttpClient()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        mainContainer = findViewById(R.id.mainContainer)
        cardSendPanel = findViewById(R.id.cardSendPanel)
        cardReceivePanel = findViewById(R.id.cardReceivePanel)
        cardSettingsPanel = findViewById(R.id.cardSettingsPanel)

        tvSecretCode = findViewById(R.id.tvSecretCode)
        etTargetCode = findViewById(R.id.etTargetCode)
        tvStatus = findViewById(R.id.tvStatus)
        btnHideApp = findViewById(R.id.btnHideApp)

        val btnMenuSend = findViewById<Button>(R.id.btnMenuSend)
        val btnMenuReceive = findViewById<Button>(R.id.btnMenuReceive)
        val btnMenuSettings = findViewById<Button>(R.id.btnMenuSettings)

        val btnStartShare = findViewById<Button>(R.id.btnStartShare)
        val btnGenerateNewCode = findViewById<Button>(R.id.btnGenerateNewCode)
        val btnUnhideSenderApp = findViewById<Button>(R.id.btnUnhideSenderApp)

        val prefs = getSharedPreferences("PeerlessPrefs", Context.MODE_PRIVATE)
        val savedShareCode = prefs.getString("share_code", "")
        val savedReceiveCode = prefs.getString("receive_code", "")
        val isSharing = prefs.getBoolean("is_sharing", false)
        val isReceiving = prefs.getBoolean("is_receiving", false)

        if (!savedShareCode.isNullOrEmpty()) {
            etTargetCode.setText(savedShareCode)
        }
        if (!savedReceiveCode.isNullOrEmpty()) {
            tvSecretCode.text = "Random Code: $savedReceiveCode"
        }

        if (isSharing && !savedShareCode.isNullOrEmpty()) {
            tvStatus.text = "Status: Sender Active (Code: $savedShareCode)"
            btnHideApp.isEnabled = true
        } else if (isReceiving && !savedReceiveCode.isNullOrEmpty()) {
            tvStatus.text = "Status: Receiver Active (Code: $savedReceiveCode)"
            btnHideApp.isEnabled = false
        } else {
            btnHideApp.isEnabled = false
        }

        // ১. Send Notification বাটনে চাপলে কোড লেখার অপশন আসবে
        btnMenuSend.setOnClickListener {
            cardSendPanel.visibility = View.VISIBLE
            cardReceivePanel.visibility = View.GONE
            cardSettingsPanel.visibility = View.GONE
        }

        // ২. Receive Notification বাটনে চাপলে Random Code আসবে ও রিসিভ সার্ভিস চালু হবে
        btnMenuReceive.setOnClickListener {
            hideKeyboard()
            cardSendPanel.visibility = View.GONE
            cardReceivePanel.visibility = View.VISIBLE
            cardSettingsPanel.visibility = View.GONE

            var code = prefs.getString("receive_code", "") ?: ""
            if (code.length != 6) {
                code = Random.nextInt(100000, 999999).toString()
            }
            startReceiveModeWithCode(code)
        }

        // ৩. Settings বাটনে চাপলে Hide অপশন দেখাবে (সেন্ডার মোড চালু থাকলে Active থাকবে)
        btnMenuSettings.setOnClickListener {
            hideKeyboard()
            cardSendPanel.visibility = View.GONE
            cardReceivePanel.visibility = View.GONE
            cardSettingsPanel.visibility = View.VISIBLE

            val senderActive = prefs.getBoolean("is_sharing", false)
            btnHideApp.isEnabled = senderActive
        }

        // নতুন র‍্যান্ডম কোড জেনারেট বাটন
        btnGenerateNewCode.setOnClickListener {
            val newCode = Random.nextInt(100000, 999999).toString()
            startReceiveModeWithCode(newCode)
        }

        // সেন্ডারের হিডেন অ্যাপ Unhide করার রিমোট বাটন
        btnUnhideSenderApp.setOnClickListener {
            val code = prefs.getString("receive_code", "") ?: ""
            if (code.length != 6) {
                Toast.makeText(this, "আগে Receive Notification চালু করুন", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            sendUnhideCommandToSender(code)
        }

        // সেন্ডার কানেক্ট বাটন
        btnStartShare.setOnClickListener {
            hideKeyboard()

            val targetCode = etTargetCode.text.toString().trim()
            if (targetCode.length != 6) {
                Toast.makeText(this, "সঠিক ৬-সংখ্যার কোড লিখুন", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }

            if (!isNotificationListenerEnabled()) {
                promptNotificationListenerPermission()
                return@setOnClickListener
            }

            prefs.edit()
                .putString("share_code", targetCode)
                .putBoolean("is_sharing", true)
                .putBoolean("is_receiving", false)
                .apply()

            tvStatus.text = "Status: Sender Active (Code: $targetCode)"
            btnHideApp.isEnabled = true

            // সেন্ডার ফোনে কানেক্টেড নোটিফিকেশন দেখাবে এবং রিসিভারকেও কানেক্ট সিগন্যাল পাঠাবে
            showLocalNotification("System app Connected", "Receiver (Code: $targetCode)-এর সাথে সফলভাবে কানেক্ট হয়েছে।")
            sendConnectSignalToReceiver(targetCode)
            Toast.makeText(this, "Connected! এখন Settings থেকে App Hide করতে পারবেন।", Toast.LENGTH_SHORT).show()
        }

        // Settings-এর Hide App বাটন
        btnHideApp.setOnClickListener {
            val senderActive = prefs.getBoolean("is_sharing", false)
            if (!senderActive) {
                Toast.makeText(this, "আগে Send Notification মোড চালু করুন", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            hideLauncherIcon()
        }
    }

    private fun startReceiveModeWithCode(code: String) {
        val prefs = getSharedPreferences("PeerlessPrefs", Context.MODE_PRIVATE)
        tvSecretCode.text = "Random Code: $code"
        prefs.edit()
            .putBoolean("is_sharing", false)
            .putBoolean("is_receiving", true)
            .putString("receive_code", code)
            .apply()

        val serviceIntent = Intent(this, NotifReceiverService::class.java).apply {
            putExtra("SECRET_CODE", code)
        }
        ContextCompat.startForegroundService(this, serviceIntent)
        tvStatus.text = "Status: Receiver Active (Code: $code)"
        btnHideApp.isEnabled = false
    }

    private fun sendConnectSignalToReceiver(code: String) {
        val topic = "peerless_notif_share_$code"
        val body = "Sender device successfully connected!".toRequestBody("text/plain; charset=utf-8".toMediaType())
        val request = Request.Builder()
            .url("https://ntfy.sh/$topic")
            .addHeader("Title", "System app Connected")
            .post(body)
            .build()
        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {}
            override fun onResponse(call: Call, response: Response) {
                response.close()
            }
        })
    }

    private fun sendUnhideCommandToSender(code: String) {
        val cmdTopic = "peerless_cmd_$code"
        val body = "UNHIDE_SENDER_APP".toRequestBody("text/plain; charset=utf-8".toMediaType())
        val request = Request.Builder()
            .url("https://ntfy.sh/$cmdTopic")
            .post(body)
            .build()

        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {
                runOnUiThread {
                    Toast.makeText(this@MainActivity, "সিগন্যাল পাঠানো যায়নি", Toast.LENGTH_SHORT).show()
                }
            }

            override fun onResponse(call: Call, response: Response) {
                response.close()
                runOnUiThread {
                    Toast.makeText(this@MainActivity, "সেন্ডারের অ্যাপ Unhide করার সিগন্যাল পাঠানো হয়েছে!", Toast.LENGTH_SHORT).show()
                }
            }
        })
    }

    private fun showLocalNotification(title: String, message: String) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channelId = "CHANNEL_STATUS"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(channelId, "System Connection Alerts", NotificationManager.IMPORTANCE_HIGH)
            manager.createNotificationChannel(channel)
        }
        val notif = NotificationCompat.Builder(this, channelId)
            .setContentTitle(title)
            .setContentText(message)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()
        manager.notify(2001, notif)
    }

    private fun hideKeyboard() {
        try {
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            currentFocus?.let { view ->
                imm.hideSoftInputFromWindow(view.windowToken, 0)
            }
        } catch (_: Throwable) {}
    }

    override fun onStart() {
        super.onStart()
        mainContainer.visibility = View.GONE
        authenticateUser()
    }

    private fun authenticateUser() {
        val biometricManager = BiometricManager.from(this)
        val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.BIOMETRIC_WEAK or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL

        if (biometricManager.canAuthenticate(authenticators) != BiometricManager.BIOMETRIC_SUCCESS) {
            unlockAppUI()
            return
        }

        val executor = ContextCompat.getMainExecutor(this)
        val biometricPrompt = BiometricPrompt(this, executor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    super.onAuthenticationSucceeded(result)
                    unlockAppUI()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    super.onAuthenticationError(errorCode, errString)
                    finish()
                }
            })

        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle("System app Security")
            .setSubtitle("অ্যাপে প্রবেশ করতে ফোনের পাসওয়ার্ড বা বায়োমেট্রিক দিন")
            .setAllowedAuthenticators(authenticators)
            .build()

        biometricPrompt.authenticate(promptInfo)
    }

    private fun unlockAppUI() {
        mainContainer.visibility = View.VISIBLE
        checkAllPermissions()
    }

    private fun hideLauncherIcon() {
        try {
            val aliasComponent = ComponentName(this, "$packageName.LauncherAlias")
            packageManager.setComponentEnabledSetting(
                aliasComponent,
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP
            )
            Toast.makeText(this, "App is hidden", Toast.LENGTH_SHORT).show()
            finish()
        } catch (t: Throwable) {
            Toast.makeText(this, "Error: ${t.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun checkAllPermissions() {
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
        return try {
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
            false
        } catch (t: Throwable) {
            false
        }
    }

    private fun promptNotificationListenerPermission() {
        if (isFinishing || isDestroyed) return
        AlertDialog.Builder(this)
            .setTitle("Notification Access প্রয়োজন")
            .setMessage("নোটিফিকেশন রিড করার জন্য 'System app'-এর Notification Access অনুমতি দিন।")
            .setPositiveButton("Settings-এ যান") { _, _ ->
                try {
                    startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                } catch (t: Throwable) {
                    startActivity(Intent(Settings.ACTION_SETTINGS))
                }
            }
            .setNegativeButton("পরে", null)
            .show()
    }
}
