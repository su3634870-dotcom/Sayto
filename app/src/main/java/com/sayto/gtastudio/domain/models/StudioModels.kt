package com.sayto.gtastudio.domain.models

enum class StudioModule {
    VEHICLE,
    CHARACTER,
    TEXTURE,
    AUDIO,
    ARCHIVE,
    MOD_MANAGER
}

enum class ActivityStatus {
    SUCCESS,
    INFO,
    WARNING,
    ERROR,
    AWAITING_ENGINE
}

data class RecentActivityItem(
    val id: Long = 0L,
    val actionKey: String,
    val targetName: String,
    val module: StudioModule?,
    val timestampMillis: Long,
    val status: ActivityStatus,
    val details: String? = null
)

data class RecentProjectEntry(
    val id: Long = 0L,
    val name: String,
    val uriString: String,
    val module: StudioModule,
    val extension: String,
    val sizeBytes: Long,
    val openedAtMillis: Long
)

enum class AppLanguage(val code: String) {
    ARABIC("ar"),
    ENGLISH("en")
}

data class FileAssociationPreferences(
    val associateDffWithVehicle: Boolean = true,
    val associateTxdWithTexture: Boolean = true,
    val associateImgWithArchive: Boolean = true,
    val associateAudioWithStudio: Boolean = true
)

data class AppSettingsState(
    val language: AppLanguage = AppLanguage.ARABIC,
    val darkThemeLocked: Boolean = true,
    val confirmBeforeFileOverwrite: Boolean = true,
    val compactDashboardCards: Boolean = false,
    val autoVerifyWorkspaceOnLaunch: Boolean = true,
    val fileAssociations: FileAssociationPreferences = FileAssociationPreferences()
)
