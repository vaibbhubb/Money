package com.example.firebase

import android.util.Log
import com.google.firebase.firestore.FirebaseFirestoreException

enum class OperationType(val value: String) {
    CREATE("create"),
    UPDATE("update"),
    DELETE("delete"),
    LIST("list"),
    GET("get"),
    WRITE("write"),
}

fun handleFirestoreError(
    exception: Throwable,
    operationType: OperationType,
    @Suppress("UNUSED_PARAMETER") path: String?
): String {
    val code = generateSequence(exception) { it.cause }
        .filterIsInstance<FirebaseFirestoreException>()
        .firstOrNull()?.code?.name ?: "UNKNOWN"
    val summary = "Firestore ${operationType.value} failed ($code)"
    // Do not log user, provider, document path, raw exception message, or financial data.
    Log.e("FirestoreError", summary)
    return summary
}
