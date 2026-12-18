package com.sayto.gtastudio.core.di

import android.content.Context
import com.sayto.gtastudio.core.navigation.StudioLaunchCoordinator
import com.sayto.gtastudio.data.history.RoomActivityHistoryRepository
import com.sayto.gtastudio.data.history.SaytoDatabase
import com.sayto.gtastudio.data.history.UltimateStudioRepository
import com.sayto.gtastudio.data.preferences.DataStorePreferencesRepository
import com.sayto.gtastudio.data.workspace.SafWorkspaceRepository
import com.sayto.gtastudio.domain.repositories.ActivityHistoryRepository
import com.sayto.gtastudio.domain.repositories.PreferencesRepository
import com.sayto.gtastudio.domain.repositories.WorkspaceRepository
import com.sayto.gtastudio.engine.audio.AudioMetadataInspector
import com.sayto.gtastudio.engine.audio.RealAudioConversionEngine
import com.sayto.gtastudio.engine.diagnostics.EngineSelfTester
import com.sayto.gtastudio.engine.img.RealGameArchiveEngine
import com.sayto.gtastudio.engine.img.RealImgArchiveReader
import com.sayto.gtastudio.engine.img.RealImgArchiveWriter
import com.sayto.gtastudio.engine.renderware.dff.RealDffReader
import com.sayto.gtastudio.engine.renderware.dff.RealDffWriter
import com.sayto.gtastudio.engine.renderware.txd.RealTxdReader
import com.sayto.gtastudio.engine.renderware.txd.RealTxdWriter
import com.sayto.gtastudio.engine.scene3d.RealRenderWareEngine
import com.sayto.gtastudio.engine.textures.TextureCodecImpl
import com.sayto.gtastudio.data.history.RoomModLibraryRepository
import com.sayto.gtastudio.domain.repositories.ModLibraryRepository
import com.sayto.gtastudio.engine.mods.DestinationMapper
import com.sayto.gtastudio.engine.mods.ModAnalyzer
import com.sayto.gtastudio.engine.mods.ModInstaller
import com.sayto.gtastudio.engine.mods.ModResourceInspector
import com.sayto.gtastudio.engine.mods.ZipModImporter
import com.sayto.gtastudio.engine.transfer.VehicleTransferExecutor
import com.sayto.gtastudio.engine.transfer.VehicleTransferScanner
import com.sayto.gtastudio.engine.validation.AdvancedModValidator
import com.sayto.gtastudio.features.validation.DeviceValidationRunner
import com.sayto.gtastudio.storage.documentpicker.SafDocumentHelper
import com.sayto.gtastudio.storage.permissions.UriPermissionManager
import com.sayto.gtastudio.storage.workspaceaccess.WorkspaceIdentifier

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val preferencesRepository: PreferencesRepository by lazy {
        DataStorePreferencesRepository(appContext)
    }

    private val database: SaytoDatabase by lazy {
        SaytoDatabase.getInstance(appContext)
    }

    val activityHistoryRepository: ActivityHistoryRepository by lazy {
        RoomActivityHistoryRepository(database.activityDao())
    }

    val modLibraryRepository: ModLibraryRepository by lazy {
        RoomModLibraryRepository(database.modLibraryDao())
    }

    val ultimateStudioRepository: UltimateStudioRepository by lazy {
        UltimateStudioRepository(database.ultimateStudioDao())
    }

    val uriPermissionManager: UriPermissionManager by lazy {
        UriPermissionManager(appContext)
    }

    val safDocumentHelper: SafDocumentHelper by lazy {
        SafDocumentHelper(appContext)
    }

    val workspaceIdentifier: WorkspaceIdentifier by lazy {
        WorkspaceIdentifier(appContext, safDocumentHelper)
    }

    // Stage 2 Real Processing Engines
    val dffReader: RealDffReader by lazy {
        RealDffReader(appContext)
    }

    val dffWriter: RealDffWriter by lazy {
        RealDffWriter(appContext, dffReader)
    }

    val renderWareEngine: RealRenderWareEngine by lazy {
        RealRenderWareEngine(appContext, dffReader)
    }

    val txdReader: RealTxdReader by lazy {
        RealTxdReader(appContext)
    }

    val txdWriter: RealTxdWriter by lazy {
        RealTxdWriter(appContext, txdReader)
    }

    val textureCodec: TextureCodecImpl by lazy {
        TextureCodecImpl(appContext)
    }

    val imgArchiveReader: RealImgArchiveReader by lazy {
        RealImgArchiveReader(appContext)
    }

    val imgArchiveWriter: RealImgArchiveWriter by lazy {
        RealImgArchiveWriter(appContext, imgArchiveReader)
    }

    val gameArchiveEngine: RealGameArchiveEngine by lazy {
        RealGameArchiveEngine(imgArchiveReader, imgArchiveWriter)
    }

    val audioMetadataInspector: AudioMetadataInspector by lazy {
        AudioMetadataInspector(appContext)
    }

    val audioConversionEngine: RealAudioConversionEngine by lazy {
        RealAudioConversionEngine(appContext)
    }

    // Stage 3 Mod Installation & Validation Engines
    val modResourceInspector: ModResourceInspector by lazy {
        ModResourceInspector(appContext, dffReader, txdReader)
    }

    val zipModImporter: ZipModImporter by lazy {
        ZipModImporter(appContext, modResourceInspector, safDocumentHelper)
    }

    val modAnalyzer: ModAnalyzer by lazy {
        ModAnalyzer(appContext, safDocumentHelper)
    }

    val destinationMapper: DestinationMapper by lazy {
        DestinationMapper(safDocumentHelper)
    }

    val modInstaller: ModInstaller by lazy {
        ModInstaller(appContext, safDocumentHelper, zipModImporter, imgArchiveReader, imgArchiveWriter)
    }

    val deviceValidationRunner: DeviceValidationRunner by lazy {
        DeviceValidationRunner(appContext, safDocumentHelper, imgArchiveReader, imgArchiveWriter)
    }

    val vehicleTransferScanner: VehicleTransferScanner by lazy {
        VehicleTransferScanner(appContext, safDocumentHelper, imgArchiveReader)
    }

    val vehicleTransferExecutor: VehicleTransferExecutor by lazy {
        VehicleTransferExecutor(appContext, safDocumentHelper, imgArchiveReader, imgArchiveWriter)
    }

    val advancedModValidator: AdvancedModValidator by lazy {
        AdvancedModValidator(appContext, dffReader, txdReader)
    }

    val engineSelfTester: EngineSelfTester by lazy {
        EngineSelfTester(
            context = appContext,
            dffReader = dffReader,
            dffWriter = dffWriter,
            txdReader = txdReader,
            txdWriter = txdWriter,
            imgReader = imgArchiveReader,
            imgWriter = imgArchiveWriter
        )
    }

    val studioLaunchCoordinator: StudioLaunchCoordinator by lazy {
        StudioLaunchCoordinator()
    }

    val workspaceRepository: WorkspaceRepository by lazy {
        SafWorkspaceRepository(
            context = appContext,
            preferencesRepository = preferencesRepository,
            permissionManager = uriPermissionManager,
            safHelper = safDocumentHelper,
            workspaceIdentifier = workspaceIdentifier,
            engineSelfTester = engineSelfTester,
            zipModImporter = zipModImporter,
            modAnalyzer = modAnalyzer,
            destinationMapper = destinationMapper
        )
    }
}
