package org.bitcoinfaucet.wallet

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.FirebaseDatabase
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicBoolean

/** Firebase transport for authenticated BTCN testnet participation claim delivery. */
object FirebaseTransport {
    private const val APP_NAME = "btcn"
    private val initializing = AtomicBoolean(false)
    @Volatile private var ready = false

    @Synchronized
    private fun firebaseApp(context: Context): FirebaseApp? {
        FirebaseApp.getApps(context).firstOrNull { it.name == APP_NAME }?.let { return it }
        val apiKey = BuildConfig.FIREBASE_API_KEY
        val appId = BuildConfig.FIREBASE_APP_ID
        val projectId = BuildConfig.FIREBASE_PROJECT_ID
        val databaseUrl = BuildConfig.FIREBASE_DATABASE_URL
        if (apiKey.isBlank() || appId.isBlank() || projectId.isBlank() || databaseUrl.isBlank()) return null
        val options = FirebaseOptions.Builder()
            .setApiKey(apiKey)
            .setApplicationId(appId)
            .setProjectId(projectId)
            .setDatabaseUrl(databaseUrl)
            .build()
        return FirebaseApp.initializeApp(context, options, APP_NAME)
    }

    fun submitClaim(context: Context, claim: JSONObject, callback: (Boolean, String) -> Unit) {
        val app = try { firebaseApp(context.applicationContext) } catch (error: Exception) {
            callback(false, error.message ?: "Firebase initialization failed")
            return
        }
        if (app == null) {
            callback(false, "Firebase project configuration is missing from Gradle properties")
            return
        }
        val auth = FirebaseAuth.getInstance(app)
        val send: (String) -> Unit = send@{ uid ->
            try {
                if (uid.isBlank()) {
                    callback(false, "Firebase authentication returned an empty user ID")
                    return@send
                }
                val epoch = claim.optLong("epoch", -1L)
                val sequence = claim.optLong("sequence", -1L)
                if (epoch < 0L || sequence < 0L) {
                    callback(false, "Claim epoch or sequence is invalid")
                } else {
                    val payload = hashMapOf<String, Any>(
                        "version" to claim.optInt("version", 1),
                        "uid" to uid,
                        "epoch" to epoch,
                        "sequence" to sequence,
                        "identity_algorithm" to claim.optString("identity_algorithm"),
                        "public_key_der" to claim.optString("public_key_der"),
                        "signature" to claim.optString("signature"),
                        "submitted_at_server" to com.google.firebase.database.ServerValue.TIMESTAMP,
                        "verification_status" to "PENDING"
                    )
                    FirebaseDatabase.getInstance(app).reference
                        .child("presenceClaims").child(uid).child(epoch.toString())
                        .setValue(payload)
                        .addOnSuccessListener { callback(true, "Claim delivered to Firebase; awaiting BTCN verification") }
                        .addOnFailureListener { error -> callback(false, error.message ?: "Firebase write failed") }
                }
            } catch (error: Exception) {
                callback(false, error.message ?: "Firebase claim submission failed")
            }
        }
        val current = auth.currentUser
        if (current != null) {
            send(current.uid)
        } else {
            auth.signInAnonymously()
                .addOnSuccessListener { result -> send(result.user?.uid ?: "") }
                .addOnFailureListener { error -> callback(false, error.message ?: "Firebase anonymous authentication failed") }
        }
    }
}
