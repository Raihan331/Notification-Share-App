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
    private lateinit var cardReceivePanel: MaterialCardView
    private lateinit var cardSharePanel: MaterialCardView

    private lateinit var tvSecretCode: TextView
    private lateinit var etTargetCode: EditText
    private lateinit var tvStatus: TextView

    private val client = OkHttpClient()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        mainContainer = findViewById(R.id.mainContainer)
        cardReceivePanel = findViewById(R.id.cardReceivePanel)
        cardSharePanel = findViewById(R.id.cardSharePanel)

        tvSecretCode = findViewById(R.id.tvSecretCode)
        etTargetCode = findViewById(R.id.etTargetCode)
        tvStatus = findViewById(R.id.tvStatus)

        val btnMenuReceive = findViewById<Button>(R.id.btnMenuReceive)
        val btnMenuShare = findViewById<Button>(R.id.btnMenuShare)
        val btnGenerateNewCode = findViewById<Button>(R.id.btnGenerateNewCode)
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
            tvSecretCode.text = "Pairing Code: $savedReceiveCode"
        }

        if (isSharing && !savedShareCode.isNullOrEmpty()) {
            tvStatus.text = "Status: Sharing (Code: $savedShareCode)"
        } else if (isReceiving && !savedReceiveCode.isNullOrEmpty()) {
            tvStatus.text = "Status: Receiving (Code: $savedReceiveCode)"
        }

        btnMenuReceive.setOnClickListener {
            hideKeyboard()
            cardReceivePanel.visibility = View.VISIBLE
            cardSharePanel.visibility = View.GONE

            var code = prefs.getString("receive_code", "") ?: ""
            if (code.length != 6) {
                code = Random.nextInt(100000, 999999).toString()
            }
            startReceiveModeWithCode(code)
        }

        btnMenuShare.setOnClickListener {
            cardReceivePanel.visibility = View.GONE
            cardSharePanel.visibility = View.VISIBLE
        }

        btnGenerateNewCode.setOnClickListener {
            val newCode = Random.nextInt(100000, 999999).toString()
            startReceiveModeWithCode(newCode)
        }

        btnStartShare.setOnClickListener {
            hideKeyboard()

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

            try {
                stopService(Intent(this, NotifReceiverService::class.java))
            } catch (_: Throwable) {}

            tvStatus.text = "Status: Sharing (Code: $targetCode)"

            // কানেক্ট হলে সেন্ডার ফোনে নোটিফিকেশন দেখাবে এবং রিসিভার ফোনেও নোটিফিকেশন পাঠাবে
            showLocalNotification("Connected", "Receiver ($targetCode)-এর সাথে পেয়ার হয়েছে।")
            sendConnectNotificationToReceiver(targetCode)
            Toast.makeText(this, "Paired & Connected!", Toast.LENGTH_SHORT).show()
        }
    }

    private fun startReceiveModeWithCode(code: String) {
        val prefs = getSharedPreferences("PeerlessPrefs", Context.MODE_PRIVATE)
        tvSecretCode.text = "Pairing Code: $code"
        prefs.edit()
            .putBoolean("is_sharing", false)
            .putBoolean("is_receiving", true)
            .putString("receive_code", code)
            .apply()

        val serviceIntent = Intent(this, NotifReceiverService::class.java).apply {
            putExtra("SECRET_CODE", code)
        }
        ContextCompat.startForegroundService(this, serviceIntent)
        tvStatus.text = "Status: Receiving (Code: $code)"
    }

    private fun sendConnectNotificationToReceiver(code: String) {
        val topic = "peerless_notif_share_$code"
        val body = "Sender device paired & connected!".toRequestBody("text/plain; charset=utf-8".toMediaType())
        val request = Request.Builder()
            .url("https://ntfy.sh/$topic")
            .addHeader("Title", "Connected")
            .post(body)
            .build()
        client.newCall(request).enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) {}
            override fun onResponse(call: Call, response: Response) {
                response.close()
            }
        })
    }

    private fun showLocalNotification(title: String, message: String) {
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channelId = "CHANNEL_STATUS"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(channelId, "Connection Alerts", NotificationManager.IMPORTANCE_HIGH)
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
            .setTitle("Security Lock")
            .setSubtitle("অ্যাপে প্রবেশ করতে ফোনের পাসওয়ার্ড বা বায়োমেট্রিক দিন")
            .setAllowedAuthenticators(authenticators)
            .build()

        biometricPrompt.authenticate(promptInfo)
    }

    private fun unlockAppUI() {
        mainContainer.visibility = View.VISIBLE
        checkAllPermissions()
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
