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
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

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
        private const val KEY_ALIAS = "btcn-device-identity-ml-dsa-65-v1"
        private const val PREFS = "btcn_participation_v1"
        init { System.loadLibrary("btcF_wallet") }
        private const val INTERVAL_MS = 10L * 60L * 1000L
        private const val MAX_OUTBOX = 50
    }

    private external fun nativeGenerateDeviceIdentity(): Array<ByteArray>?

    internal fun generateIndependentWalletKey(): Array<ByteArray>? = nativeGenerateDeviceIdentity()

    internal fun signWalletChallenge(privateKeyDer: ByteArray, challenge: ByteArray): ByteArray? =
        nativeSignDeviceIdentity(privateKeyDer, challenge)
    private external fun nativeSignDeviceIdentity(privateKeyDer: ByteArray, message: ByteArray): ByteArray?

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

    private fun encryptionKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        if (keyStore.containsAlias(KEY_ALIAS)) {
            return (keyStore.getEntry(KEY_ALIAS, null) as KeyStore.SecretKeyEntry).secretKey
        }
        val generator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore"
        )
        generator.init(
            KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
            )
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .setKeySize(256)
                .build()
        )
        return generator.generateKey()
    }

    private fun loadOrCreateIdentity(): Pair<ByteArray, ByteArray> {
        val publicEncoded = prefs.getString("ml_dsa_public_key", null)
        val ivEncoded = prefs.getString("ml_dsa_private_iv", null)
        val cipherEncoded = prefs.getString("ml_dsa_private_ciphertext", null)
        if (publicEncoded != null && ivEncoded != null && cipherEncoded != null) {
            val iv = Base64.decode(ivEncoded, Base64.NO_WRAP)
            val ciphertext = Base64.decode(cipherEncoded, Base64.NO_WRAP)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, encryptionKey(), GCMParameterSpec(128, iv))
            val privateDer = cipher.doFinal(ciphertext)
            val publicKey = Base64.decode(publicEncoded, Base64.NO_WRAP)
            if (publicKey.size != 1952) {
                privateDer.fill(0)
                throw IllegalStateException("Stored ML-DSA-65 public key has an invalid size")
            }
            return Pair(privateDer, publicKey)
        }

        val generated = nativeGenerateDeviceIdentity()
            ?: throw IllegalStateException("Native ML-DSA-65 key generation failed")
        if (generated.size != 2 || generated[0].isEmpty() || generated[1].size != 1952) {
            generated.forEach { it.fill(0) }
            throw IllegalStateException("Native ML-DSA-65 key generation returned invalid key data")
        }
        val privateDer = generated[0]
        val publicKey = generated[1]
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, encryptionKey())
        val ciphertext = cipher.doFinal(privateDer)
        prefs.edit()
            .putString("ml_dsa_public_key", Base64.encodeToString(publicKey, Base64.NO_WRAP))
            .putString("ml_dsa_private_iv", Base64.encodeToString(cipher.iv, Base64.NO_WRAP))
            .putString("ml_dsa_private_ciphertext", Base64.encodeToString(ciphertext, Base64.NO_WRAP))
            .apply()
        return Pair(privateDer, publicKey)
    }

    private fun createSignedHeartbeat() {
        val sequence = prefs.getLong("sequence", 0L) + 1L
        val elapsed = SystemClock.elapsedRealtime()
        val epoch = System.currentTimeMillis() / INTERVAL_MS
        if (prefs.getLong("last_epoch", -1L) == epoch) {
            retryPendingClaims()
            return
        }

        val identity = loadOrCreateIdentity()
        val privateDer = identity.first
        val publicKey = identity.second
        val payload = "BTCN-PRESENCE-HEARTBEAT-V1\n$epoch\n$sequence"
            .toByteArray(Charsets.UTF_8)
        val signature = try {
            nativeSignDeviceIdentity(privateDer, payload)
                ?: throw IllegalStateException("Native ML-DSA-65 signing failed")
        } finally {
            privateDer.fill(0)
        }

        val event = JSONObject()
            .put("version", 1)
            .put("sequence", sequence)
            .put("epoch", epoch)
            .put("elapsed_realtime_ms", elapsed)
            .put("identity_algorithm", "ML-DSA-65")
            .put("public_key", Base64.encodeToString(publicKey, Base64.NO_WRAP))
            .put("signature", Base64.encodeToString(signature, Base64.NO_WRAP))
            .put("transport_state", "QUEUED_FOR_FIREBASE")
        publicKey.fill(0)
        signature.fill(0)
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
