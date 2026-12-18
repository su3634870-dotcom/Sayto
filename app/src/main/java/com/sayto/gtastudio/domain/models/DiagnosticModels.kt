package com.sayto.gtastudio.domain.models

enum class DiagnosticStatus {
    PASSED,
    WARNING,
    FAILED,
    UNKNOWN
}

enum class CompatibilityVerdict {
    COMPATIBLE,
    UNSUPPORTED,
    UNKNOWN
}

enum class RequiredFileStatus {
    FOUND,
    MISSING,
    NOT_ACCESSIBLE
}

data class RequiredGameFileCheck(
    val fileName: String,
    val expectedKind: String,
    val status: RequiredFileStatus,
    val resolvedPath: String? = null,
    val sizeBytes: Long? = null
)

data class StorageDiagnostics(
    val totalBytes: Long,
    val availableBytes: Long,
    val status: DiagnosticStatus,
    val hasSufficientSpaceForLargeArchives: Boolean,
    val scopedAccessNote: String
)

data class FolderPermissionDiagnostics(
    val hasSelectedFolder: Boolean,
    val folderName: String?,
    val treeUriString: String?,
    val isUriAccessible: Boolean,
    val hasPersistedReadGrant: Boolean,
    val hasPersistedWriteGrant: Boolean,
    val verifiedReadAccess: Boolean,
    val verifiedWriteAccess: Boolean,
    val status: DiagnosticStatus,
    val detailMessage: String
)

data class GameCompatibilityDiagnostics(
    val verdict: CompatibilityVerdict,
    val status: DiagnosticStatus,
    val detectedPackageId: String?,
    val installedPackageVersion: String?,
    val isAndroid210TargetMatch: Boolean?,
    val isArm64Device: Boolean,
    val deviceAbis: List<String>,
    val detectedStructureSummary: String
)

enum class EngineHealthStatus {
    WORKING,
    PARTIALLY_WORKING,
    UNSUPPORTED,
    ERROR,
    NOT_TESTED
}

data class EngineSelfTestResult(
    val engineId: String,
    val title: String,
    val status: EngineHealthStatus,
    val detail: String,
    val durationMs: Long = 0L,
    val checkCategory: String = "ENGINE",
    val testResultSummary: String = "",
    val suggestedAction: String = ""
)

data class DiagnosticReportSnapshot(
    val scannedAtMillis: Long,
    val appVersion: String,
    val targetReleaseVersion: String,
    val androidVersion: String,
    val apiLevel: Int,
    val deviceModel: String,
    val deviceAbis: List<String>,
    val gameCompatibility: GameCompatibilityDiagnostics,
    val folderPermissions: FolderPermissionDiagnostics,
    val storage: StorageDiagnostics,
    val requiredFiles: List<RequiredGameFileCheck>,
    val warnings: List<String>,
    val errors: List<String>,
    val engineDiagnostics: List<EngineSelfTestResult> = emptyList(),
    val stage3Readiness: List<EngineSelfTestResult> = emptyList()
)
