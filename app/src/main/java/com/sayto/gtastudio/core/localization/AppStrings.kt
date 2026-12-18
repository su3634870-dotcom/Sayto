package com.sayto.gtastudio.core.localization

import androidx.compose.runtime.staticCompositionLocalOf
import com.sayto.gtastudio.domain.models.ActivityStatus
import com.sayto.gtastudio.domain.models.AppLanguage
import com.sayto.gtastudio.domain.models.CharacterFileStatus
import com.sayto.gtastudio.domain.models.CompatibilityVerdict
import com.sayto.gtastudio.domain.models.ConflictResolution
import com.sayto.gtastudio.domain.models.DiagnosticStatus
import com.sayto.gtastudio.domain.models.EngineHealthStatus
import com.sayto.gtastudio.domain.models.ExplorerFilter
import com.sayto.gtastudio.domain.models.GtaFileCategory
import com.sayto.gtastudio.domain.models.ModCategory
import com.sayto.gtastudio.domain.models.ModInstallOverallStatus
import com.sayto.gtastudio.domain.models.ModTargetRoute
import com.sayto.gtastudio.domain.models.RequiredFileStatus
import com.sayto.gtastudio.domain.models.StudioModule
import com.sayto.gtastudio.domain.models.WorkspaceStatus
import com.sayto.gtastudio.features.validation.ValidationItemStatus

interface AppStrings {
    val language: AppLanguage
    val appTitle: String
    val appSubtitle: String
    val versionTag: String
    val navDashboard: String
    val navVehicles: String
    val navTextures: String
    val navArchives: String
    val navMore: String
    val openModule: String
    val backLabel: String
    val closeLabel: String
    val settingsTitle: String
    val diagnosticsTitle: String
    val moreModulesTitle: String
    val moreModulesSubtitle: String

    // Workspace & Dashboard
    val workspaceStatusTitle: String
    val workspaceNoFolder: String
    val workspaceFolderSelected: String
    val workspaceAccessUnavailable: String
    val workspaceRequiresVerification: String
    val selectGameFolder: String
    val changeFolder: String
    val reopenFolder: String
    val removeWorkspace: String
    val verifyWorkspace: String
    val safRestrictionNote: String
    val gameInfoTitle: String
    val folderNameLabel: String
    val detectedPackageLabel: String
    val detectedFilesLabel: String
    val accessStatusLabel: String
    val readWriteLabel: String
    val readOnlyLabel: String
    val noAccessLabel: String
    val notAnalyzedMessage: String
    val packageUnknown: String
    val foldersCountFormat: (Int, Int) -> String
    val modLoaderDetected: String
    val modLoaderNotDetected: String
    val modulesGridTitle: String
    val quickActionsTitle: String
    val browseGameFiles: String
    val openArchiveManager: String
    val openRecentProjects: String
    val recentActivityTitle: String
    val recentActivityEmpty: String
    val recentProjectsEmpty: String
    val browseFolderEmpty: String
    val workspaceBrowserTitle: String
    val navigateUp: String
    val awaitingEngineBadge: String
    val stageOneReadyBadge: String

    // Modules
    val vehicleStudioTitle: String
    val vehicleStudioDesc: String
    val characterStudioTitle: String
    val characterStudioDesc: String
    val textureStudioTitle: String
    val textureStudioDesc: String
    val audioStudioTitle: String
    val audioStudioDesc: String
    val archiveManagerTitle: String
    val archiveManagerDesc: String
    val modManagerTitle: String
    val modManagerDesc: String

    // Vehicle Studio
    val importModel: String
    val loadCompanionTxd: String
    val recentVehicleModels: String
    val noModelLoadedTitle: String
    val noModelLoadedDesc: String
    val fileInfoPanelTitle: String
    val modelInfoPanelTitle: String
    val viewportPlaceholderTitle: String
    val viewportPlaceholderDesc: String
    val futureEditingToolsTitle: String
    val fileNameField: String
    val fileSizeField: String
    val fileExtensionField: String
    val fileLastModifiedField: String
    val vehicleToolsList: List<String>

    // Character Studio
    val selectCharacterFile: String
    val characterSidePanelTitle: String
    val characterPreviewTitle: String
    val characterToolbarTitle: String
    val characterStatusNoLoaded: String
    val characterStatusSelected: String
    val characterStatusParsed: String
    val characterStatusUnsupported: String
    val characterStatusRenderingUnavailable: String
    val characterPlannedList: List<String>

    // Texture Studio
    val importImageOrTxd: String
    val exportImageAction: String
    val replaceTextureAction: String
    val searchTexturesHint: String
    val textureListTitle: String
    val texturePreviewTitle: String
    val textureInfoTitle: String
    val textureDimensionsLabel: String
    val textureEmptyTitle: String
    val textureEmptyDesc: String
    val txdDecoderNotice: String
    val textureExportSuccess: String
    val textureExportUnavailable: String

    // Audio Studio
    val importAudioFile: String
    val exportAudioAction: String
    val audioBrowserTitle: String
    val audioPlaybackTitle: String
    val audioInfoTitle: String
    val supportedAudioFormatsTitle: String
    val playLabel: String
    val pauseLabel: String
    val stopLabel: String
    val volumeLabel: String
    val audioEmptyTitle: String
    val audioEmptyDesc: String
    val audioBankAwaitingEngine: String
    val audioPlannedList: List<String>

    // Archive Manager
    val selectArchiveFile: String
    val archiveInfoTitle: String
    val archiveEntryListTitle: String
    val searchArchiveHint: String
    val filterAll: String
    val extractAction: String
    val importAction: String
    val replaceAction: String
    val exportAction: String
    val archiveEngineNotice: String
    val archiveHeaderHexLabel: String
    val archiveEmptyTitle: String
    val archiveEmptyDesc: String

    // Mod Manager
    val browseModFolder: String
    val chooseDestinationFolder: String
    val installMethodTitle: String
    val methodAutoModLoader: String
    val methodManualDestination: String
    val modPreviewTitle: String
    val sourceFilesLabel: String
    val destinationLabel: String
    val potentialConflictsLabel: String
    val compatibilityWarningsLabel: String
    val executeInstallDisabledLabel: String
    val modEngineNotice: String
    val modEmptyTitle: String
    val modEmptyDesc: String

    // Settings
    val settingsLanguageSection: String
    val arabicLabel: String
    val englishLabel: String
    val settingsAppearanceSection: String
    val darkLuxuryThemeLabel: String
    val darkLuxuryThemeDesc: String
    val compactDashboardLabel: String
    val settingsWorkspaceSection: String
    val autoVerifyLabel: String
    val confirmOverwriteLabel: String
    val fileAssociationsSection: String
    val assocDffLabel: String
    val assocTxdLabel: String
    val assocImgLabel: String
    val assocAudioLabel: String
    val recentActivityMgmtSection: String
    val clearRecentActivity: String
    val clearRecentProjects: String
    val clearedNotice: String
    val openDiagnosticsAction: String

    // Diagnostics & About
    val diagOverviewTitle: String
    val diagLastScanLabel: String
    val diagNeverScanned: String
    val diagGameCompatTitle: String
    val diagFolderPermTitle: String
    val diagStorageTitle: String
    val diagRequiredFilesTitle: String
    val diagWarningsErrorsTitle: String
    val diagAboutTitle: String
    val diagRunButton: String
    val diagRecheckPermsButton: String
    val diagRefreshStorageButton: String
    val diagCopyReportButton: String
    val diagCopiedSuccess: String
    val diagStatusPassed: String
    val diagStatusWarning: String
    val diagStatusFailed: String
    val diagStatusUnknown: String
    val diagCompatCompatible: String
    val diagCompatUnsupported: String
    val diagCompatUnknown: String
    val diagFileFound: String
    val diagFileMissing: String
    val diagFileNotAccessible: String
    val diagTotalStorageLabel: String
    val diagAvailableStorageLabel: String
    val diagReadPermLabel: String
    val diagWritePermLabel: String
    val diagPersistedGrantLabel: String
    val diagYes: String
    val diagNo: String
    val diagTargetDeviceLabel: String
    val diagAndroidVersionLabel: String
    val diagAbiLabel: String
    val diagTargetGameLabel: String
    val diagAppVersionLabel: String

    // GTA File Tree Explorer
    val explorerTitle: String
    val explorerSubtitle: String
    val explorerSearchHint: String
    val explorerIncludeSubdirs: String
    val explorerRefresh: String
    val explorerCountsFormat: (Int, Int) -> String
    val explorerReadOnlyBanner: String
    val explorerNoWorkspaceTitle: String
    val explorerNoWorkspaceDesc: String
    val explorerDetailsTitle: String
    val explorerOpenContainingFolder: String
    val explorerTextPreviewTitle: String
    val explorerTextTruncatedNote: String
    val explorerBinaryMetadataOnlyNote: String
    val explorerImgV2Detected: String
    val explorerHeaderBytesLabel: String
    val explorerPathLabel: String
    val explorerCategoryLabel: String

    // Stage 2: 3D Viewport, RenderWare DFF, TXD, IMG, Audio & Engine Diagnostics
    val viewportZoomIn: String
    val viewportZoomOut: String
    val viewportCenterCamera: String
    val viewportFitBounds: String
    val viewportResetCamera: String
    val viewportWireframe: String
    val viewportMaterials: String
    val viewportLighting: String
    val viewportGrid: String
    val viewportAxes: String
    val nativeGeometryUnsupportedTitle: String
    val noRenderableGeometryTitle: String
    val diagOpenGlUnsupported: String
    val transformEditorTitle: String
    val translateLabel: String
    val rotateLabel: String
    val scaleLabel: String
    val applyTransformLabel: String
    val centerModelLabel: String
    val materialEditorTitle: String
    val textureNameLabel: String
    val assignColorLabel: String
    val assignTextureLabel: String
    val exportValidatedDffLabel: String
    val dffExportSuccess: String
    val unsavedChangesBadge: String
    val geometryPartsTitle: String
    val framesHierarchyTitle: String
    val skinningBadge: String
    val characterStage3RigNote: String
    val txdDictionarySummaryTitle: String
    val comparisonTitle: String
    val currentTextureLabel: String
    val replacementTextureLabel: String
    val addTextureAction: String
    val renameTextureAction: String
    val removeTextureAction: String
    val exportTxdAction: String
    val txdExportSuccess: String
    val archiveRebuildAction: String
    val archiveAddEntryAction: String
    val archiveRemoveAction: String
    val archivePendingEditsLabel: String
    val archiveRebuildSuccess: String
    val archiveExtractSuccess: String
    val archiveVersionLabel: String
    val archiveEntryCountLabel: String
    val audioSampleRateLabel: String
    val audioChannelsLabel: String
    val audioBitrateLabel: String
    val audioMimeLabel: String
    val audioValidationLabel: String
    val exportAsWavAction: String
    val audioWavExportSuccess: String
    val openInVehicleStudio: String
    val openInCharacterStudio: String
    val openInTextureStudio: String
    val openInArchiveManager: String
    val openInAudioStudio: String
    val diagEnginesSectionTitle: String
    val engineStatusWorking: String
    val engineStatusPartial: String
    val engineStatusUnsupported: String
    val engineStatusError: String
    val engineStatusNotTested: String

    // Stage 3: Mod Installation Engine, Vehicle Assistant, Library, Diagnostics & Device Validation
    val diagStage3SectionTitle: String
    val diagTestResultLabel: String
    val diagSuggestedActionLabel: String
    val modTabImportAnalyze: String
    val modTabPreviewInstall: String
    val modTabVehicleAssistant: String
    val modTabLibraryHistory: String
    val importZipModButton: String
    val importModFilesButton: String
    val modAnalysisSummaryTitle: String
    val modCategoryLabel: String
    val modSupportedCountLabel: String
    val modUnsupportedCountLabel: String
    val modEstimatedSizeLabel: String
    val modDependenciesTitle: String
    val modConfigDiffsTitle: String
    val modExecuteInstallButton: String
    val modCancelOperationButton: String
    val modClearBatchButton: String
    val modConflictTitle: String
    val modConflictOverwriteAll: String
    val modConflictSkipAll: String
    val modConflictActionOverwrite: String
    val modConflictActionSkip: String
    val modConflictActionCancel: String
    val modConflictPendingNotice: String
    val modInstallResultTitle: String
    val modStagingCleanedNote: String
    val modVehicleAssistantTitle: String
    val modVehicleAssistantEmpty: String
    val modVehicleDisplayNameLabel: String
    val modVehicleMatchedSlotLabel: String
    val modVehicleMissingAssetsLabel: String
    val modVehicleAmbiguousNotice: String
    val modVehicleChooseSlotLabel: String
    val modVehicleConfirmedBadge: String
    val modLibraryTitle: String
    val modLibraryEmpty: String
    val modHistoryTitle: String
    val modHistoryEmpty: String
    val modSearchHint: String
    val modSortNewest: String
    val modSortName: String
    val modClearHistoryButton: String
    val sendToModManagerAction: String
    val sendTxdToModManagerAction: String
    val installAudioInModManagerAction: String
    val deviceValidationTitle: String
    val deviceValidationSubtitle: String
    val deviceValidationHonestyNotice: String
    val runAutomatedChecksLabel: String
    val exportValidationReportLabel: String
    val automatedChecksSectionTitle: String
    val manualChecklistSectionTitle: String
    val validationNotesHint: String
    val validationPassedLabel: String
    val validationFailedLabel: String
    val validationPartialLabel: String
    val validationNotTestedLabel: String

    fun validationStatusLabel(status: ValidationItemStatus): String = when (status) {
        ValidationItemStatus.PASSED -> validationPassedLabel
        ValidationItemStatus.FAILED -> validationFailedLabel
        ValidationItemStatus.PARTIAL -> validationPartialLabel
        ValidationItemStatus.NOT_TESTED -> validationNotTestedLabel
    }

    fun modCategoryLabel(category: ModCategory): String = when (language) {
        AppLanguage.ARABIC -> when (category) {
            ModCategory.VEHICLE -> "مركبة"
            ModCategory.CHARACTER -> "شخصية"
            ModCategory.TEXTURE -> "أنسجة"
            ModCategory.AUDIO -> "صوتيات"
            ModCategory.CONFIG -> "إعدادات"
            ModCategory.ARCHIVE -> "أرشيف"
            ModCategory.MIXED -> "مختلط"
            ModCategory.UNKNOWN -> "غير محدد"
        }
        AppLanguage.ENGLISH -> when (category) {
            ModCategory.VEHICLE -> "Vehicle"
            ModCategory.CHARACTER -> "Character"
            ModCategory.TEXTURE -> "Texture"
            ModCategory.AUDIO -> "Audio"
            ModCategory.CONFIG -> "Config"
            ModCategory.ARCHIVE -> "Archive"
            ModCategory.MIXED -> "Mixed"
            ModCategory.UNKNOWN -> "Unknown"
        }
    }

    fun modTargetRouteLabel(route: ModTargetRoute): String = when (route) {
        ModTargetRoute.MODLOADER_FOLDER -> "modloader/"
        ModTargetRoute.GTA3_IMG_ARCHIVE -> "models/gta3.img/"
        ModTargetRoute.MODELS_DIR -> "models/"
        ModTargetRoute.DATA_DIR -> "data/"
        ModTargetRoute.TEXDB_DIR -> "texdb/"
        ModTargetRoute.AUDIO_DIR -> "audio/"
        ModTargetRoute.CUSTOM_SAF_DIR -> "Custom SAF"
    }

    fun modInstallStatusLabel(status: ModInstallOverallStatus): String = when (language) {
        AppLanguage.ARABIC -> when (status) {
            ModInstallOverallStatus.SUCCESS -> "نجح"
            ModInstallOverallStatus.PARTIAL -> "جزئي"
            ModInstallOverallStatus.FAILED -> "فشل"
            ModInstallOverallStatus.CANCELLED -> "ملغى"
        }
        AppLanguage.ENGLISH -> when (status) {
            ModInstallOverallStatus.SUCCESS -> "Success"
            ModInstallOverallStatus.PARTIAL -> "Partial"
            ModInstallOverallStatus.FAILED -> "Failed"
            ModInstallOverallStatus.CANCELLED -> "Cancelled"
        }
    }

    fun conflictResolutionLabel(res: ConflictResolution): String = when (res) {
        ConflictResolution.UNDECIDED -> if (language == AppLanguage.ARABIC) "يتطلب قراراً" else "Needs Choice"
        ConflictResolution.OVERWRITE -> modConflictActionOverwrite
        ConflictResolution.SKIP -> modConflictActionSkip
        ConflictResolution.CANCEL -> modConflictActionCancel
    }

    fun engineHealthStatusLabel(status: EngineHealthStatus): String = when (status) {
        EngineHealthStatus.WORKING -> engineStatusWorking
        EngineHealthStatus.PARTIALLY_WORKING -> engineStatusPartial
        EngineHealthStatus.UNSUPPORTED -> engineStatusUnsupported
        EngineHealthStatus.ERROR -> engineStatusError
        EngineHealthStatus.NOT_TESTED -> engineStatusNotTested
    }

    fun explorerFilterLabel(filter: ExplorerFilter): String = when (language) {
        AppLanguage.ARABIC -> when (filter) {
            ExplorerFilter.ALL -> "الكل"
            ExplorerFilter.MODELS_3D -> "نماذج 3D"
            ExplorerFilter.TEXTURES -> "الأنسجة"
            ExplorerFilter.ARCHIVES -> "الأرشيفات"
            ExplorerFilter.COLLISION -> "التصادم"
            ExplorerFilter.ANIMATIONS -> "الحركات"
            ExplorerFilter.CONFIGS -> "الإعدادات"
            ExplorerFilter.AUDIO -> "الصوتيات"
            ExplorerFilter.FOLDERS -> "المجلدات"
        }
        AppLanguage.ENGLISH -> when (filter) {
            ExplorerFilter.ALL -> "All Files"
            ExplorerFilter.MODELS_3D -> "3D Models"
            ExplorerFilter.TEXTURES -> "Textures"
            ExplorerFilter.ARCHIVES -> "Archives"
            ExplorerFilter.COLLISION -> "Collision Files"
            ExplorerFilter.ANIMATIONS -> "Animations"
            ExplorerFilter.CONFIGS -> "Configuration Files"
            ExplorerFilter.AUDIO -> "Audio Files"
            ExplorerFilter.FOLDERS -> "Folders"
        }
    }

    fun fileCategoryLabel(category: GtaFileCategory): String = when (language) {
        AppLanguage.ARABIC -> when (category) {
            GtaFileCategory.FOLDER -> "مجلد"
            GtaFileCategory.MODEL_3D -> "نموذج ثلاثي الأبعاد (DFF)"
            GtaFileCategory.TEXTURE_DICTIONARY -> "قاموس أنسجة (TXD)"
            GtaFileCategory.IMAGE_TEXTURE -> "ملف صورة نسيج"
            GtaFileCategory.COLLISION -> "ملف تصادم (COL)"
            GtaFileCategory.ARCHIVE -> "أرشيف لعبة (IMG)"
            GtaFileCategory.ANIMATION -> "ملف حركة (IFP)"
            GtaFileCategory.ITEM_DEFINITION -> "تعريف عناصر (IDE)"
            GtaFileCategory.MAP_PLACEMENT -> "توزيع خريطة (IPL)"
            GtaFileCategory.GAME_DATA -> "بيانات لعبة (DAT)"
            GtaFileCategory.CONFIG -> "ملف إعدادات (CFG)"
            GtaFileCategory.AUDIO -> "ملف صوتي"
            GtaFileCategory.OTHER -> "ملف عام"
        }
        AppLanguage.ENGLISH -> when (category) {
            GtaFileCategory.FOLDER -> "Directory"
            GtaFileCategory.MODEL_3D -> "3D Model (DFF)"
            GtaFileCategory.TEXTURE_DICTIONARY -> "Texture Dictionary (TXD)"
            GtaFileCategory.IMAGE_TEXTURE -> "Texture Image"
            GtaFileCategory.COLLISION -> "Collision Model (COL)"
            GtaFileCategory.ARCHIVE -> "Game Archive (IMG)"
            GtaFileCategory.ANIMATION -> "Animation Archive (IFP)"
            GtaFileCategory.ITEM_DEFINITION -> "Item Definitions (IDE)"
            GtaFileCategory.MAP_PLACEMENT -> "Map Placement (IPL)"
            GtaFileCategory.GAME_DATA -> "Game Data (DAT)"
            GtaFileCategory.CONFIG -> "Configuration (CFG)"
            GtaFileCategory.AUDIO -> "Audio File"
            GtaFileCategory.OTHER -> "General File"
        }
    }

    fun workspaceStatusLabel(status: WorkspaceStatus): String = when (status) {
        WorkspaceStatus.NO_FOLDER_SELECTED -> workspaceNoFolder
        WorkspaceStatus.FOLDER_SELECTED -> workspaceFolderSelected
        WorkspaceStatus.ACCESS_UNAVAILABLE -> workspaceAccessUnavailable
        WorkspaceStatus.REQUIRES_VERIFICATION -> workspaceRequiresVerification
    }

    fun moduleTitle(module: StudioModule): String = when (module) {
        StudioModule.VEHICLE -> vehicleStudioTitle
        StudioModule.CHARACTER -> characterStudioTitle
        StudioModule.TEXTURE -> textureStudioTitle
        StudioModule.AUDIO -> audioStudioTitle
        StudioModule.ARCHIVE -> archiveManagerTitle
        StudioModule.MOD_MANAGER -> modManagerTitle
    }

    fun characterStatusLabel(status: CharacterFileStatus): String = when (status) {
        CharacterFileStatus.NO_CHARACTER_LOADED -> characterStatusNoLoaded
        CharacterFileStatus.FILE_SELECTED -> characterStatusSelected
        CharacterFileStatus.MODEL_PARSED -> characterStatusParsed
        CharacterFileStatus.FORMAT_UNSUPPORTED -> characterStatusUnsupported
        CharacterFileStatus.RENDERING_UNAVAILABLE -> characterStatusRenderingUnavailable
    }

    fun diagnosticStatusLabel(status: DiagnosticStatus): String = when (status) {
        DiagnosticStatus.PASSED -> diagStatusPassed
        DiagnosticStatus.WARNING -> diagStatusWarning
        DiagnosticStatus.FAILED -> diagStatusFailed
        DiagnosticStatus.UNKNOWN -> diagStatusUnknown
    }

    fun compatibilityVerdictLabel(verdict: CompatibilityVerdict): String = when (verdict) {
        CompatibilityVerdict.COMPATIBLE -> diagCompatCompatible
        CompatibilityVerdict.UNSUPPORTED -> diagCompatUnsupported
        CompatibilityVerdict.UNKNOWN -> diagCompatUnknown
    }

    fun requiredFileStatusLabel(status: RequiredFileStatus): String = when (status) {
        RequiredFileStatus.FOUND -> diagFileFound
        RequiredFileStatus.MISSING -> diagFileMissing
        RequiredFileStatus.NOT_ACCESSIBLE -> diagFileNotAccessible
    }

    fun activityActionLabel(actionKey: String): String = when (language) {
        AppLanguage.ARABIC -> when (actionKey) {
            "workspace_selected" -> "تحديد مجلد اللعبة"
            "workspace_verified" -> "التحقق من مساحة العمل"
            "workspace_removed" -> "إزالة مساحة العمل"
            "vehicle_file_selected" -> "تحديد ملف مركبة"
            "character_file_selected" -> "تحديد ملف شخصية"
            "texture_imported" -> "معاينة ملف نسيج"
            "texture_exported" -> "تصدير صورة"
            "audio_loaded" -> "تحميل ملف صوتي"
            "archive_inspected" -> "فحص ترويسة أرشيف"
            "mod_folder_scanned" -> "فحص مجلد تعديل"
            "diagnostics_run" -> "تشغيل فحص التشخيص"
            "language_changed" -> "تغيير لغة الواجهة"
            else -> actionKey
        }
        AppLanguage.ENGLISH -> when (actionKey) {
            "workspace_selected" -> "Game folder selected"
            "workspace_verified" -> "Workspace verified"
            "workspace_removed" -> "Workspace removed"
            "vehicle_file_selected" -> "Vehicle file selected"
            "character_file_selected" -> "Character file selected"
            "texture_imported" -> "Texture file inspected"
            "texture_exported" -> "Image exported"
            "audio_loaded" -> "Audio file loaded"
            "archive_inspected" -> "Archive header inspected"
            "mod_folder_scanned" -> "Mod folder scanned"
            "diagnostics_run" -> "Diagnostics scan completed"
            "language_changed" -> "Interface language updated"
            else -> actionKey
        }
    }

    fun activityStatusLabel(status: ActivityStatus): String = when (language) {
        AppLanguage.ARABIC -> when (status) {
            ActivityStatus.SUCCESS -> "نجاح"
            ActivityStatus.INFO -> "معلومات"
            ActivityStatus.WARNING -> "تنبيه"
            ActivityStatus.ERROR -> "خطأ"
            ActivityStatus.AWAITING_ENGINE -> "بانتظار المحرك"
        }
        AppLanguage.ENGLISH -> when (status) {
            ActivityStatus.SUCCESS -> "Success"
            ActivityStatus.INFO -> "Info"
            ActivityStatus.WARNING -> "Warning"
            ActivityStatus.ERROR -> "Error"
            ActivityStatus.AWAITING_ENGINE -> "Awaiting Engine"
        }
    }
}

object ArabicStrings : AppStrings {
    override val language = AppLanguage.ARABIC
    override val appTitle = "SAYTO GTA Studio"
    override val appSubtitle = "محطة تعديل GTA San Andreas"
    override val versionTag = "v0.1.0"
    override val navDashboard = "الرئيسية"
    override val navVehicles = "المركبات"
    override val navTextures = "الأنسجة"
    override val navArchives = "الأرشيف"
    override val navMore = "المزيد"
    override val openModule = "فتح"
    override val backLabel = "رجوع"
    override val closeLabel = "إغلاق"
    override val settingsTitle = "الإعدادات"
    override val diagnosticsTitle = "فاحص الحالة والتشخيص"
    override val moreModulesTitle = "أدوات الاستوديو الإضافية"
    override val moreModulesSubtitle = "الوصول السريع إلى الوحدات المتبقية والتشخيص"

    override val workspaceStatusTitle = "حالة مساحة العمل"
    override val workspaceNoFolder = "لم يتم تحديد مجلد لعبة"
    override val workspaceFolderSelected = "تم تحديد مجلد اللعبة"
    override val workspaceAccessUnavailable = "الوصول إلى المجلد غير متاح"
    override val workspaceRequiresVerification = "مساحة العمل تتطلب التحقق"
    override val selectGameFolder = "تحديد مجلد اللعبة"
    override val changeFolder = "تغيير المجلد"
    override val reopenFolder = "تصفح المجلد"
    override val removeWorkspace = "إزالة مساحة العمل"
    override val verifyWorkspace = "التحقق من الوصول"
    override val safRestrictionNote = "يستخدم التطبيق إطار وصول التخزين الرسمي في أندرويد. قد تقيّد بعض الأجهزة الوصول المباشر إلى Android/data أو Android/obb؛ يمكنك اختيار أي مجلد متاح أو مجلد تعديلات مخصص."
    override val gameInfoTitle = "معلومات اللعبة المكتشفة"
    override val folderNameLabel = "اسم المجلد"
    override val detectedPackageLabel = "الحزمة المكتشفة"
    override val detectedFilesLabel = "الملفات والعناصر"
    override val accessStatusLabel = "حالة الوصول"
    override val readWriteLabel = "قراءة وكتابة"
    override val readOnlyLabel = "قراءة فقط"
    override val noAccessLabel = "غير متاح"
    override val notAnalyzedMessage = "لم يتم تحليل مجلد اللعبة بعد. حدد مجلد GTA San Andreas لعرض البيانات الحقيقية."
    override val packageUnknown = "غير محددة من المسار"
    override val foldersCountFormat: (Int, Int) -> String = { dirs, files -> "$dirs مجلد • $files ملف" }
    override val modLoaderDetected = "تم رصد مجلد modloader"
    override val modLoaderNotDetected = "لم يتم رصد مجلد modloader"
    override val modulesGridTitle = "وحدات الاستوديو"
    override val quickActionsTitle = "إجراءات سريعة"
    override val browseGameFiles = "تصفح ملفات اللعبة"
    override val openArchiveManager = "فتح مدير الأرشيف"
    override val openRecentProjects = "المشاريع الأخيرة"
    override val recentActivityTitle = "النشاط الأخير"
    override val recentActivityEmpty = "لا يوجد نشاط مسجل بعد. ستظهر هنا العمليات الفعلية عند تحديد مجلد أو فتح ملف."
    override val recentProjectsEmpty = "لم يتم فتح أي ملفات أو مشاريع حديثاً."
    override val browseFolderEmpty = "هذا المجلد فارغ أو لا يحتوي على عناصر مرئية."
    override val workspaceBrowserTitle = "متصفح مساحة العمل"
    override val navigateUp = "المستوى الأعلى"
    override val awaitingEngineBadge = "بانتظار المرحلة 2"
    override val stageOneReadyBadge = "نشط"

    override val vehicleStudioTitle = "استوديو المركبات"
    override val vehicleStudioDesc = "فحص وتعديل مجسمات المركبات DFF وTXD"
    override val characterStudioTitle = "استوديو الشخصيات"
    override val characterStudioDesc = "معاينة شخصيات CJ وهياكل العظام والملابس"
    override val textureStudioTitle = "استوديو الأنسجة"
    override val textureStudioDesc = "تصفح صور PNG وJPG وملفات TXD"
    override val audioStudioTitle = "استوديو الصوتيات"
    override val audioStudioDesc = "تشغيل WAV وMP3 وOGG وإدارة الصوت"
    override val archiveManagerTitle = "مدير الأرشيف"
    override val archiveManagerDesc = "فحص أرشيفات IMG مثل gta3.img"
    override val modManagerTitle = "مدير التعديلات"
    override val modManagerDesc = "تجهيز التعديلات عبر ModLoader أو يدوياً"

    override val importModel = "استيراد نموذج DFF"
    override val loadCompanionTxd = "ربط ملف TXD"
    override val recentVehicleModels = "النماذج الأخيرة"
    override val noModelLoadedTitle = "لم يتم تحميل أي نموذج مركبة"
    override val noModelLoadedDesc = "اختر ملف DFF من جهازك لقراءة بياناته الأساسية. العرض ثلاثي الأبعاد سيتصل بمحرك RenderWare في المرحلة الثانية."
    override val fileInfoPanelTitle = "معلومات الملف"
    override val modelInfoPanelTitle = "معلومات النموذج"
    override val viewportPlaceholderTitle = "منطقة العرض ثلاثي الأبعاد"
    override val viewportPlaceholderDesc = "محرك العرض ثلاثي الأبعاد RenderWare DFF بانتظار التنفيذ في المرحلة الثانية. لن يتم عرض مجسمات وهمية."
    override val futureEditingToolsTitle = "أدوات التحرير المخططة"
    override val fileNameField = "اسم الملف"
    override val fileSizeField = "الحجم"
    override val fileExtensionField = "الامتداد"
    override val fileLastModifiedField = "آخر تعديل"
    override val vehicleToolsList = listOf(
        "تحميل DFF",
        "تحميل TXD",
        "تدوير النموذج",
        "تكبير وتحريك",
        "تحديد أجزاء الشبكة",
        "فحص الخامات",
        "تعديل إحداثيات UV",
        "استبدال الأنسجة",
        "تعديل الهندسة",
        "تصدير DFF"
    )

    override val selectCharacterFile = "اختيار ملف شخصية"
    override val characterSidePanelTitle = "بيانات ملف الشخصية والأجزاء"
    override val characterPreviewTitle = "منطقة معاينة الشخصية"
    override val characterToolbarTitle = "شريط أدوات التحرير المستقبلي"
    override val characterStatusNoLoaded = "لم يتم تحميل شخصية"
    override val characterStatusSelected = "تم تحديد ملف الشخصية"
    override val characterStatusParsed = "تم تحليل النموذج بنجاح"
    override val characterStatusUnsupported = "صيغة الملف غير مدعومة كملف شخصية"
    override val characterStatusRenderingUnavailable = "عرض النموذج ثلاثي الأبعاد غير متاح حالياً"
    override val characterPlannedList = listOf(
        "تحميل نموذج CJ",
        "معاينة DFF",
        "فحص أجزاء الجسم",
        "تعديل الرأس والوجه",
        "استبدال الملابس",
        "فحص الهيكل والعظام",
        "تعديل الترابط Skinning",
        "معاينة الحركة"
    )

    override val importImageOrTxd = "استيراد صورة أو TXD"
    override val exportImageAction = "تصدير صورة"
    override val replaceTextureAction = "استبدال النسيج"
    override val searchTexturesHint = "بحث في الأنسجة المحملة..."
    override val textureListTitle = "قائمة الأنسجة"
    override val texturePreviewTitle = "معاينة النسيج المحدد"
    override val textureInfoTitle = "معلومات النسيج"
    override val textureDimensionsLabel = "الأبعاد"
    override val textureEmptyTitle = "لا توجد أنسجة محددة"
    override val textureEmptyDesc = "يمكنك استيراد صور PNG أو JPG أو BMP لمعاينتها فعلياً مع أبعادها الحقيقية، أو اختيار ملف TXD للفحص الأولي."
    override val txdDecoderNotice = "محرك فك ترميز TXD وDDS الكامل بانتظار المرحلة الثانية؛ في هذه المرحلة يتم فحص بيانات الملف فقط دون ادعاء فك ضغط TXD."
    override val textureExportSuccess = "تم تصدير نسخة من الصورة بنجاح."
    override val textureExportUnavailable = "التصدير متاح حالياً لملفات الصور القياسية فقط."

    override val importAudioFile = "استيراد ملف صوتي"
    override val exportAudioAction = "تصدير"
    override val audioBrowserTitle = "متصفح الصوتيات"
    override val audioPlaybackTitle = "عناصر التحكم بالتشغيل"
    override val audioInfoTitle = "معلومات الملف الصوتي"
    override val supportedAudioFormatsTitle = "الصيغ المدعومة والمخططة"
    override val playLabel = "تشغيل"
    override val pauseLabel = "إيقاف مؤقت"
    override val stopLabel = "إيقاف"
    override val volumeLabel = "مستوى الصوت"
    override val audioEmptyTitle = "لم يتم تحميل ملف صوتي"
    override val audioEmptyDesc = "اختر ملف WAV أو MP3 أو OGG لتشغيله فعلياً عبر مشغل أندرويد الأصلي."
    override val audioBankAwaitingEngine = "ملفات OSW وIDX وبنوك صوت GTA SA بانتظار محرك الصوتيات المخصص في المراحل القادمة."
    override val audioPlannedList = listOf(
        "استبدال موسيقى الراديو",
        "استبدال المؤثرات الصوتية",
        "تعديل أصوات المركبات",
        "تعديل أصوات المشاة",
        "إدارة بنوك OSW وIDX"
    )

    override val selectArchiveFile = "اختيار ملف أرشيف IMG"
    override val archiveInfoTitle = "معلومات الأرشيف"
    override val archiveEntryListTitle = "قائمة مدخلات الأرشيف"
    override val searchArchiveHint = "بحث في المدخلات..."
    override val filterAll = "الكل"
    override val extractAction = "استخراج"
    override val importAction = "استيراد"
    override val replaceAction = "استبدال"
    override val exportAction = "تصدير"
    override val archiveEngineNotice = "محرك قراءة وتعديل أرشيفات IMG (مثل gta3.img) قيد التجهيز للمرحلة الثانية. جميع إجراءات التعديل معطلة حالياً لحماية ملفات اللعبة."
    override val archiveHeaderHexLabel = "ترويسة الملف (Hex)"
    override val archiveEmptyTitle = "لم يتم اختيار ملف أرشيف"
    override val archiveEmptyDesc = "اختر ملف IMG أو OBB لقراءة اسمه وحجمه وترويسته الثنائية بأمان دون تحميل الأرشيف الكامل في الذاكرة."

    override val browseModFolder = "تصفح مجلد التعديل"
    override val chooseDestinationFolder = "اختيار مجلد الوجهة"
    override val installMethodTitle = "طريقة التثبيت"
    override val methodAutoModLoader = "الطريقة أ: تثبيت تلقائي في ModLoader"
    override val methodManualDestination = "الطريقة ب: تثبيت يدوي في وجهة مختارة"
    override val modPreviewTitle = "معاينة خطة التثبيت"
    override val sourceFilesLabel = "الملفات المصدرية"
    override val destinationLabel = "الوجهة المستهدفة"
    override val potentialConflictsLabel = "التعارضات المحتملة"
    override val compatibilityWarningsLabel = "تحذيرات التوافق"
    override val executeInstallDisabledLabel = "تنفيذ التثبيت (بانتظار المرحلة 2)"
    override val modEngineNotice = "في هذه المرحلة الأولى يتم بناء معاينة آمنة للملفات والتعارضات فقط دون تعديل أو استبدال أي ملفات لعبة."
    override val modEmptyTitle = "لم يتم تحديد مجلد تعديل"
    override val modEmptyDesc = "حدد مجلد التعديل لفحص ملفاته ومقارنتها مع مساحة العمل قبل تنفيذ أي تثبيت مستقبلي."

    override val settingsLanguageSection = "اللغة والواجهة"
    override val arabicLabel = "العربية (RTL)"
    override val englishLabel = "English (LTR)"
    override val settingsAppearanceSection = "المظهر الفاخر"
    override val darkLuxuryThemeLabel = "السمة الداكنة الفاخرة"
    override val darkLuxuryThemeDesc = "أسود فحمي مع أزرق كهربائي وسماوي (الوضع الافتراضي)"
    override val compactDashboardLabel = "عرض مضغوط للوحة التحكم"
    override val settingsWorkspaceSection = "مساحة العمل والأمان"
    override val autoVerifyLabel = "التحقق من مساحة العمل عند التشغيل"
    override val confirmOverwriteLabel = "تأكيد إجباري قبل استبدال أي ملف"
    override val fileAssociationsSection = "تفضيلات ارتباط الصيغ"
    override val assocDffLabel = "ربط ملفات DFF باستوديو المركبات"
    override val assocTxdLabel = "ربط ملفات TXD باستوديو الأنسجة"
    override val assocImgLabel = "ربط ملفات IMG بمدير الأرشيف"
    override val assocAudioLabel = "ربط WAV/MP3/OGG باستوديو الصوتيات"
    override val recentActivityMgmtSection = "إدارة السجل المحلي"
    override val clearRecentActivity = "مسح سجل النشاط"
    override val clearRecentProjects = "مسح المشاريع الأخيرة"
    override val clearedNotice = "تم مسح السجل المحلي."
    override val openDiagnosticsAction = "فتح فاحص الحالة والتشخيص"

    override val diagOverviewTitle = "ملخص فاحص الحالة والتشخيص"
    override val diagLastScanLabel = "آخر فحص تشخيصي"
    override val diagNeverScanned = "لم يُجرَ فحص بعد"
    override val diagGameCompatTitle = "أ. توافق إصدار اللعبة والمعمارية"
    override val diagFolderPermTitle = "ب. صلاحيات الوصول إلى مجلد اللعبة"
    override val diagStorageTitle = "ج. توفر مساحة التخزين"
    override val diagRequiredFilesTitle = "د. الملفات والمجلدات المطلوبة"
    override val diagWarningsErrorsTitle = "التنبيهات والأخطاء المكتشفة"
    override val diagAboutTitle = "حول التطبيق وبيئة التشغيل"
    override val diagRunButton = "تشغيل التشخيص"
    override val diagRecheckPermsButton = "إعادة فحص الصلاحيات"
    override val diagRefreshStorageButton = "تحديث التخزين"
    override val diagCopyReportButton = "نسخ التقرير"
    override val diagCopiedSuccess = "تم نسخ تقرير التشخيص إلى الحافظة."
    override val diagStatusPassed = "ناجح"
    override val diagStatusWarning = "تحذير"
    override val diagStatusFailed = "فشل"
    override val diagStatusUnknown = "غير معروف"
    override val diagCompatCompatible = "متوافق"
    override val diagCompatUnsupported = "غير مدعوم"
    override val diagCompatUnknown = "غير معروف"
    override val diagFileFound = "موجود"
    override val diagFileMissing = "مفقود"
    override val diagFileNotAccessible = "غير متاح"
    override val diagTotalStorageLabel = "إجمالي المساحة"
    override val diagAvailableStorageLabel = "المساحة المتاحة"
    override val diagReadPermLabel = "صلاحية القراءة"
    override val diagWritePermLabel = "صلاحية الكتابة الآمنة"
    override val diagPersistedGrantLabel = "إذن SAF الدائم"
    override val diagYes = "نعم"
    override val diagNo = "لا"
    override val diagTargetDeviceLabel = "الجهاز المستهدف"
    override val diagAndroidVersionLabel = "نظام أندرويد"
    override val diagAbiLabel = "معمارية المعالج"
    override val diagTargetGameLabel = "اللعبة المستهدفة"
    override val diagAppVersionLabel = "إصدار التطبيق"

    override val explorerTitle = "مستكشف ملفات GTA"
    override val explorerSubtitle = "تصفح شجرة ملفات مساحة العمل للقراءة فقط"
    override val explorerSearchHint = "ابحث بالاسم أو الامتداد..."
    override val explorerIncludeSubdirs = "تضمين المجلدات الفرعية"
    override val explorerRefresh = "تحديث"
    override val explorerCountsFormat: (Int, Int) -> String = { dirs, files -> "$dirs مجلد • $files ملف" }
    override val explorerReadOnlyBanner = "وضع الاستكشاف للقراءة فقط: لن يتم تعديل أو حذف أو نقل أي ملف من ملفات اللعبة."
    override val explorerNoWorkspaceTitle = "لا توجد مساحة عمل محددة"
    override val explorerNoWorkspaceDesc = "حدد مجلد GTA San Andreas عبر إطار وصول التخزين لاستعراض المجلدات والملفات الفعلية على جهازك."
    override val explorerDetailsTitle = "تفاصيل وفحص الملف"
    override val explorerOpenContainingFolder = "فتح المجلد الحاوي"
    override val explorerTextPreviewTitle = "معاينة النص (قراءة فقط)"
    override val explorerTextTruncatedNote = "تم عرض الجزء الأول من الملف حفاظاً على الذاكرة."
    override val explorerBinaryMetadataOnlyNote = "ملف ثنائي: يتوفر فحص البيانات الوصفية والترويسة فقط في هذه المرحلة الأولى دون ادعاء العرض أو فك الترميز."
    override val explorerImgV2Detected = "تم رصد ترويسة أرشيف IMG v2 (VER2)"
    override val explorerHeaderBytesLabel = "بايتات الترويسة"
    override val explorerPathLabel = "المسار"
    override val explorerCategoryLabel = "الفئة"

    override val viewportZoomIn = "تكبير"
    override val viewportZoomOut = "تصغير"
    override val viewportCenterCamera = "توسيط الكاميرا"
    override val viewportFitBounds = "ملاءمة النموذج"
    override val viewportResetCamera = "إعادة ضبط الكاميرا"
    override val viewportWireframe = "شبكة"
    override val viewportMaterials = "خامات"
    override val viewportLighting = "إضاءة"
    override val viewportGrid = "أرضية"
    override val viewportAxes = "محاور"
    override val nativeGeometryUnsupportedTitle = "هندسة أصلية مقيدة للمنصة"
    override val noRenderableGeometryTitle = "لا توجد مثلثات قابلة للعرض"
    override val diagOpenGlUnsupported = "يتطلب العرض ثلاثي الأبعاد دعم OpenGL ES 2.0 على الأقل."
    override val transformEditorTitle = "محرر التحويلات الهندسية"
    override val translateLabel = "إزاحة (X / Y / Z)"
    override val rotateLabel = "تدوير (درجة)"
    override val scaleLabel = "تغيير الحجم (X / Y / Z)"
    override val applyTransformLabel = "تطبيق التحويل"
    override val centerModelLabel = "توسيط المجسم"
    override val materialEditorTitle = "محرر الخامات ومرجع النسيج"
    override val textureNameLabel = "اسم النسيج"
    override val assignColorLabel = "تعيين لون الخامة"
    override val assignTextureLabel = "تحديث النسيج"
    override val exportValidatedDffLabel = "تصدير DFF بعد التحقق"
    override val dffExportSuccess = "تم تصدير نموذج DFF والتحقق من سلامة كتل RenderWare."
    override val unsavedChangesBadge = "تعديلات غير محفوظة"
    override val geometryPartsTitle = "الأجزاء والهندسة"
    override val framesHierarchyTitle = "تسلسل الإطارات والعظام (HAnim / SkinPLG)"
    override val skinningBadge = "SkinPLG"
    override val characterStage3RigNote = "تم تحليل الإطارات والعظام؛ تحرير الحركات والربط الكامل يتبع المرحلة 3."
    override val txdDictionarySummaryTitle = "قاموس الأنسجة TXD"
    override val comparisonTitle = "مقارنة النسيج الحالي بالبديل"
    override val currentTextureLabel = "الحالي"
    override val replacementTextureLabel = "البديل"
    override val addTextureAction = "إضافة نسيج"
    override val renameTextureAction = "إعادة تسمية"
    override val removeTextureAction = "حذف"
    override val exportTxdAction = "تصدير TXD"
    override val txdExportSuccess = "تم بناء ملف TXD وتصديره والتحقق من إعادة قراءته."
    override val archiveRebuildAction = "بناء وتصدير IMG"
    override val archiveAddEntryAction = "إضافة ملف"
    override val archiveRemoveAction = "إزالة"
    override val archivePendingEditsLabel = "تعديلات معلقة في الانتظار"
    override val archiveRebuildSuccess = "تم بناء أرشيف IMG v2 وتصديره والتحقق من فهرسه بالكامل."
    override val archiveExtractSuccess = "تم استخراج المدخل من الأرشيف بنجاح."
    override val archiveVersionLabel = "صيغة الأرشيف"
    override val archiveEntryCountLabel = "عدد المدخلات"
    override val audioSampleRateLabel = "معدل العينة"
    override val audioChannelsLabel = "القنوات"
    override val audioBitrateLabel = "معدل البت"
    override val audioMimeLabel = "نوع الوسائط"
    override val audioValidationLabel = "حالة التحقق"
    override val exportAsWavAction = "تحويل وتصدير WAV"
    override val audioWavExportSuccess = "تم تحويل الصوت وتصديره كملف WAV PCM بنجاح."
    override val openInVehicleStudio = "فتح في استوديو المركبات"
    override val openInCharacterStudio = "فتح في استوديو الشخصيات"
    override val openInTextureStudio = "فتح في استوديو الأنسجة"
    override val openInArchiveManager = "فتح في مدير الأرشيف"
    override val openInAudioStudio = "فتح في استوديو الصوتيات"
    override val diagEnginesSectionTitle = "هـ. فحص جاهزية محركات المرحلة الثانية"
    override val engineStatusWorking = "يعمل"
    override val engineStatusPartial = "يعمل جزئياً"
    override val engineStatusUnsupported = "غير مدعوم"
    override val engineStatusError = "خطأ"
    override val engineStatusNotTested = "لم يُختبر"

    override val diagStage3SectionTitle = "و. جاهزية نظام التثبيت (المرحلة الثالثة)"
    override val diagTestResultLabel = "نتيجة الاختبار"
    override val diagSuggestedActionLabel = "الإجراء المقترح"
    override val modTabImportAnalyze = "استيراد وتحليل"
    override val modTabPreviewInstall = "معاينة وتثبيت"
    override val modTabVehicleAssistant = "مساعد المركبات"
    override val modTabLibraryHistory = "المكتبة والسجل"
    override val importZipModButton = "استيراد أرشيف ZIP"
    override val importModFilesButton = "استيراد ملفات"
    override val modAnalysisSummaryTitle = "تقرير تحليل المود"
    override val modCategoryLabel = "فئة المود"
    override val modSupportedCountLabel = "ملفات مدعومة"
    override val modUnsupportedCountLabel = "ملفات غير مدعومة"
    override val modEstimatedSizeLabel = "الحجم المقدر"
    override val modDependenciesTitle = "فحص الاعتماديات والتوافق"
    override val modConfigDiffsTitle = "فروقات ملفات الإعدادات"
    override val modExecuteInstallButton = "تثبيت المود الآن"
    override val modCancelOperationButton = "إلغاء العملية"
    override val modClearBatchButton = "تفريغ الدفعة"
    override val modConflictTitle = "تعارضات الملفات (يتطلب تأكيدك)"
    override val modConflictOverwriteAll = "استبدال الكل"
    override val modConflictSkipAll = "تخطي المتعارض"
    override val modConflictActionOverwrite = "استبدال"
    override val modConflictActionSkip = "تخطي"
    override val modConflictActionCancel = "إلغاء التثبيت"
    override val modConflictPendingNotice = "لا يتم الاستبدال تلقائياً أبداً: اختر قراراً لكل ملف متعارض قبل التثبيت."
    override val modInstallResultTitle = "نتيجة التثبيت الفعلي"
    override val modStagingCleanedNote = "تم تنظيف ملفات التجهيز المؤقتة بأمان."
    override val modVehicleAssistantTitle = "مساعد استبدال المركبات (vehicles.ide)"
    override val modVehicleAssistantEmpty = "استورد مود مركبة (.dff / .txd) لمطابقته مع vehicles.ide بدون تخمين غير آمن."
    override val modVehicleDisplayNameLabel = "اسم المود"
    override val modVehicleMatchedSlotLabel = "خانات GTA المطابقة"
    override val modVehicleMissingAssetsLabel = "ملفات ناقصة"
    override val modVehicleAmbiguousNotice = "يوجد أكثر من مرشح أو لم تتم مطابقة خانة واضحة: يرجى اختيار الخانة يدوياً وتأكيدها."
    override val modVehicleChooseSlotLabel = "اختيار وتأكيد خانة المركبة المستهدفة"
    override val modVehicleConfirmedBadge = "تم تأكيد الخانة"
    override val modLibraryTitle = "مكتبة المودات المثبتة"
    override val modLibraryEmpty = "لا توجد مودات مسجلة في المكتبة بعد."
    override val modHistoryTitle = "سجل التثبيت والتقارير"
    override val modHistoryEmpty = "لا توجد عمليات تثبيت مسجلة بعد."
    override val modSearchHint = "ابحث في المكتبة والسجل..."
    override val modSortNewest = "الأحدث"
    override val modSortName = "الاسم"
    override val modClearHistoryButton = "مسح السجل"
    override val sendToModManagerAction = "إرسال إلى مدير المودات"
    override val sendTxdToModManagerAction = "تجهيز TXD للتثبيت"
    override val installAudioInModManagerAction = "تثبيت الصوت عبر مدير المودات"
    override val deviceValidationTitle = "التحقق على الجهاز (Galaxy A34)"
    override val deviceValidationSubtitle = "فصل الاختبارات الآلية عن قائمة التحقق اليدوية على الجهاز الفعلي"
    override val deviceValidationHonestyNotice = "مهم: لا يتم تعليم فحوصات الشاشة ثلاثية الأبعاد أو MediaCodec الفعلي كناجحة من بيئة البناء؛ اختبرها على جهاز Galaxy A34 وحدد النتيجة بصدق."
    override val runAutomatedChecksLabel = "تشغيل الفحوصات الآلية"
    override val exportValidationReportLabel = "نسخ تقرير التحقق"
    override val automatedChecksSectionTitle = "فحوصات وقت التشغيل الآلية"
    override val manualChecklistSectionTitle = "قائمة التحقق اليدوي على الجهاز الفعلي"
    override val validationNotesHint = "ملاحظات الاختبار (اختياري)"
    override val validationPassedLabel = "ناجح"
    override val validationFailedLabel = "فشل"
    override val validationPartialLabel = "جزئي"
    override val validationNotTestedLabel = "لم يُختبر"
}

object EnglishStrings : AppStrings {
    override val language = AppLanguage.ENGLISH
    override val appTitle = "SAYTO GTA Studio"
    override val appSubtitle = "GTA San Andreas Modding Workstation"
    override val versionTag = "v0.1.0"
    override val navDashboard = "Dashboard"
    override val navVehicles = "Vehicles"
    override val navTextures = "Textures"
    override val navArchives = "Archives"
    override val navMore = "More"
    override val openModule = "Open"
    override val backLabel = "Back"
    override val closeLabel = "Close"
    override val settingsTitle = "Settings"
    override val diagnosticsTitle = "Diagnostic Status Checker"
    override val moreModulesTitle = "Additional Studio Tools"
    override val moreModulesSubtitle = "Access remaining modding workspaces and diagnostics"

    override val workspaceStatusTitle = "Workspace Status"
    override val workspaceNoFolder = "No game folder selected"
    override val workspaceFolderSelected = "Game folder selected"
    override val workspaceAccessUnavailable = "Folder access unavailable"
    override val workspaceRequiresVerification = "Workspace requires verification"
    override val selectGameFolder = "Select Game Folder"
    override val changeFolder = "Change Folder"
    override val reopenFolder = "Browse Folder"
    override val removeWorkspace = "Remove Workspace"
    override val verifyWorkspace = "Verify Access"
    override val safRestrictionNote = "Uses Android Storage Access Framework. Some devices restrict Android/data or Android/obb directly; you can choose any accessible game or mod workspace directory."
    override val gameInfoTitle = "Game Information"
    override val folderNameLabel = "Folder Name"
    override val detectedPackageLabel = "Detected Package"
    override val detectedFilesLabel = "Detected Files"
    override val accessStatusLabel = "Access Status"
    override val readWriteLabel = "Read & Write"
    override val readOnlyLabel = "Read Only"
    override val noAccessLabel = "Unavailable"
    override val notAnalyzedMessage = "The game folder has not been analyzed yet. Select a GTA San Andreas workspace folder to inspect real files."
    override val packageUnknown = "Not identified from URI"
    override val foldersCountFormat: (Int, Int) -> String = { dirs, files -> "$dirs folders • $files files" }
    override val modLoaderDetected = "modloader directory detected"
    override val modLoaderNotDetected = "modloader directory not detected"
    override val modulesGridTitle = "Studio Modules"
    override val quickActionsTitle = "Quick Actions"
    override val browseGameFiles = "Browse Game Files"
    override val openArchiveManager = "Open Archive Manager"
    override val openRecentProjects = "Recent Projects"
    override val recentActivityTitle = "Recent Activity"
    override val recentActivityEmpty = "No recorded actions yet. Real folder selections and file inspections will appear here."
    override val recentProjectsEmpty = "No files or projects have been opened recently."
    override val browseFolderEmpty = "This folder is empty or exposes no readable entries."
    override val workspaceBrowserTitle = "Workspace File Browser"
    override val navigateUp = "Up One Level"
    override val awaitingEngineBadge = "Stage 2 Pending"
    override val stageOneReadyBadge = "Active"

    override val vehicleStudioTitle = "Vehicle Studio"
    override val vehicleStudioDesc = "Inspect and prepare vehicle DFF and TXD assets"
    override val characterStudioTitle = "Character Studio"
    override val characterStudioDesc = "CJ, skins, bone skeletons, and outfit inspection"
    override val textureStudioTitle = "Texture Studio"
    override val textureStudioDesc = "Preview PNG, JPG, BMP and inspect TXD files"
    override val audioStudioTitle = "Audio Studio"
    override val audioStudioDesc = "Play WAV, MP3, OGG and manage game audio"
    override val archiveManagerTitle = "Archive Manager"
    override val archiveManagerDesc = "Inspect GTA IMG archives such as gta3.img"
    override val modManagerTitle = "Mod Manager"
    override val modManagerDesc = "Prepare ModLoader or manual mod installations"

    override val importModel = "Import DFF Model"
    override val loadCompanionTxd = "Link TXD File"
    override val recentVehicleModels = "Recent Vehicle Models"
    override val noModelLoadedTitle = "No vehicle model loaded"
    override val noModelLoadedDesc = "Select a local DFF file to inspect its file metadata. Real-time 3D viewport rendering will connect to the RenderWare engine in Stage 2."
    override val fileInfoPanelTitle = "File Information"
    override val modelInfoPanelTitle = "Model Information"
    override val viewportPlaceholderTitle = "3D Viewport Placeholder"
    override val viewportPlaceholderDesc = "RenderWare DFF 3D rendering engine is awaiting Stage 2 implementation. No synthetic 3D preview is shown."
    override val futureEditingToolsTitle = "Planned 3D Editing Tools"
    override val fileNameField = "File Name"
    override val fileSizeField = "Size"
    override val fileExtensionField = "Extension"
    override val fileLastModifiedField = "Last Modified"
    override val vehicleToolsList = listOf(
        "Load DFF",
        "Load TXD",
        "Rotate Model",
        "Zoom & Pan",
        "Select Mesh Parts",
        "Inspect Materials",
        "Edit UV Coordinates",
        "Replace Textures",
        "Modify Geometry",
        "Export DFF"
    )

    override val selectCharacterFile = "Select Character File"
    override val characterSidePanelTitle = "Character Info & Model Parts"
    override val characterPreviewTitle = "Character Preview Area"
    override val characterToolbarTitle = "Future Character Editing Toolbar"
    override val characterStatusNoLoaded = "No character loaded"
    override val characterStatusSelected = "Character file selected"
    override val characterStatusParsed = "Model parsed successfully"
    override val characterStatusUnsupported = "Model format unsupported"
    override val characterStatusRenderingUnavailable = "Model rendering unavailable"
    override val characterPlannedList = listOf(
        "Load CJ Model",
        "DFF Preview",
        "Body-Part Inspection",
        "Head & Face Editing",
        "Clothing Replacement",
        "Skeleton & Bone Edit",
        "Skinning Inspection",
        "Animation Preview"
    )

    override val importImageOrTxd = "Import Image or TXD"
    override val exportImageAction = "Export Image"
    override val replaceTextureAction = "Replace Texture"
    override val searchTexturesHint = "Search loaded textures..."
    override val textureListTitle = "Texture List"
    override val texturePreviewTitle = "Selected Texture Preview"
    override val textureInfoTitle = "Texture Information"
    override val textureDimensionsLabel = "Dimensions"
    override val textureEmptyTitle = "No textures loaded"
    override val textureEmptyDesc = "Import PNG, JPG, or BMP images for real Android preview and pixel dimensions, or select a TXD file for metadata inspection."
    override val txdDecoderNotice = "Full TXD and DDS decoding awaits Stage 2; Stage 1 only displays truthful file metadata without claiming TXD decoding."
    override val textureExportSuccess = "Image copy exported successfully."
    override val textureExportUnavailable = "Export is currently available for standard decoded image files only."

    override val importAudioFile = "Import Audio File"
    override val exportAudioAction = "Export"
    override val audioBrowserTitle = "Audio File Browser"
    override val audioPlaybackTitle = "Playback Controls"
    override val audioInfoTitle = "Audio File Information"
    override val supportedAudioFormatsTitle = "Supported & Planned Formats"
    override val playLabel = "Play"
    override val pauseLabel = "Pause"
    override val stopLabel = "Stop"
    override val volumeLabel = "Volume"
    override val audioEmptyTitle = "No audio file loaded"
    override val audioEmptyDesc = "Select a local WAV, MP3, or OGG file for real playback via Android's native MediaPlayer."
    override val audioBankAwaitingEngine = "GTA SA OSW, IDX, and audio archive banks await the dedicated audio engine in upcoming stages."
    override val audioPlannedList = listOf(
        "Radio Music Replacement",
        "SFX Replacement",
        "Vehicle Sound Replacement",
        "Pedestrian Sound Replacement",
        "OSW & IDX Archive Engine"
    )

    override val selectArchiveFile = "Select IMG Archive"
    override val archiveInfoTitle = "Archive Information"
    override val archiveEntryListTitle = "Archive Directory Entries"
    override val searchArchiveHint = "Search archive entries..."
    override val filterAll = "All"
    override val extractAction = "Extract"
    override val importAction = "Import"
    override val replaceAction = "Replace"
    override val exportAction = "Export"
    override val archiveEngineNotice = "The IMG archive engine (e.g., gta3.img) awaits Stage 2 implementation and testing. Modification actions remain disabled to protect game files."
    override val archiveHeaderHexLabel = "File Header (Hex)"
    override val archiveEmptyTitle = "No archive selected"
    override val archiveEmptyDesc = "Select an IMG or OBB archive to safely inspect its name, size, and binary header without loading the entire file into memory."

    override val browseModFolder = "Browse Mod Folder"
    override val chooseDestinationFolder = "Select Destination Folder"
    override val installMethodTitle = "Installation Method"
    override val methodAutoModLoader = "Method A: Automatic ModLoader Directory"
    override val methodManualDestination = "Method B: Manual Destination Directory"
    override val modPreviewTitle = "Installation Preview Plan"
    override val sourceFilesLabel = "Source Files"
    override val destinationLabel = "Target Destination"
    override val potentialConflictsLabel = "Potential Conflicts"
    override val compatibilityWarningsLabel = "Compatibility Warnings"
    override val executeInstallDisabledLabel = "Execute Install (Stage 2 Pending)"
    override val modEngineNotice = "Stage 1 prepares the source, destination, and conflict preview structure without modifying or overwriting any game files."
    override val modEmptyTitle = "No mod folder selected"
    override val modEmptyDesc = "Browse a mod folder via SAF to inspect its files and prepare a conflict preview before future installation."

    override val settingsLanguageSection = "Language & Layout"
    override val arabicLabel = "العربية (RTL)"
    override val englishLabel = "English (LTR)"
    override val settingsAppearanceSection = "Dark Luxury Theme"
    override val darkLuxuryThemeLabel = "Dark Luxury Interface"
    override val darkLuxuryThemeDesc = "Deep charcoal black with electric blue & cyan accents"
    override val compactDashboardLabel = "Compact Dashboard Module Cards"
    override val settingsWorkspaceSection = "Workspace & Safety"
    override val autoVerifyLabel = "Auto-verify workspace on launch"
    override val confirmOverwriteLabel = "Require confirmation before file replacement"
    override val fileAssociationsSection = "File Association Preferences"
    override val assocDffLabel = "Associate DFF files with Vehicle Studio"
    override val assocTxdLabel = "Associate TXD files with Texture Studio"
    override val assocImgLabel = "Associate IMG archives with Archive Manager"
    override val assocAudioLabel = "Associate WAV/MP3/OGG with Audio Studio"
    override val recentActivityMgmtSection = "Local History Management"
    override val clearRecentActivity = "Clear Recent Activity"
    override val clearRecentProjects = "Clear Recent Projects"
    override val clearedNotice = "Local history cleared."
    override val openDiagnosticsAction = "Open Diagnostic Status Checker"

    override val diagOverviewTitle = "Diagnostic Status Checker"
    override val diagLastScanLabel = "Last Diagnostic Scan"
    override val diagNeverScanned = "Not scanned yet"
    override val diagGameCompatTitle = "A. Game Version & Architecture Compatibility"
    override val diagFolderPermTitle = "B. Game Folder Permissions (SAF)"
    override val diagStorageTitle = "C. Internal Storage Availability"
    override val diagRequiredFilesTitle = "D. Required Game Files & Folders"
    override val diagWarningsErrorsTitle = "Diagnostic Warnings & Errors"
    override val diagAboutTitle = "About & Target Environment"
    override val diagRunButton = "Run Diagnostics"
    override val diagRecheckPermsButton = "Recheck Permissions"
    override val diagRefreshStorageButton = "Refresh Storage"
    override val diagCopyReportButton = "Copy Diagnostic Report"
    override val diagCopiedSuccess = "Diagnostic report copied to clipboard."
    override val diagStatusPassed = "Passed"
    override val diagStatusWarning = "Warning"
    override val diagStatusFailed = "Failed"
    override val diagStatusUnknown = "Unknown"
    override val diagCompatCompatible = "Compatible"
    override val diagCompatUnsupported = "Unsupported"
    override val diagCompatUnknown = "Unknown"
    override val diagFileFound = "Found"
    override val diagFileMissing = "Missing"
    override val diagFileNotAccessible = "Not Accessible"
    override val diagTotalStorageLabel = "Total Storage"
    override val diagAvailableStorageLabel = "Available Storage"
    override val diagReadPermLabel = "Read Access"
    override val diagWritePermLabel = "Safe Write Probe"
    override val diagPersistedGrantLabel = "Persisted SAF Grant"
    override val diagYes = "Yes"
    override val diagNo = "No"
    override val diagTargetDeviceLabel = "Target Device"
    override val diagAndroidVersionLabel = "Android Version"
    override val diagAbiLabel = "CPU ABI"
    override val diagTargetGameLabel = "Target Game"
    override val diagAppVersionLabel = "App Version"

    override val explorerTitle = "GTA File Tree Explorer"
    override val explorerSubtitle = "Read-only SAF workspace browser & metadata inspector"
    override val explorerSearchHint = "Search by name or extension..."
    override val explorerIncludeSubdirs = "Include subdirectories"
    override val explorerRefresh = "Refresh"
    override val explorerCountsFormat: (Int, Int) -> String = { dirs, files -> "$dirs folders • $files files" }
    override val explorerReadOnlyBanner = "Read-only explorer mode: original GTA files are never modified, deleted, renamed, or overwritten."
    override val explorerNoWorkspaceTitle = "No workspace folder selected"
    override val explorerNoWorkspaceDesc = "Select your GTA San Andreas workspace folder via SAF to inspect real directories and files on your device."
    override val explorerDetailsTitle = "File Inspection Details"
    override val explorerOpenContainingFolder = "Open Containing Folder"
    override val explorerTextPreviewTitle = "Text Preview (Read-Only)"
    override val explorerTextTruncatedNote = "Preview capped to protect memory on large files."
    override val explorerBinaryMetadataOnlyNote = "Binary GTA format: only metadata and header inspection are available in Stage 1 without claiming 3D or texture rendering."
    override val explorerImgV2Detected = "IMG v2 archive signature detected (VER2)"
    override val explorerHeaderBytesLabel = "Header Bytes"
    override val explorerPathLabel = "Path"
    override val explorerCategoryLabel = "Category"

    override val viewportZoomIn = "Zoom In"
    override val viewportZoomOut = "Zoom Out"
    override val viewportCenterCamera = "Center Camera"
    override val viewportFitBounds = "Fit Model"
    override val viewportResetCamera = "Reset Camera"
    override val viewportWireframe = "Wireframe"
    override val viewportMaterials = "Materials"
    override val viewportLighting = "Lighting"
    override val viewportGrid = "Grid"
    override val viewportAxes = "Axes"
    override val nativeGeometryUnsupportedTitle = "Platform-Native Geometry (Read-Only)"
    override val noRenderableGeometryTitle = "No Renderable Mesh Triangles"
    override val diagOpenGlUnsupported = "3D viewport rendering requires OpenGL ES 2.0 or higher."
    override val transformEditorTitle = "Transform & Geometry Editor"
    override val translateLabel = "Translate (X / Y / Z)"
    override val rotateLabel = "Rotate Euler (deg)"
    override val scaleLabel = "Scale (X / Y / Z)"
    override val applyTransformLabel = "Apply Transform"
    override val centerModelLabel = "Center Model"
    override val materialEditorTitle = "Material & Texture Assignment"
    override val textureNameLabel = "Texture Ref"
    override val assignColorLabel = "Set Material Color"
    override val assignTextureLabel = "Update Texture Ref"
    override val exportValidatedDffLabel = "Export Validated DFF"
    override val dffExportSuccess = "DFF exported and verified with round-trip RenderWare read-back."
    override val unsavedChangesBadge = "Unsaved Edits"
    override val geometryPartsTitle = "Geometries & Mesh Parts"
    override val framesHierarchyTitle = "Frames & HAnim / SkinPLG Hierarchy"
    override val skinningBadge = "SkinPLG"
    override val characterStage3RigNote = "Frames and bones inspected honestly; full skeletal rigging & IFP animation authoring arrive in Stage 3."
    override val txdDictionarySummaryTitle = "TXD Texture Dictionary"
    override val comparisonTitle = "Current vs Replacement Comparison"
    override val currentTextureLabel = "Current"
    override val replacementTextureLabel = "Replacement"
    override val addTextureAction = "Add Texture"
    override val renameTextureAction = "Rename"
    override val removeTextureAction = "Remove"
    override val exportTxdAction = "Export TXD"
    override val txdExportSuccess = "TXD dictionary compiled, exported, and re-read verified."
    override val archiveRebuildAction = "Rebuild & Export IMG"
    override val archiveAddEntryAction = "Add Entry"
    override val archiveRemoveAction = "Remove"
    override val archivePendingEditsLabel = "Pending Archive Edits"
    override val archiveRebuildSuccess = "IMG v2 archive rebuilt, exported, and verified cleanly."
    override val archiveExtractSuccess = "Archive entry extracted successfully."
    override val archiveVersionLabel = "Archive Version"
    override val archiveEntryCountLabel = "Total Entries"
    override val audioSampleRateLabel = "Sample Rate"
    override val audioChannelsLabel = "Channels"
    override val audioBitrateLabel = "Bitrate"
    override val audioMimeLabel = "Audio MIME"
    override val audioValidationLabel = "Validation Status"
    override val exportAsWavAction = "Convert & Export WAV"
    override val audioWavExportSuccess = "Audio decoded to PCM and exported as RIFF WAV."
    override val openInVehicleStudio = "Open in Vehicle Studio"
    override val openInCharacterStudio = "Open in Character Studio"
    override val openInTextureStudio = "Open in Texture Studio"
    override val openInArchiveManager = "Open in Archive Manager"
    override val openInAudioStudio = "Open in Audio Studio"
    override val diagEnginesSectionTitle = "E. Stage 2 Engine Diagnostics"
    override val engineStatusWorking = "Working"
    override val engineStatusPartial = "Partially Working"
    override val engineStatusUnsupported = "Unsupported"
    override val engineStatusError = "Error"
    override val engineStatusNotTested = "Not Tested"

    override val diagStage3SectionTitle = "F. Stage 3 System & Installer Readiness"
    override val diagTestResultLabel = "Test Result"
    override val diagSuggestedActionLabel = "Suggested Action"
    override val modTabImportAnalyze = "Import & Analyze"
    override val modTabPreviewInstall = "Preview & Install"
    override val modTabVehicleAssistant = "Vehicle Slots"
    override val modTabLibraryHistory = "Library & History"
    override val importZipModButton = "Import ZIP Archive"
    override val importModFilesButton = "Import Files"
    override val modAnalysisSummaryTitle = "Mod Analysis Report"
    override val modCategoryLabel = "Detected Category"
    override val modSupportedCountLabel = "Supported Files"
    override val modUnsupportedCountLabel = "Unsupported Files"
    override val modEstimatedSizeLabel = "Estimated Size"
    override val modDependenciesTitle = "Dependency & Integrity Checks"
    override val modConfigDiffsTitle = "Configuration File Diffs"
    override val modExecuteInstallButton = "Install Mod"
    override val modCancelOperationButton = "Cancel Operation"
    override val modClearBatchButton = "Clear Batch"
    override val modConflictTitle = "File Conflicts (Confirmation Required)"
    override val modConflictOverwriteAll = "Overwrite All"
    override val modConflictSkipAll = "Skip Conflicting"
    override val modConflictActionOverwrite = "Overwrite"
    override val modConflictActionSkip = "Skip"
    override val modConflictActionCancel = "Cancel Install"
    override val modConflictPendingNotice = "Silent overwrites and auto-backups are disabled: resolve every conflicting file before installing."
    override val modInstallResultTitle = "Installation Outcome Report"
    override val modStagingCleanedNote = "Temporary extraction staging cleaned up."
    override val modVehicleAssistantTitle = "Vehicle Replacement Assistant (vehicles.ide)"
    override val modVehicleAssistantEmpty = "Import a vehicle mod (.dff / .txd) to match against vehicles.ide without unsafe brand guessing."
    override val modVehicleDisplayNameLabel = "Mod Display Name"
    override val modVehicleMatchedSlotLabel = "Matched GTA Slot"
    override val modVehicleMissingAssetsLabel = "Missing Assets"
    override val modVehicleAmbiguousNotice = "Ambiguous or unmatched target slot: select and explicitly confirm the GTA SA vehicle slot below."
    override val modVehicleChooseSlotLabel = "Select & Confirm Target GTA Slot"
    override val modVehicleConfirmedBadge = "Slot Confirmed"
    override val modLibraryTitle = "Mod Library"
    override val modLibraryEmpty = "No mods recorded in library yet."
    override val modHistoryTitle = "Installation History & Reports"
    override val modHistoryEmpty = "No installations executed yet."
    override val modSearchHint = "Search mod library & history..."
    override val modSortNewest = "Newest"
    override val modSortName = "Name"
    override val modClearHistoryButton = "Clear History"
    override val sendToModManagerAction = "Send to Mod Manager"
    override val sendTxdToModManagerAction = "Prepare TXD in Mod Manager"
    override val installAudioInModManagerAction = "Install Audio via Mod Manager"
    override val deviceValidationTitle = "Device Validation (Galaxy A34)"
    override val deviceValidationSubtitle = "Separates automated runtime checks from physical-device verification"
    override val deviceValidationHonestyNotice = "Honesty guard: GPU rendering and hardware MediaCodec tests cannot run in headless builds and remain NOT_TESTED until verified on your Samsung Galaxy A34."
    override val runAutomatedChecksLabel = "Run Automated Checks"
    override val exportValidationReportLabel = "Copy Validation Report"
    override val automatedChecksSectionTitle = "Automated Runtime Checks"
    override val manualChecklistSectionTitle = "Physical Device Manual Checklist"
    override val validationNotesHint = "Verification notes (optional)"
    override val validationPassedLabel = "Passed"
    override val validationFailedLabel = "Failed"
    override val validationPartialLabel = "Partial"
    override val validationNotTestedLabel = "Not Tested"
}

val LocalAppStrings = staticCompositionLocalOf<AppStrings> { ArabicStrings }
