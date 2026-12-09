package com.example.data.sync

import android.accounts.Account
import android.content.Context
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

internal fun driveAuthorizationRequest(email: String): AuthorizationRequest =
    AuthorizationRequest.builder()
        .setAccount(Account(email, "com.google"))
        .setRequestedScopes(listOf(Scope("https://www.googleapis.com/auth/drive.file")))
        .build()

internal suspend fun silentDriveToken(context: Context, email: String): String? {
    if (email.isBlank()) return null
    return suspendCancellableCoroutine { continuation ->
        Identity.getAuthorizationClient(context).authorize(driveAuthorizationRequest(email))
            .addOnSuccessListener { result ->
                continuation.resume(if (result.hasResolution()) null else result.accessToken)
            }
            .addOnFailureListener { continuation.resumeWithException(it) }
            .addOnCanceledListener { continuation.cancel() }
    }
}
