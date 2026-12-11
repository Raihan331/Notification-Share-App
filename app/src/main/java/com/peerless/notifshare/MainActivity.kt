package com.peerless.notifshare

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.TextUtils
import android.view.View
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
import androidx.core.content.ContextCompat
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
    private lateinit var tvSecretCode: TextView
    private lateinit var etTargetCode: EditText
    private lateinit var tvStatus: TextView
    private lateinit var btnHideApp: Button
    private lateinit var btnOpenSenderApp: Button
    private val client = OkHttpClient()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        Thread.setDefaultUncaughtExceptionHandler { _, throwable ->
            runOnUiThread {
                showErrorDialog("Crash Details", throwable.stackTraceToString())
            }
        }

        setContentView(R.layout.activity_main)

        mainContainer = findViewById(R.id.mainContainer)
        tvSecretCode = findViewById(R.id.tvSecretCode)
        etTargetCode = findViewById(R.id.etTargetCode)
        tvStatus = findViewById(R.id.tvStatus)
        btnHideApp = findViewById(R.id.btnHideApp)
        btnOpenSenderApp = findViewById(R.id.btnOpenSenderApp)

        val btnStartReceive = findViewById<Button>(R.id.btnStartReceive)
        val btnStartShare = findViewById<Button>(R.id.btnStartShare)

        val prefs = getSharedPreferences("PeerlessPrefs", Context.MODE_PRIVATE)
        val savedShareCode = prefs.getString("share_code", "")
        val savedReceiveCode = prefs.getString("receive_code", "")
        val isSharing = prefs.getBoolean("is_sharing", false)
        val isReceiving = prefs.getBoolean("is_receiving", false)

        if (!savedShareCode.isNullOrEmpty()) {
            etTargetCode.setText(savedShareCode)
        }
        if (!savedReceiveCode.isNullOrEmpty()) {
            tvSecretCode.text = "Secret Code: $savedReceiveCode"
        }

        if (isSharing && !savedShareCode.isNullOrEmpty()) {
            tvStatus.text = "Status: Connected & Sharing ($savedShareCode)"
            btnHideApp.isEnabled = true
        } else if (isReceiving && !savedReceiveCode.isNullOrEmpty()) {
            tvStatus.text = "Status: Receiving on Code $savedReceiveCode"
            btnOpenSenderApp.isEnabled = true
        } else {
            btnHideApp.isEnabled = false
            btnOpenSenderApp.isEnabled = false
        }

        btnStartReceive.setOnClickListener {
            try {
                val code = Random.nextInt(100000, 999999).toString()
                tvSecretCode.text = "Secret Code: $code"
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
                btnOpenSenderApp.isEnabled = true
                btnHideApp.isEnabled = false
            } catch (t: Throwable) {
                showErrorDialog("Receive Error", t.message ?: "Unknown error")
            }
        }

        btnOpenSenderApp.setOnClickListener {
            val code = prefs.getString("receive_code", "") ?: ""
            if (code.length != 6) {
                Toast.makeText(this, "আগে Receive Mode চালু করুন", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            sendRemoteOpenCommand(code)
        }

        btnStartShare.setOnClickListener {
            try {
                val targetCode = etTargetCode.text.toString().trim()
                if (targetCode.length != 6) {
                    Toast.makeText(this, "সঠিক ৬-সংখ্যার কোড দিন", Toast.LENGTH_SHORT).show()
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

                tvStatus.text = "Status: Connected & Sharing ($targetCode)"
                btnHideApp.isEnabled = true
                btnOpenSenderApp.isEnabled = false

                sendPairingAck(targetCode)
                Toast.makeText(this, "রিসিভারের সাথে কানেক্ট হয়েছে! এখন অ্যাপ হাইড করতে পারবেন।", Toast.LENGTH_SHORT).show()

                if (!canDrawOverlaysSafe()) {
                    promptOverlayPermission()
                }
            } catch (t: Throwable) {
                showErrorDialog("Share Button Error", t.stackTraceToString())
            }
        }

        btnHideApp.setOnClickListener {
            val connected = prefs.getBoolean("is_sharing", false)
            if (!connected) {
                Toast.makeText(this, "আগে রিসিভারের সাথে কানেক্ট করুন", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            hideLauncherIcon()
        }
    }

    private fun showErrorDialog(title: String, msg: String) {
        if (isFinishing || isDestroyed) return
        AlertDialog.Builder(this)
            .setTitle(title)
            .setMessage(msg.take(800))
            .setPositiveButton("OK", null)
            .show()
    }

    private fun canDrawOverlaysSafe(): Boolean {
        return try {
            Settings.canDrawOverlays(this)
        } catch (t: Throwable) {
            true
        }
    }

    private fun sendPairingAck(code: String) {
        try {
            val topic = "peerless_notif_share_$code"
            val body = "Sender device connected".toRequestBody("text/plain; charset=utf-8".toMediaType())
            val request = Request.Builder()
                .url("https://ntfy.sh/$topic")
                .addHeader("Title", "[System] Paired")
                .post(body)
                .build()
            client.newCall(request).enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {}
                override fun onResponse(call: Call, response: Response) {
                    try { response.close() } catch (_: Throwable) {}
                }
            })
        } catch (_: Throwable) {}
    }

    private fun sendRemoteOpenCommand(code: String) {
        try {
            val cmdTopic = "peerless_cmd_$code"
            val body = "OPEN_SENDER_APP".toRequestBody("text/plain; charset=utf-8".toMediaType())
            val request = Request.Builder()
                .url("https://ntfy.sh/$cmdTopic")
                .post(body)
                .build()

            client.newCall(request).enqueue(object : Callback {
                override fun onFailure(call: Call, e: IOException) {
                    runOnUiThread {
                        Toast.makeText(this@MainActivity, "কমান্ড পাঠানো যায়নি", Toast.LENGTH_SHORT).show()
                    }
                }

                override fun onResponse(call: Call, response: Response) {
                    try { response.close() } catch (_: Throwable) {}
                    runOnUiThread {
                        Toast.makeText(this@MainActivity, "সেন্ডার অ্যাপ ওপেন করার সিগন্যাল পাঠানো হয়েছে!", Toast.LENGTH_SHORT).show()
                    }
                }
            })
        } catch (t: Throwable) {
            Toast.makeText(this, "Error: ${t.message}", Toast.LENGTH_SHORT).show()
        }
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

    private fun promptOverlayPermission() {
        if (isFinishing || isDestroyed) return
        AlertDialog.Builder(this)
            .setTitle("Display Over Other Apps প্রয়োজন")
            .setMessage("রিসিভার থেকে রিমোটলি অ্যাপ ওপেন করার জন্য তালিকা থেকে 'System app' খুঁজে অনুমতি দিন।")
            .setPositiveButton("Settings-এ যান") { _, _ ->
                try {
                    val intent = Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:$packageName")
                    )
                    startActivity(intent)
                } catch (t: Throwable) {
                    try {
                        startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION))
                    } catch (ex: Throwable) {
                        startActivity(Intent(Settings.ACTION_SETTINGS))
                    }
                }
            }
            .setNegativeButton("পরে", null)
            .show()
    }
}
