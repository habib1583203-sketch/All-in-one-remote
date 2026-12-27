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
    val providerInfoList = currentUser?.providerData?.map { provider ->
        JSONObject().apply {
            put("providerId", provider.providerId)
            put("email", provider.email)
        }
    } ?: emptyList()

    val authInfoJson = JSONObject().apply {
        put("userId", currentUser?.uid)
        put("email", currentUser?.email)
        put("emailVerified", currentUser?.isEmailVerified)
        put("tenantId", currentUser?.tenantId)
        put("providerInfo", JSONArray(providerInfoList))
    }

    val errorInfoJson = JSONObject().apply {
        put("error", rootError.message ?: rootError.toString())
        put("operationType", operationType.value)
        put("path", path)
        put("authInfo", authInfoJson)
    }

    val jsonString = errorInfoJson.toString()
    Log.e("FirestoreError", "Firestore Error: $jsonString")
    return jsonString
}

/**
 * Formats friendly messages for Firestore quota or permission failures.
 */
fun friendlyCloudError(exception: Throwable): String {
    val msg = exception.message.orEmpty()
    return when {
        "Quota exceeded" in msg || "RESOURCE_EXHAUSTED" in msg ->
            "Daily free-tier Firestore quota reached. Changes remain queued offline until quota resets."
        "PERMISSION_DENIED" in msg ->
            "Access denied by Firestore security rules. Please sign in again with Google."
        "UNAVAILABLE" in msg || "offline" in msg.lowercase() ->
            "Cloud unreachable — changes stay saved locally in the offline sync queue."
        else -> msg.ifBlank { "Cloud sync error. Local data remains safe." }
    }
}
