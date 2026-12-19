package org.bitcoinfaucet.wallet

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.Signature
import java.security.spec.ECGenParameterSpec

/**
 * Local participation heartbeat service.
 *
 * BTCN-owned background participation service.
 * Firebase transports signed claims; BTCN protocol verification must admit them
 * before any consensus or reward effect.
 */
class ParticipationService : Service() {
    companion object {
        const val ACTION_START = "org.bitcoinfaucet.wallet.action.START_PARTICIPATION"
        const val ACTION_STOP = "org.bitcoinfaucet.wallet.action.STOP_PARTICIPATION"
        private const val CHANNEL_ID = "btcn_participation"
        private const val NOTIFICATION_ID = 4107
        private const val KEY_ALIAS = "btcn-device-identity-v1"
        private const val PREFS = "btcn_participation_v1"
        private const val INTERVAL_MS = 10L * 60L * 1000L
        private const val MAX_OUTBOX = 50
    }

    private val handler = Handler(Looper.getMainLooper())
    private val prefs by lazy { getSharedPreferences(PREFS, MODE_PRIVATE) }
    private var running = false

    private val heartbeat = object : Runnable {
        override fun run() {
            if (!running) return
            try {
                createSignedHeartbeat()
                retryPendingClaims()
                updateNotification("BTCN participation service is active")
            } catch (_: Exception) {
                updateNotification("Participation service active; local proof creation failed")
            }
            handler.postDelayed(this, INTERVAL_MS)
        }
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                prefs.edit().putBoolean("enabled", false).apply()
                stopParticipation()
                return START_NOT_STICKY
            }
            ACTION_START, null -> {
                prefs.edit().putBoolean("enabled", true).apply()
                startForeground(NOTIFICATION_ID, notification(
                    "BTCN participation service starting"
                ))
                if (!running) {
                    running = true
                    try {
                        createSignedHeartbeat()
                    } catch (_: Exception) {
                        updateNotification("Participation service active; local proof creation failed")
                    }
                    handler.removeCallbacks(heartbeat)
                    retryPendingClaims()
                    handler.postDelayed(heartbeat, INTERVAL_MS)
                }
            }
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        running = false
        handler.removeCallbacks(heartbeat)
        super.onDestroy()
    }

    private fun stopParticipation() {
        running = false
        handler.removeCallbacks(heartbeat)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun createSignedHeartbeat() {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        if (!keyStore.containsAlias(KEY_ALIAS)) {
            val generator = KeyPairGenerator.getInstance(
                KeyProperties.KEY_ALGORITHM_EC, "AndroidKeyStore"
            )
            generator.initialize(
                KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY
                )
                    .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
                    .setDigests(KeyProperties.DIGEST_SHA256)
                    .setUserAuthenticationRequired(false)
                    .build()
            )
            generator.generateKeyPair()
        }

        val privateKey = keyStore.getKey(KEY_ALIAS, null) as java.security.PrivateKey
        val publicKey = keyStore.getCertificate(KEY_ALIAS).publicKey
        val sequence = prefs.getLong("sequence", 0L) + 1L
        val elapsed = SystemClock.elapsedRealtime()
        val epoch = System.currentTimeMillis() / INTERVAL_MS
        if (prefs.getLong("last_epoch", -1L) == epoch) {
            retryPendingClaims()
            return
        }
        val payload = "BTCN-PRESENCE-HEARTBEAT-V1\n$epoch\n$sequence"
            .toByteArray(Charsets.UTF_8)
        val signer = Signature.getInstance("SHA256withECDSA")
        signer.initSign(privateKey)
        signer.update(payload)
        val signature = signer.sign()

        val event = JSONObject()
            .put("version", 1)
            .put("sequence", sequence)
            .put("epoch", epoch)
            .put("elapsed_realtime_ms", elapsed)
            .put("identity_algorithm", "ECDSA-secp256r1-SHA256")
            .put("public_key_der", Base64.encodeToString(publicKey.encoded, Base64.NO_WRAP))
            .put("signature", Base64.encodeToString(signature, Base64.NO_WRAP))
            .put("transport_state", "QUEUED_FOR_FIREBASE")
        val outbox = JSONArray(prefs.getString("outbox", "[]") ?: "[]")
        outbox.put(event)
        while (outbox.length() > MAX_OUTBOX) outbox.remove(0)
        prefs.edit()
            .putLong("sequence", sequence)
            .putString("outbox", outbox.toString())
            .putLong("last_epoch", epoch)
            .apply()
        deliverClaim(event)
    }

    private fun retryPendingClaims() {
        val pending = JSONArray(prefs.getString("outbox", "[]") ?: "[]")
        for (index in 0 until pending.length()) {
            val event = pending.optJSONObject(index) ?: continue
            deliverClaim(event)
        }
    }

    private fun deliverClaim(event: JSONObject) {
        FirebaseTransport.submitClaim(this, event) { delivered, detail ->
            if (delivered) {
                val epoch = event.optLong("epoch", -1L)
                val sequence = event.optLong("sequence", -1L)
                val current = JSONArray(prefs.getString("outbox", "[]") ?: "[]")
                val remaining = JSONArray()
                for (index in 0 until current.length()) {
                    val item = current.optJSONObject(index) ?: continue
                    if (item.optLong("epoch", -2L) != epoch ||
                        item.optLong("sequence", -2L) != sequence) {
                        remaining.put(item)
                    }
                }
                prefs.edit().putString("outbox", remaining.toString()).apply()
            }
            updateNotification(if (delivered) detail else "Claim retained for retry: $detail")
        }
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID, "BTCN participation", NotificationManager.IMPORTANCE_LOW
            ).apply { description = "Shows the local BTCN participation service state" }
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun notification(message: String): Notification {
        val builder = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            Notification.Builder(this, CHANNEL_ID)
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this)
        }
        return builder
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle("Bitcoin Network")
            .setContentText(message)
            .setOngoing(true)
            .build()
    }

    private fun updateNotification(message: String) {
        getSystemService(NotificationManager::class.java)
            .notify(NOTIFICATION_ID, notification(message))
    }
}
