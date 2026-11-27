package com.dhruvaxtechnologies.currentpulse.admin

import android.content.Context
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.CustomCredential
import androidx.credentials.GetCredentialRequest
import com.dhruvaxtechnologies.currentpulse.BuildConfig
import com.dhruvaxtechnologies.currentpulse.report.FirebaseBridge
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import com.google.firebase.auth.GoogleAuthProvider
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.tasks.await
import java.time.Instant

data class ReviewDoc(
    val id: String,
    val day: String,
    val title: String,
    val category: String,
    val bullets: List<String>,
    val source: String,
    val url: String,
    val problems: List<String>,
    val questions: List<String>,
)

data class ErrorDoc(
    val collection: String,   // cp_errors | cp_reports
    val id: String,
    val code: String,
    val message: String,
    val severity: String,
    val count: Long,
    val at: String,
    val hint: String?,
    val runUrl: String?,
    val ref: String?,
    val device: String?,
)

data class HealthDoc(val nightly: Map<String, Any?>, val publish: Map<String, Any?>, val settings: Map<String, Any?>)

/** Admin-only access. Firestore rules allow these reads/writes only for ADMIN_EMAIL. */
class AdminRepo(private val context: Context) {

    val isConfigured get() = FirebaseBridge.configured && BuildConfig.ADMIN_EMAIL.isNotBlank() &&
        BuildConfig.GOOGLE_WEB_CLIENT_ID.isNotBlank()

    fun signedInEmail(): String? {
        if (!FirebaseBridge.init(context)) return null
        val u = FirebaseBridge.auth()?.currentUser ?: return null
        return if (u.isAnonymous) null else u.email
    }

    fun isAdmin(): Boolean = signedInEmail()?.equals(BuildConfig.ADMIN_EMAIL, ignoreCase = true) == true

    /** Google sign-in with Credential Manager, then Firebase. Needs an Activity context. */
    suspend fun signIn(activityContext: Context): Result<String> = runCatching {
        check(isConfigured) { "Admin is not set up yet: register the app in Firebase and fill FIREBASE_APP_ID in app-config.properties (SETUP.md)." }
        FirebaseBridge.init(context)
        val option = GetSignInWithGoogleOption.Builder(BuildConfig.GOOGLE_WEB_CLIENT_ID).build()
        val req = GetCredentialRequest.Builder().addCredentialOption(option).build()
        val res = CredentialManager.create(activityContext).getCredential(activityContext, req)
        val cred = res.credential
        require(cred is CustomCredential && cred.type == GoogleIdTokenCredential.TYPE_GOOGLE_ID_TOKEN_CREDENTIAL) {
            "Unexpected credential type"
        }
        val google = GoogleIdTokenCredential.createFrom(cred.data)
        val auth = FirebaseBridge.auth()!!
        val user = auth.signInWithCredential(GoogleAuthProvider.getCredential(google.idToken, null)).await().user
        val email = user?.email ?: error("No email on this Google account")
        if (!email.equals(BuildConfig.ADMIN_EMAIL, ignoreCase = true)) {
            auth.signOut()
            error("$email is not the admin account")
        }
        email
    }

    suspend fun signOut() {
        FirebaseBridge.auth()?.signOut()
        runCatching { CredentialManager.create(context).clearCredentialState(ClearCredentialStateRequest()) }
    }

    private fun db() = FirebaseBridge.db() ?: error("Firebase not configured")
    private fun now() = Instant.now().toString()

    // ---------------------------------------------------------------- review
    @Suppress("UNCHECKED_CAST")
    suspend fun pendingReview(): List<ReviewDoc> =
        db().collection("cp_review").whereEqualTo("status", "pending").get().await().documents.map { d ->
            val item = d.get("item") as? Map<String, Any?> ?: emptyMap()
            val en = item["en"] as? Map<String, Any?> ?: emptyMap()
            val src = item["source"] as? Map<String, Any?> ?: emptyMap()
            val qs = (d.get("questions") as? List<Map<String, Any?>>).orEmpty().map { q ->
                val qe = q["en"] as? Map<String, Any?> ?: emptyMap()
                val opts = (qe["options"] as? List<*>)?.map { it.toString() }.orEmpty()
                val ans = (q["answer"] as? Number)?.toInt() ?: -1
                "${qe["q"]}\n" + opts.mapIndexed { i, o -> (if (i == ans) "✔ " else "• ") + o }.joinToString("\n")
            }
            ReviewDoc(d.id, d.getString("day") ?: "", en["title"]?.toString() ?: d.id,
                      item["category"]?.toString() ?: "", (en["bullets"] as? List<*>)?.map { it.toString() }.orEmpty(),
                      src["name"]?.toString() ?: "", src["url"]?.toString() ?: "",
                      (d.get("problems") as? List<*>)?.map { it.toString() }.orEmpty(), qs)
        }.sortedByDescending { it.day }

    suspend fun decide(id: String, approve: Boolean) {
        db().collection("cp_review").document(id)
            .update(mapOf("status" to if (approve) "approved" else "rejected", "decided_at" to now())).await()
    }

    // ---------------------------------------------------------------- hide / unhide published things
    suspend fun hide(id: String, day: String, what: String) {
        db().collection("cp_overrides").document(id)
            .set(mapOf("hidden" to true, "day" to day, "what" to what.take(200), "at" to now()), SetOptions.merge()).await()
    }

    suspend fun unhide(id: String) {
        db().collection("cp_overrides").document(id).delete().await()
    }

    suspend fun hidden(): List<Triple<String, String, String>> =
        db().collection("cp_overrides").whereEqualTo("hidden", true).get().await().documents.map {
            Triple(it.id, it.getString("day") ?: "", it.getString("what") ?: "")
        }

    // ---------------------------------------------------------------- errors & reports
    suspend fun openErrors(): List<ErrorDoc> {
        val errs = db().collection("cp_errors").whereEqualTo("resolved", false).get().await().documents.map { d ->
            ErrorDoc("cp_errors", d.id, d.getString("code") ?: "", d.getString("message") ?: "",
                     d.getString("severity") ?: "error", d.getLong("count") ?: 1, d.getString("last_at") ?: "",
                     d.getString("hint"), d.getString("run_url"), d.getString("ref"), null)
        }
        val reps = db().collection("cp_reports").whereEqualTo("resolved", false).limit(200).get().await().documents.map { d ->
            ErrorDoc("cp_reports", d.id, d.getString("code") ?: "", d.getString("message") ?: "",
                     d.getString("severity") ?: "error", 1, d.getString("created_at") ?: "",
                     if (d.getString("code") == "USER_REPORT") "A user reported this. Check it against the source; hide it in Live if wrong." else null,
                     null, d.getString("ref"), "${d.getString("device") ?: ""} · app ${d.getString("app_version") ?: ""}")
        }
        val rank = mapOf("critical" to 0, "error" to 1, "warning" to 2, "info" to 3)
        return (errs + reps).sortedWith(compareBy<ErrorDoc>({ rank[it.severity] ?: 4 }).thenByDescending { it.at })
    }

    suspend fun resolve(e: ErrorDoc) {
        val upd = if (e.collection == "cp_errors")
            mapOf("resolved" to true, "resolved_at" to now(), "resolved_by" to "admin")
        else mapOf("resolved" to true)
        db().collection(e.collection).document(e.id).update(upd).await()
    }

    // ---------------------------------------------------------------- health & settings
    suspend fun health(): HealthDoc {
        val st = db().collection("cp_status")
        return HealthDoc(
            st.document("nightly").get().await().data ?: emptyMap(),
            st.document("publish").get().await().data ?: emptyMap(),
            db().collection("cp_config").document("settings").get().await().data ?: emptyMap(),
        )
    }

    suspend fun setSetting(key: String, value: Any?) {
        db().collection("cp_config").document("settings")
            .set(mapOf(key to (value ?: FieldValue.delete())), SetOptions.merge()).await()
    }
}
