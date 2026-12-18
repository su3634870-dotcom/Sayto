package com.sayto.gtastudio.core.navigation

import android.net.Uri
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class PendingStudioLaunch(
    val uriString: String,
    val fileName: String,
    val extension: String,
    val targetRoute: String,
    val timestampMillis: Long = System.currentTimeMillis()
) {
    val uri: Uri get() = Uri.parse(uriString)
}

class StudioLaunchCoordinator {
    private val _pendingLaunch = MutableStateFlow<PendingStudioLaunch?>(null)
    val pendingLaunch: StateFlow<PendingStudioLaunch?> = _pendingLaunch.asStateFlow()

    fun requestOpen(
        uriString: String,
        fileName: String,
        extension: String,
        targetRoute: String
    ) {
        _pendingLaunch.value = PendingStudioLaunch(
            uriString = uriString,
            fileName = fileName,
            extension = extension.lowercase(),
            targetRoute = targetRoute
        )
    }

    fun consumeForRoute(targetRoute: String): PendingStudioLaunch? {
        val current = _pendingLaunch.value ?: return null
        if (current.targetRoute == targetRoute) {
            _pendingLaunch.value = null
            return current
        }
        return null
    }
}
