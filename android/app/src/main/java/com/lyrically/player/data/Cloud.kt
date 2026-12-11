package com.lyrically.player.data

import android.content.Context
import com.google.android.gms.tasks.Tasks
import com.google.firebase.FirebaseApp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray

/**
 * Optional Firebase connection (Auth + Firestore sync).
 *
 * The app works fully without Firebase. When `google-services.json` is present
 * (see android/README.md), accounts and playlists/history sync to the cloud;
 * otherwise everything stays on-device as before.
 */
object Cloud {

    @Volatile
    private var initialized = false

    @Volatile
    var available: Boolean = false
        private set

    fun init(context: Context): Boolean {
        if (initialized) return available
        synchronized(this) {
            if (initialized) return available
            available = runCatching {
                FirebaseApp.initializeApp(context) != null
            }.getOrDefault(false)
            initialized = true
        }
        return available
    }

    val uid: String? get() = auth()?.currentUser?.uid

    fun auth(): FirebaseAuth? = if (available) runCatching { FirebaseAuth.getInstance() }.getOrNull() else null

    fun db(): FirebaseFirestore? = if (available) runCatching { FirebaseFirestore.getInstance() }.getOrNull() else null

    fun signOut() {
        runCatching { auth()?.signOut() }
    }

    suspend fun register(name: String, email: String, password: String): Result<FirebaseUser> =
        withContext(Dispatchers.IO) {
            runCatching {
                val a = auth() ?: error("Firebase is not configured")
                val user = Tasks.await(a.createUserWithEmailAndPassword(email, password)).user!!
                if (name.isNotBlank()) {
                    val profile = hashMapOf("name" to name)
                    Tasks.await(db()!!.collection("users").document(user.uid).set(profile))
                }
                user
            }
        }

    suspend fun login(email: String, password: String): Result<FirebaseUser> =
        withContext(Dispatchers.IO) {
            runCatching {
                val a = auth() ?: error("Firebase is not configured")
                Tasks.await(a.signInWithEmailAndPassword(email, password)).user!!
            }
        }

    /** Push local playlists + history to Firestore (last-write-wins mirror). */
    suspend fun pushLibrary(context: Context): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val user = auth()?.currentUser ?: error("Not signed in to Firebase")
            val db = db()!!
            val doc = db.collection("users").document(user.uid).collection("state").document("library")
            val data = hashMapOf(
                "playlists" to Playlists.toJsonArray(context).toString(),
                "history" to History.toJsonArray(context).toString(),
                "updatedAt" to System.currentTimeMillis(),
            )
            Tasks.await(doc.set(data))
            Unit
        }
    }

    /** Pull the Firestore mirror into local stores (cloud wins when present). */
    suspend fun pullLibrary(context: Context): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val user = auth()?.currentUser ?: error("Not signed in to Firebase")
            val db = db()!!
            val snap = Tasks.await(
                db.collection("users").document(user.uid).collection("state").document("library").get()
            )
            val pls = snap.getString("playlists")
            val his = snap.getString("history")
            if (!pls.isNullOrBlank()) Playlists.replaceAll(context, JSONArray(pls))
            if (!his.isNullOrBlank()) History.replaceAll(context, JSONArray(his))
            Unit
        }
    }
}
