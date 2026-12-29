package com.example.cloud

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write")
}

/**
 * Structured Firestore error logger capturing auth context and operation path
 * without crashing asynchronous listeners or leaking secrets.
 */
fun handleFirestoreError(
    exception: Throwable,
    operationType: OperationType,
    path: String?
): String {
    val causes = generateSequence(exception) { it.cause }
    val rootError = causes.firstOrNull { it is FirebaseFirestoreException }
        ?: causes.firstOrNull { it !is CancellationException }
        ?: exception

    val currentUser = try { Firebase.auth.currentUser } catch (_: Exception) { null }
    val providerIds = currentUser?.providerData?.map { it.providerId } ?: emptyList()

    // Keep diagnostics strictly free of raw emails, passwords, tokens, and API keys.
    val authInfoJson = JSONObject().apply {
        put("isSignedIn", currentUser != null)
        put("uidPrefix", currentUser?.uid?.take(8))
        put("emailVerified", currentUser?.isEmailVerified ?: false)
        put("providerIds", JSONArray(providerIds))
    }

    val safeError = CloudPrivacySanitizer.sanitizeText(rootError.message ?: rootError.toString(), 240)
    val errorInfoJson = JSONObject().apply {
        put("error", safeError)
        put("operationType", operationType.value)
        put("path", path?.take(180))
        put("authInfo", authInfoJson)
    }

    val jsonString = errorInfoJson.toString()
    Log.e("FirestoreError", "Firestore Error: $jsonString")
    return jsonString
}

/**
 * Distinguishes transient network/quota errors from permanent auth or schema errors
 * so retry backoff never wastes free-tier quota on unretryable failures.
 */
fun isRetryableCloudError(exception: Throwable): Boolean {
    val msg = exception.message.orEmpty().uppercase()
    return when {
        "PERMISSION_DENIED" in msg ||
            "INVALID_ARGUMENT" in msg ||
            "UNAUTHENTICATED" in msg ||
            "FAILED_PRECONDITION" in msg -> false
        "UNAVAILABLE" in msg ||
            "DEADLINE_EXCEEDED" in msg ||
            "RESOURCE_EXHAUSTED" in msg ||
            "ABORTED" in msg ||
            "INTERNAL" in msg ||
            "OFFLINE" in msg -> true
        exception is java.io.IOException -> true
        else -> false
    }
}

/**
 * Formats friendly messages for Firestore quota or permission failures without leaking secrets.
 */
fun friendlyCloudError(exception: Throwable): String {
    if (exception is FirebaseFirestoreException) {
        when (exception.code) {
            FirebaseFirestoreException.Code.RESOURCE_EXHAUSTED ->
                return "Daily free-tier Firestore quota reached. Changes remain queued offline until quota resets."
            FirebaseFirestoreException.Code.PERMISSION_DENIED ->
                return "Access denied by Firestore security rules. Please sign in again with Google."
            FirebaseFirestoreException.Code.UNAUTHENTICATED ->
                return "Your cloud session expired. Please sign in with Google again."
            FirebaseFirestoreException.Code.UNAVAILABLE,
            FirebaseFirestoreException.Code.DEADLINE_EXCEEDED ->
                return "Cloud unreachable — changes stay saved locally in the offline sync queue."
            else -> Unit
        }
    }
    val msg = CloudPrivacySanitizer.sanitizeText(exception.message.orEmpty(), 220)
    return when {
        "Quota exceeded" in msg || "RESOURCE_EXHAUSTED" in msg ->
            "Daily free-tier Firestore quota reached. Changes remain queued offline until quota resets."
        "PERMISSION_DENIED" in msg ->
            "Access denied by Firestore security rules. Please sign in again with Google."
        "UNAUTHENTICATED" in msg ->
            "Your cloud session expired. Please sign in with Google again."
        "UNAVAILABLE" in msg || "offline" in msg.lowercase() ->
            "Cloud unreachable — changes stay saved locally in the offline sync queue."
        else -> msg.ifBlank { "Cloud sync error. Local data remains safe." }
    }
}
