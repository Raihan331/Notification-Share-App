package com.notifshare.app

import android.app.KeyguardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.TextUtils
import android.view.View
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.firebase.database.*
import kotlin.random.Random

class MainActivity : AppCompatActivity() {

    private lateinit var prefs: PrefsManager
    private lateinit var mainRootLayout: LinearLayout
    private lateinit var btnSendMode: Button
    private lateinit var btnReceiveMode: Button
    private lateinit var btnUnpair: Button

    // Receive Views
    private lateinit var layoutReceiveSection: LinearLayout
    private lateinit var tvGeneratedCode: TextView
    private lateinit var btnNewCode: Button
    private lateinit var btnToggleReceiving: Button

    // Send Views
    private lateinit var layoutSendSection: LinearLayout
    private lateinit var etPairingCode: EditText
    private lateinit var btnConnect: Button
    private lateinit var btnToggleSending: Button

    // History Views
    private lateinit var btnClearHistory: Button
    private lateinit var rvNotifications: RecyclerView
    private lateinit var adapter: NotifAdapter
    private val notifList = mutableListOf<NotifModel>()

    private var sessionRef: DatabaseReference? = null
    private var pairingListener: ValueEventListener? = null
    private var historyListener: ValueEventListener? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        prefs = PrefsManager(this)
        initViews()
        authenticateDeviceLock()
    }

    private fun initViews() {
        mainRootLayout = findViewById(R.id.mainRootLayout)
        btnSendMode = findViewById(R.id.btnSendMode)
        btnReceiveMode = findViewById(R.id.btnReceiveMode)
        btnUnpair = findViewById(R.id.btnUnpair)

        layoutReceiveSection = findViewById(R.id.layoutReceiveSection)
        tvGeneratedCode = findViewById(R.id.tvGeneratedCode)
        btnNewCode = findViewById(R.id.btnNewCode)
        btnToggleReceiving = findViewById(R.id.btnToggleReceiving)

        layoutSendSection = findViewById(R.id.layoutSendSection)
        etPairingCode = findViewById(R.id.etPairingCode)
        btnConnect = findViewById(R.id.btnConnect)
        btnToggleSending = findViewById(R.id.btnToggleSending)

        btnClearHistory = findViewById(R.id.btnClearHistory)
        rvNotifications = findViewById(R.id.rvNotifications)

        adapter = NotifAdapter(notifList) { pkgName, appName ->
            prefs.blockPackage(pkgName)
            Toast.makeText(this, "$appName blocked", Toast.LENGTH_SHORT).show()
            loadHistoryFromFirebase()
        }
        rvNotifications.layoutManager = LinearLayoutManager(this)
        rvNotifications.adapter = adapter

        setupListeners()
    }

    private fun authenticateDeviceLock() {
        val keyguardManager = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        if (!keyguardManager.isDeviceSecure) {
            onAuthSuccess()
            return
        }

        val executor = ContextCompat.getMainExecutor(this)
        val biometricPrompt = BiometricPrompt(this, executor, object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                super.onAuthenticationSucceeded(result)
                onAuthSuccess()
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                super.onAuthenticationError(errorCode, errString)
                finish()
            }
        })

        val promptInfo = BiometricPrompt.PromptInfo.Builder()
            .setTitle("NotifShare Lock")
            .setSubtitle("Unlock to access NotifShare")
            .setAllowedAuthenticators(
                BiometricManager.Authenticators.BIOMETRIC_STRONG or
                BiometricManager.Authenticators.BIOMETRIC_WEAK or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
            )
            .build()

        biometricPrompt.authenticate(promptInfo)
    }

    private fun onAuthSuccess() {
        mainRootLayout.visibility = View.VISIBLE
        checkNotificationPermission()
        restoreSavedState()
    }

    private fun checkNotificationPermission() {
        if (!isNotificationServiceEnabled()) {
            Toast.makeText(this, "Please enable Notification Access for NotifShare", Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 100)
        }
    }

    private fun isNotificationServiceEnabled(): Boolean {
        val flat = Settings.Secure.getString(contentResolver, "enabled_notification_listeners")
        if (!TextUtils.isEmpty(flat)) {
            val names = flat.split(":")
            for (name in names) {
                val cn = ComponentName.unflattenFromString(name)
                if (cn != null && TextUtils.equals(packageName, cn.packageName)) {
                    return true
                }
            }
        }
        return false
    }

    private fun restoreSavedState() {
        updateUIState()
        if (prefs.isPaired && prefs.pairingCode.isNotEmpty()) {
            listenForRemoteUnpair(prefs.pairingCode)
            if (prefs.role == "RECEIVER") {
                loadHistoryFromFirebase()
                if (prefs.isReceivingActive) {
                    startReceiverService()
                }
            }
        }
    }

    private fun setupListeners() {
        // 1. Send Mode Button
        btnSendMode.setOnClickListener {
            if (prefs.isPaired) return@setOnClickListener
            prefs.role = "SENDER"
            layoutSendSection.visibility = View.VISIBLE
            layoutReceiveSection.visibility = View.GONE
        }

        // 2. Receive Mode Button
        btnReceiveMode.setOnClickListener {
            if (prefs.isPaired) return@setOnClickListener
            prefs.role = "RECEIVER"
            layoutReceiveSection.visibility = View.VISIBLE
            layoutSendSection.visibility = View.GONE
            if (prefs.pairingCode.isEmpty()) {
                generateNewCode()
            } else {
                tvGeneratedCode.text = prefs.pairingCode
                listenForPairingOnReceiver(prefs.pairingCode)
            }
        }

        // 3. Unpair Button
        btnUnpair.setOnClickListener {
            val code = prefs.pairingCode
            if (code.isNotEmpty()) {
                FirebaseDatabase.getInstance().getReference("sessions").child(code).child("paired").setValue(false)
            }
            performLocalUnpair()
        }

        // Receive: New Code Button
        btnNewCode.setOnClickListener {
            if (!prefs.isPaired) {
                generateNewCode()
            }
        }

        // Receive: Start / Stop Receiving Button
        btnToggleReceiving.setOnClickListener {
            if (!prefs.isPaired) {
                Toast.makeText(this, "Pair with a Sender first", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            if (prefs.isReceivingActive) {
                prefs.isReceivingActive = false
                stopService(Intent(this, ReceiverForegroundService::class.java))
            } else {
                prefs.isReceivingActive = true
                startReceiverService()
            }
            updateUIState()
        }

        // Send: Connect Button
        btnConnect.setOnClickListener {
            val inputCode = etPairingCode.text.toString().trim()
            if (inputCode.length != 6) {
                Toast.makeText(this, "Failed: Enter 6-digit code", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            connectToReceiver(inputCode)
        }

        // Send: Start / Stop Sending Button
        btnToggleSending.setOnClickListener {
            if (!prefs.isPaired) return@setOnClickListener
            if (!isNotificationServiceEnabled()) {
                checkNotificationPermission()
                return@setOnClickListener
            }
            prefs.isSendingActive = !prefs.isSendingActive
            updateUIState()
        }

        // Clear History Button
        btnClearHistory.setOnClickListener {
            val code = prefs.pairingCode
            if (code.isNotEmpty()) {
                FirebaseDatabase.getInstance().getReference("sessions").child(code).child("notifications").removeValue()
            }
            notifList.clear()
            adapter.notifyDataSetChanged()
            Toast.makeText(this, "History cleared", Toast.LENGTH_SHORT).show()
        }
    }

    private fun generateNewCode() {
        val oldCode = prefs.pairingCode
        if (oldCode.isNotEmpty()) {
            FirebaseDatabase.getInstance().getReference("sessions").child(oldCode).removeValue()
        }

        val newCode = Random.nextInt(100000, 999999).toString()
        prefs.pairingCode = newCode
        tvGeneratedCode.text = newCode

        val ref = FirebaseDatabase.getInstance().getReference("sessions").child(newCode)
        ref.setValue(mapOf("active" to true, "paired" to false))
        listenForPairingOnReceiver(newCode)
    }

    private fun listenForPairingOnReceiver(code: String) {
        sessionRef?.removeEventListener(pairingListener ?: return)
        sessionRef = FirebaseDatabase.getInstance().getReference("sessions").child(code).child("paired")

        pairingListener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val paired = snapshot.getValue(Boolean::class.java) ?: false
                if (paired && !prefs.isPaired) {
                    prefs.isPaired = true
                    Toast.makeText(this@MainActivity, "Success", Toast.LENGTH_SHORT).show()
                    updateUIState()
                    loadHistoryFromFirebase()
                } else if (!paired && prefs.isPaired) {
                    performLocalUnpair()
                }
            }
            override fun onCancelled(error: DatabaseError) {}
        }
        sessionRef?.addValueEventListener(pairingListener!!)
    }

    private fun connectToReceiver(code: String) {
        val ref = FirebaseDatabase.getInstance().getReference("sessions").child(code)
        ref.addListenerForSingleValueEvent(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                if (snapshot.exists() && snapshot.child("active").getValue(Boolean::class.java) == true) {
                    ref.child("paired").setValue(true).addOnSuccessListener {
                        prefs.role = "SENDER"
                        prefs.pairingCode = code
                        prefs.isPaired = true
                        Toast.makeText(this@MainActivity, "Success", Toast.LENGTH_SHORT).show()
                        updateUIState()
                        listenForRemoteUnpair(code)
                    }
                } else {
                    Toast.makeText(this@MainActivity, "Failed", Toast.LENGTH_SHORT).show()
                }
            }

            override fun onCancelled(error: DatabaseError) {
                Toast.makeText(this@MainActivity, "Failed", Toast.LENGTH_SHORT).show()
            }
        })
    }

    private fun listenForRemoteUnpair(code: String) {
        val ref = FirebaseDatabase.getInstance().getReference("sessions").child(code).child("paired")
        ref.addValueEventListener(object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val paired = snapshot.getValue(Boolean::class.java) ?: false
                if (!paired && prefs.isPaired) {
                    performLocalUnpair()
                }
            }
            override fun onCancelled(error: DatabaseError) {}
        })
    }

    private fun performLocalUnpair() {
        stopService(Intent(this, ReceiverForegroundService::class.java))
        prefs.clearPairing()
        notifList.clear()
        adapter.notifyDataSetChanged()
        Toast.makeText(this, "Unpaired", Toast.LENGTH_SHORT).show()
        updateUIState()
    }

    private fun startReceiverService() {
        val intent = Intent(this, ReceiverForegroundService::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            startForegroundService(intent)
        } else {
            startService(intent)
        }
    }

    private fun loadHistoryFromFirebase() {
        val code = prefs.pairingCode
        if (code.isEmpty()) return

        val ref = FirebaseDatabase.getInstance().getReference("sessions").child(code).child("notifications")
        historyListener?.let { ref.removeEventListener(it) }

        historyListener = object : ValueEventListener {
            override fun onDataChange(snapshot: DataSnapshot) {
                val tempList = mutableListOf<NotifModel>()
                for (child in snapshot.children) {
                    val item = child.getValue(NotifModel::class.java)
                    if (item != null && !prefs.isPackageBlocked(item.packageName)) {
                        tempList.add(item)
                    }
                }
                tempList.reverse()
                adapter.updateData(tempList)
            }
            override fun onCancelled(error: DatabaseError) {}
        }
        ref.addValueEventListener(historyListener!!)
    }

    private fun updateUIState() {
        btnUnpair.isEnabled = prefs.isPaired
        btnSendMode.isEnabled = !prefs.isPaired
        btnReceiveMode.isEnabled = !prefs.isPaired

        if (prefs.role == "RECEIVER") {
            layoutReceiveSection.visibility = View.VISIBLE
            layoutSendSection.visibility = View.GONE
            tvGeneratedCode.text = prefs.pairingCode.ifEmpty { "------" }
            btnNewCode.isEnabled = !prefs.isPaired
            btnToggleReceiving.text = if (prefs.isReceivingActive) "Stop Receiving" else "Start Receiving"
        } else if (prefs.role == "SENDER") {
            layoutSendSection.visibility = View.VISIBLE
            layoutReceiveSection.visibility = View.GONE
            if (prefs.isPaired) {
                etPairingCode.setText(prefs.pairingCode)
                etPairingCode.isEnabled = false
                btnConnect.visibility = View.GONE
                btnToggleSending.visibility = View.VISIBLE
                btnToggleSending.text = if (prefs.isSendingActive) "Stop Sending" else "Start Sending"
            } else {
                etPairingCode.isEnabled = true
                btnConnect.visibility = View.VISIBLE
                btnToggleSending.visibility = View.GONE
            }
        } else {
            layoutReceiveSection.visibility = View.GONE
            layoutSendSection.visibility = View.GONE
        }
    }
}
