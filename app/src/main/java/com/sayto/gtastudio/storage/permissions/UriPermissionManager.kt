package com.sayto.gtastudio.storage.permissions

import android.content.Context
import android.content.Intent
import android.content.UriPermission
import android.net.Uri

data class UriGrantStatus(
    val hasReadGrant: Boolean,
    val hasWriteGrant: Boolean
)

class UriPermissionManager(
    private val context: Context
) {
    fun persistTreePermissions(treeUri: Uri): UriGrantStatus {
        val resolver = context.contentResolver
        val bothFlags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        try {
            resolver.takePersistableUriPermission(treeUri, bothFlags)
        } catch (_: SecurityException) {
            try {
                resolver.takePersistableUriPermission(treeUri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: SecurityException) {
                // Provider may not support persistable permissions; transient session access still checked later.
            }
        } catch (_: IllegalArgumentException) {
            // Ignore malformed URI permission attempts safely.
        }
        return checkPersistedGrants(treeUri)
    }

    fun checkPersistedGrants(treeUri: Uri): UriGrantStatus {
        val permissions: List<UriPermission> = try {
            context.contentResolver.persistedUriPermissions
        } catch (_: Exception) {
            emptyList()
        }
        val match = permissions.firstOrNull { it.uri == treeUri }
        return if (match != null) {
            UriGrantStatus(
                hasReadGrant = match.isReadPermission,
                hasWriteGrant = match.isWritePermission
            )
        } else {
            UriGrantStatus(hasReadGrant = false, hasWriteGrant = false)
        }
    }

    fun releaseTreePermissions(treeUri: Uri) {
        val resolver = context.contentResolver
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        try {
            resolver.releasePersistableUriPermission(treeUri, flags)
        } catch (_: Exception) {
            // Already released or not persisted.
        }
    }
}
