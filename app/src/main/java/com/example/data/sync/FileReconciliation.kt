package com.example.data.sync

import java.security.MessageDigest

internal enum class FileAction { RECORD, PUSH, PULL, CONFLICT }

internal fun reconcileFile(
    local: String,
    remote: String,
    previousLocal: String?,
    previousRemote: String?,
    samePayload: Boolean,
    legacySynced: Boolean
): FileAction = when {
    samePayload -> FileAction.RECORD
    previousLocal == null || previousRemote == null ->
        if (legacySynced) FileAction.PULL else FileAction.CONFLICT
    local == previousLocal && remote == previousRemote -> FileAction.RECORD
    remote == previousRemote -> FileAction.PUSH
    local == previousLocal -> FileAction.PULL
    else -> FileAction.CONFLICT
}

internal fun contentHash(content: String): String =
    MessageDigest.getInstance("SHA-256").digest(content.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }
