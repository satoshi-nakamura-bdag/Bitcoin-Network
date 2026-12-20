package org.bitcoinfaucet.wallet

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.database.FirebaseDatabase
import org.json.JSONObject

/** Firebase transport for BTCN, isolated under the /btcn namespace. */
object FirebaseTransport {
    private const val APP_NAME = "btcn"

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

    fun observeConnection(context: Context, callback: (Boolean, String) -> Unit): () -> Unit {
        val app = try { firebaseApp(context.applicationContext) } catch (_: Exception) { null }
        if (app == null) {
            callback(false, "Firebase configuration missing or invalid")
            return {}
        }
        val auth = FirebaseAuth.getInstance(app)
        val ref = FirebaseDatabase.getInstance(app).getReference(".info/connected")
        var active = true
        var connected = false
        var signingIn = false
        fun publish() {
            if (!active) return
            val ready = connected && auth.currentUser != null
            callback(ready, when {
                ready -> "Firebase authenticated and connected"
                connected -> "Firebase authentication pending"
                else -> "Firebase transport disconnected"
            })
            if (connected && auth.currentUser == null && !signingIn) {
                signingIn = true
                auth.signInAnonymously().addOnCompleteListener { task ->
                    signingIn = false
                    if (active) {
                        if (task.isSuccessful) publish()
                        else callback(false, "Firebase authentication failed")
                    }
                }
            }
        }
        val authListener = FirebaseAuth.AuthStateListener { publish() }
        val listener = object : com.google.firebase.database.ValueEventListener {
            override fun onDataChange(snapshot: com.google.firebase.database.DataSnapshot) {
                connected = snapshot.getValue(Boolean::class.java) == true
                publish()
            }
            override fun onCancelled(error: com.google.firebase.database.DatabaseError) {
                connected = false
                if (active) callback(false, "Firebase connection check failed")
            }
        }
        auth.addAuthStateListener(authListener)
        ref.addValueEventListener(listener)
        return {
            active = false
            auth.removeAuthStateListener(authListener)
            ref.removeEventListener(listener)
        }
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
                if (epoch < 0L || sequence < 1L) {
                    callback(false, "Claim epoch or sequence is invalid")
                } else {
                    val payload = hashMapOf<String, Any>(
                        "version" to claim.optInt("version", 1),
                        "uid" to uid,
                        "epoch" to epoch,
                        "sequence" to sequence,
                        "identity_algorithm" to claim.optString("identity_algorithm"),
                        "public_key" to claim.optString("public_key"),
                        "signature" to claim.optString("signature"),
                        "submitted_at_server" to com.google.firebase.database.ServerValue.TIMESTAMP,
                        "verification_status" to "PENDING"
                    )
                    FirebaseDatabase.getInstance(app).reference
                        .child("btcn").child("presenceClaims").child(uid).child(epoch.toString())
                        .setValue(payload)
                        .addOnSuccessListener { callback(true, "BTCN claim delivered; awaiting verification") }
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
