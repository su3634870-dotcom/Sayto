package com.sayto.gtastudio.domain.models

sealed interface OperationState<out T> {
    data object Idle : OperationState<Nothing>
    data class Loading(val progress: Float? = null, val message: String? = null) : OperationState<Nothing>
    data class Success<T>(val data: T) : OperationState<T>
    data class Error(val message: String, val cause: Throwable? = null) : OperationState<Nothing>
    data class Unsupported(val formatOrReason: String) : OperationState<Nothing>
    data class PermissionRequired(val reason: String) : OperationState<Nothing>
    data class NotImplemented(val engineName: String) : OperationState<Nothing>
}
