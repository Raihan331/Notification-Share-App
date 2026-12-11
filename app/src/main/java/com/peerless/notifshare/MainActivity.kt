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
import kotlin.random.Random

class MainActivity : AppCompatActivity() {

    private lateinit var mainContainer: LinearLayout
    private lateinit var tvSecretCode: TextView
    private lateinit var etTargetCode: EditText
    private lateinit var tvStatus: TextView
    private var isAuthenticated = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        mainContainer = findViewById(R.id.mainContainer)
        tvSecretCode = findViewById(R.id.tvSecretCode)
        etTargetCode = findViewById(R.id.etTargetCode)
        tvStatus = findViewById(R.id.tvStatus)

        val btnStartReceive = findViewById<Button>(R.id.btnStartReceive)
        val btnStartShare = findViewById<Button>(R.id.btnStartShare)
        val btnHideApp = findViewById<Button>(R.id.btnHideApp)

        val prefs = getSharedPreferences("PeerlessPrefs", Context.MODE_PRIVATE)
        val savedShareCode = prefs.getString("share_code", "")
        val savedReceiveCode = prefs.getString("receive_code", "")
        val isSharing = prefs.getBoolean("is_sharing", false)

        if (!savedShareCode.isNullOrEmpty()) {
            etTargetCode.setText(savedShareCode)
        }
        if (!savedReceiveCode.isNullOrEmpty()) {
            tvSecretCode.text = "Secret Code: $savedReceiveCode"
        }
        if (isSharing) {
            tvStatus.text = "Status: Sharing to Code $savedShareCode"
        }

        btnStartReceive.setOnClickListener {
            val code = Random.nextInt(100000, 999999).toString()
            tvSecretCode.text = "Secret Code: $code"
            prefs.edit()
                .putBoolean("is_sharing", false)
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
                .apply()

            stopService(Intent(this, NotifReceiverService::class.java))
            tvStatus.text = "Status: Sharing active (Code: $targetCode)"
            Toast.makeText(this, "নোটিফিকেশন শেয়ারিং চালু হয়েছে!", Toast.LENGTH_SHORT).show()

            // শেয়ারিং শুরু হওয়ার পর অটোমেটিক আইকন হাইড করে দেবে
            hideLauncherIcon()
        }

        btnHideApp.setOnClickListener {
            hideLauncherIcon()
        }
    }

    override fun onStart() {
        super.onStart()
        // প্রতিবার অ্যাপে ঢুকলে পাসওয়ার্ড/বায়োমেট্রিক লক চাইবে
        mainContainer.visibility = View.GONE
        isAuthenticated = false
        authenticateUser()
    }

    private fun authenticateUser() {
        val biometricManager = BiometricManager.from(this)
        val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.BIOMETRIC_WEAK or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL

        if (biometricManager.canAuthenticate(authenticators) != BiometricManager.BIOMETRIC_SUCCESS) {
            // ফোনে কোনো লক সেট করা না থাকলে সরাসরি প্রবেশ করতে দেবে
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
                    Toast.makeText(applicationContext, "Authentication Required", Toast.LENGTH_SHORT).show()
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
        isAuthenticated = true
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
            Toast.makeText(this, "অ্যাপ আইকন হাইড করা হয়েছে! ওপেন করতে *#*#7337#*#* ডায়াল করুন।", Toast.LENGTH_LONG).show()
            finish()
        } catch (e: Exception) {
            Toast.makeText(this, "Hide Error: ${e.message}", Toast.LENGTH_SHORT).show()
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
            .setMessage("নোটিফিকেশন রিড করার জন্য 'System app'-এর Notification Access অনুমতি দিন।")
            .setPositiveButton("Settings-এ যান") { _, _ ->
                startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            }
            .setNegativeButton("পরে", null)
            .show()
    }
}
