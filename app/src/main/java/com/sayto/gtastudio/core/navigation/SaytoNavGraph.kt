package com.sayto.gtastudio.core.navigation

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Publish
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Workspaces
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.DirectionsCar
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.R
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.sayto.gtastudio.core.di.AppContainer
import com.sayto.gtastudio.core.localization.ArabicStrings
import com.sayto.gtastudio.core.localization.EnglishStrings
import com.sayto.gtastudio.core.localization.LocalAppStrings
import com.sayto.gtastudio.core.theme.SaytoColors
import com.sayto.gtastudio.core.theme.SaytoGtaStudioTheme
import com.sayto.gtastudio.domain.models.AppLanguage
import com.sayto.gtastudio.domain.models.AppSettingsState
import com.sayto.gtastudio.domain.models.StudioModule
import com.sayto.gtastudio.features.archive.ArchiveManagerScreen
import com.sayto.gtastudio.features.archive.ArchiveManagerViewModel
import com.sayto.gtastudio.features.audio.AudioStudioScreen
import com.sayto.gtastudio.features.audio.AudioStudioViewModel
import com.sayto.gtastudio.features.character.CharacterStudioScreen
import com.sayto.gtastudio.features.character.CharacterStudioViewModel
import com.sayto.gtastudio.features.dashboard.DashboardScreen
import com.sayto.gtastudio.features.dashboard.DashboardViewModel
import com.sayto.gtastudio.features.diagnostics.DiagnosticsScreen
import com.sayto.gtastudio.features.diagnostics.DiagnosticsViewModel
import com.sayto.gtastudio.features.explorer.FileExplorerScreen
import com.sayto.gtastudio.features.explorer.FileExplorerViewModel
import com.sayto.gtastudio.features.modmanager.ModManagerScreen
import com.sayto.gtastudio.features.modmanager.ModManagerViewModel
import com.sayto.gtastudio.features.settings.SettingsScreen
import com.sayto.gtastudio.features.settings.SettingsViewModel
import androidx.compose.material.icons.filled.PhoneAndroid
import com.sayto.gtastudio.features.texture.TextureStudioScreen
import com.sayto.gtastudio.features.texture.TextureStudioViewModel
import com.sayto.gtastudio.features.transfer.VehicleTransferScreen
import com.sayto.gtastudio.features.transfer.VehicleTransferViewModel
import com.sayto.gtastudio.features.validation.DeviceValidationScreen
import com.sayto.gtastudio.features.validation.DeviceValidationViewModel
import com.sayto.gtastudio.features.assets.AssetBrowserScreen
import com.sayto.gtastudio.features.assets.AssetBrowserViewModel
import com.sayto.gtastudio.features.batch.BatchEditorScreen
import com.sayto.gtastudio.features.batch.BatchEditorViewModel
import com.sayto.gtastudio.features.exportcenter.ExportCenterScreen
import com.sayto.gtastudio.features.exportcenter.ExportCenterViewModel
import com.sayto.gtastudio.features.projects.ProjectManagerScreen
import com.sayto.gtastudio.features.projects.ProjectManagerViewModel
import com.sayto.gtastudio.features.vehicle.VehicleStudioScreen
import com.sayto.gtastudio.features.vehicle.VehicleStudioViewModel
import com.sayto.gtastudio.features.world.WorldStudioScreen
import com.sayto.gtastudio.features.world.WorldStudioViewModel

private data class TopLevelNavItem(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SaytoGtaStudioApp(
    appContext: Context,
    container: AppContainer
) {
    val settings by container.preferencesRepository.settingsFlow.collectAsStateWithLifecycle(
        initialValue = AppSettingsState()
    )
    val isArabic = settings.language == AppLanguage.ARABIC
    val strings = if (isArabic) ArabicStrings else EnglishStrings
    val layoutDirection = if (isArabic) LayoutDirection.Rtl else LayoutDirection.Ltr

    CompositionLocalProvider(
        LocalAppStrings provides strings,
        LocalLayoutDirection provides layoutDirection
    ) {
        SaytoGtaStudioTheme(isArabic = isArabic) {
            val navController = rememberNavController()
            val navBackStackEntry by navController.currentBackStackEntryAsState()
            val currentDestination = navBackStackEntry?.destination
            val currentRoute = currentDestination?.route ?: Routes.ROUTE_DASHBOARD

            var showMoreSheet by remember { mutableStateOf(false) }

            val topLevelItems = listOf(
                TopLevelNavItem(
                    route = Routes.ROUTE_DASHBOARD,
                    label = strings.navDashboard,
                    selectedIcon = Icons.Filled.Dashboard,
                    unselectedIcon = Icons.Outlined.Dashboard,
                    testTag = "nav_dashboard"
                ),
                TopLevelNavItem(
                    route = Routes.ROUTE_VEHICLE_STUDIO,
                    label = strings.navVehicles,
                    selectedIcon = Icons.Filled.DirectionsCar,
                    unselectedIcon = Icons.Outlined.DirectionsCar,
                    testTag = "nav_vehicles"
                ),
                TopLevelNavItem(
                    route = Routes.ROUTE_TEXTURE_STUDIO,
                    label = strings.navTextures,
                    selectedIcon = Icons.Filled.Image,
                    unselectedIcon = Icons.Outlined.Image,
                    testTag = "nav_textures"
                ),
                TopLevelNavItem(
                    route = Routes.ROUTE_ARCHIVE_MANAGER,
                    label = strings.navArchives,
                    selectedIcon = Icons.Filled.Archive,
                    unselectedIcon = Icons.Outlined.Archive,
                    testTag = "nav_archives"
                )
            )

            val showPrimaryBar = currentRoute in topLevelItems.map { it.route }

            // Session-scoped ViewModels to preserve state cleanly across navigation tabs
            val dashboardViewModel: DashboardViewModel = viewModel(
                factory = DashboardViewModel.Factory(
                    container.workspaceRepository,
                    container.activityHistoryRepository,
                    container.preferencesRepository
                )
            )
            val fileExplorerViewModel: FileExplorerViewModel = viewModel(
                factory = FileExplorerViewModel.Factory(container.workspaceRepository)
            )

            BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                val useNavigationRail = maxWidth >= 600.dp

                // Supplied internal dark anime artwork with protective obsidian-violet contrast scrim
                Image(
                    painter = painterResource(id = R.drawable.sayto_internal_bg),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    SaytoColors.DeepCharcoal.copy(alpha = 0.78f),
                                    SaytoColors.DeepCharcoal.copy(alpha = 0.89f),
                                    SaytoColors.DeepCharcoal.copy(alpha = 0.95f)
                                )
                            )
                        )
                )

                Scaffold(
                    containerColor = Color.Transparent,
                    contentWindowInsets = WindowInsets.safeDrawing,
                    bottomBar = {
                        if (showPrimaryBar && !useNavigationRail) {
                            Surface(color = SaytoColors.CharcoalElevated) {
                                Column {
                                    HorizontalDivider(color = SaytoColors.SubtleBlueGreyBorder.copy(alpha = 0.7f))
                                    NavigationBar(
                                        containerColor = SaytoColors.CharcoalElevated,
                                        windowInsets = WindowInsets.navigationBars
                                    ) {
                                        topLevelItems.forEach { item ->
                                            val selected = currentDestination?.hierarchy?.any {
                                                it.route == item.route
                                            } == true
                                            NavigationBarItem(
                                                selected = selected,
                                                onClick = { navigateTopLevel(navController, item.route) },
                                                icon = {
                                                    Icon(
                                                        imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                                        contentDescription = item.label
                                                    )
                                                },
                                                label = {
                                                    Text(
                                                        text = item.label,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                },
                                                colors = NavigationBarItemDefaults.colors(
                                                    selectedIconColor = SaytoColors.CyanBlue,
                                                    selectedTextColor = SaytoColors.CyanBlue,
                                                    indicatorColor = SaytoColors.ElectricBlueMuted,
                                                    unselectedIconColor = SaytoColors.SoftGrey,
                                                    unselectedTextColor = SaytoColors.SoftGrey
                                                ),
                                                modifier = Modifier.testTag(item.testTag)
                                            )
                                        }
                                        NavigationBarItem(
                                            selected = showMoreSheet,
                                            onClick = { showMoreSheet = true },
                                            icon = {
                                                Icon(
                                                    imageVector = Icons.Default.Apps,
                                                    contentDescription = strings.navMore
                                                )
                                            },
                                            label = {
                                                Text(
                                                    text = strings.navMore,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            },
                                            colors = NavigationBarItemDefaults.colors(
                                                selectedIconColor = SaytoColors.CyanBlue,
                                                selectedTextColor = SaytoColors.CyanBlue,
                                                indicatorColor = SaytoColors.ElectricBlueMuted,
                                                unselectedIconColor = SaytoColors.SoftGrey,
                                                unselectedTextColor = SaytoColors.SoftGrey
                                            ),
                                            modifier = Modifier.testTag("nav_more")
                                        )
                                    }
                                }
                            }
                        }
                    }
                ) { innerPadding ->
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) {
                        if (showPrimaryBar && useNavigationRail) {
                            NavigationRail(
                                containerColor = SaytoColors.CharcoalElevated,
                                modifier = Modifier.fillMaxHeight()
                            ) {
                                Spacer(modifier = Modifier.height(12.dp))
                                topLevelItems.forEach { item ->
                                    val selected = currentDestination?.hierarchy?.any {
                                        it.route == item.route
                                    } == true
                                    NavigationRailItem(
                                        selected = selected,
                                        onClick = { navigateTopLevel(navController, item.route) },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) item.selectedIcon else item.unselectedIcon,
                                                contentDescription = item.label
                                            )
                                        },
                                        label = { Text(item.label, maxLines = 1) },
                                        colors = NavigationRailItemDefaults.colors(
                                            selectedIconColor = SaytoColors.CyanBlue,
                                            selectedTextColor = SaytoColors.CyanBlue,
                                            indicatorColor = SaytoColors.ElectricBlueMuted,
                                            unselectedIconColor = SaytoColors.SoftGrey,
                                            unselectedTextColor = SaytoColors.SoftGrey
                                        ),
                                        modifier = Modifier.testTag(item.testTag)
                                    )
                                }
                                NavigationRailItem(
                                    selected = showMoreSheet,
                                    onClick = { showMoreSheet = true },
                                    icon = { Icon(Icons.Default.Apps, contentDescription = strings.navMore) },
                                    label = { Text(strings.navMore, maxLines = 1) },
                                    colors = NavigationRailItemDefaults.colors(
                                        selectedIconColor = SaytoColors.CyanBlue,
                                        selectedTextColor = SaytoColors.CyanBlue,
                                        indicatorColor = SaytoColors.ElectricBlueMuted,
                                        unselectedIconColor = SaytoColors.SoftGrey,
                                        unselectedTextColor = SaytoColors.SoftGrey
                                    ),
                                    modifier = Modifier.testTag("nav_more")
                                )
                            }
                        }

                        NavHost(
                            navController = navController,
                            startDestination = Routes.ROUTE_DASHBOARD,
                            modifier = Modifier.weight(1f)
                        ) {
                            composable(Routes.ROUTE_DASHBOARD) {
                                DashboardScreen(
                                    viewModel = dashboardViewModel,
                                    compactCards = settings.compactDashboardCards,
                                    onOpenModule = { module ->
                                        navigateToModule(navController, module)
                                    },
                                    onOpenExplorer = {
                                        fileExplorerViewModel.initializeOrResumeSession()
                                        navController.navigate(Routes.ROUTE_FILE_EXPLORER)
                                    },
                                    onOpenSettings = {
                                        navController.navigate(Routes.ROUTE_SETTINGS)
                                    },
                                    onOpenDiagnostics = {
                                        navController.navigate(Routes.ROUTE_DIAGNOSTICS)
                                    },
                                    onOpenRoute = { route ->
                                        navController.navigate(route) { launchSingleTop = true }
                                    }
                                )
                            }

                            composable(Routes.ROUTE_VEHICLE_STUDIO) {
                                val vm: VehicleStudioViewModel = viewModel(
                                    factory = VehicleStudioViewModel.Factory(
                                        context = appContext,
                                        workspaceRepository = container.workspaceRepository,
                                        activityHistoryRepository = container.activityHistoryRepository,
                                        safDocumentHelper = container.safDocumentHelper,
                                        dffReader = container.dffReader,
                                        dffWriter = container.dffWriter,
                                        txdReader = container.txdReader,
                                        txdWriter = container.txdWriter,
                                        textureCodec = container.textureCodec
                                    )
                                )
                                VehicleStudioScreen(
                                    viewModel = vm,
                                    launchCoordinator = container.studioLaunchCoordinator,
                                    onNavigateBack = null
                                )
                            }

                            composable(Routes.ROUTE_CHARACTER_STUDIO) {
                                val vm: CharacterStudioViewModel = viewModel(
                                    factory = CharacterStudioViewModel.Factory(
                                        context = appContext,
                                        workspaceRepository = container.workspaceRepository,
                                        activityHistoryRepository = container.activityHistoryRepository,
                                        dffReader = container.dffReader,
                                        dffWriter = container.dffWriter,
                                        txdReader = container.txdReader,
                                        txdWriter = container.txdWriter,
                                        textureCodec = container.textureCodec
                                    )
                                )
                                CharacterStudioScreen(
                                    viewModel = vm,
                                    launchCoordinator = container.studioLaunchCoordinator,
                                    onSendToModManager = { uriStr, fileName ->
                                        container.studioLaunchCoordinator.requestOpen(
                                            uriString = uriStr,
                                            fileName = fileName,
                                            extension = fileName.substringAfterLast('.', "dff"),
                                            targetRoute = Routes.ROUTE_MOD_MANAGER
                                        )
                                        navController.navigate(Routes.ROUTE_MOD_MANAGER) {
                                            launchSingleTop = true
                                        }
                                    },
                                    onNavigateBack = { navController.popBackStack() }
                                )
                            }

                            composable(Routes.ROUTE_TEXTURE_STUDIO) {
                                val vm: TextureStudioViewModel = viewModel(
                                    factory = TextureStudioViewModel.Factory(
                                        appContext,
                                        container.workspaceRepository,
                                        container.activityHistoryRepository,
                                        container.txdReader,
                                        container.txdWriter,
                                        container.textureCodec
                                    )
                                )
                                TextureStudioScreen(
                                    viewModel = vm,
                                    launchCoordinator = container.studioLaunchCoordinator,
                                    onSendTxdToModManager = { uriStr, fileName ->
                                        container.studioLaunchCoordinator.requestOpen(
                                            uriString = uriStr,
                                            fileName = fileName,
                                            extension = "txd",
                                            targetRoute = Routes.ROUTE_MOD_MANAGER
                                        )
                                        navController.navigate(Routes.ROUTE_MOD_MANAGER) {
                                            launchSingleTop = true
                                        }
                                    },
                                    onNavigateBack = null
                                )
                            }

                            composable(Routes.ROUTE_AUDIO_STUDIO) {
                                val vm: AudioStudioViewModel = viewModel(
                                    factory = AudioStudioViewModel.Factory(
                                        appContext,
                                        container.workspaceRepository,
                                        container.activityHistoryRepository,
                                        container.audioMetadataInspector,
                                        container.audioConversionEngine
                                    )
                                )
                                AudioStudioScreen(
                                    viewModel = vm,
                                    launchCoordinator = container.studioLaunchCoordinator,
                                    onSendAudioToModManager = { uriStr, fileName ->
                                        container.studioLaunchCoordinator.requestOpen(
                                            uriString = uriStr,
                                            fileName = fileName,
                                            extension = fileName.substringAfterLast('.', "wav"),
                                            targetRoute = Routes.ROUTE_MOD_MANAGER
                                        )
                                        navController.navigate(Routes.ROUTE_MOD_MANAGER) {
                                            launchSingleTop = true
                                        }
                                    },
                                    onNavigateBack = { navController.popBackStack() }
                                )
                            }

                            composable(Routes.ROUTE_ARCHIVE_MANAGER) {
                                val vm: ArchiveManagerViewModel = viewModel(
                                    factory = ArchiveManagerViewModel.Factory(
                                        container.workspaceRepository,
                                        container.activityHistoryRepository,
                                        container.imgArchiveReader,
                                        container.imgArchiveWriter
                                    )
                                )
                                ArchiveManagerScreen(
                                    viewModel = vm,
                                    launchCoordinator = container.studioLaunchCoordinator,
                                    onNavigateBack = null
                                )
                            }

                            composable(Routes.ROUTE_MOD_MANAGER) {
                                val vm: ModManagerViewModel = viewModel(
                                    factory = ModManagerViewModel.Factory(
                                        workspaceRepository = container.workspaceRepository,
                                        safDocumentHelper = container.safDocumentHelper,
                                        activityHistoryRepository = container.activityHistoryRepository,
                                        modLibraryRepository = container.modLibraryRepository,
                                        zipModImporter = container.zipModImporter,
                                        modAnalyzer = container.modAnalyzer,
                                        destinationMapper = container.destinationMapper,
                                        modInstaller = container.modInstaller
                                    )
                                )
                                ModManagerScreen(
                                    viewModel = vm,
                                    launchCoordinator = container.studioLaunchCoordinator,
                                    onNavigateBack = { navController.popBackStack() }
                                )
                            }

                            composable(Routes.ROUTE_FILE_EXPLORER) {
                                FileExplorerScreen(
                                    viewModel = fileExplorerViewModel,
                                    onNavigateBack = { navController.popBackStack() },
                                    onLaunchInStudio = { uriStr, fileName, ext, targetRoute ->
                                        container.studioLaunchCoordinator.requestOpen(
                                            uriString = uriStr,
                                            fileName = fileName,
                                            extension = ext,
                                            targetRoute = targetRoute
                                        )
                                        if (targetRoute in setOf(
                                                Routes.ROUTE_VEHICLE_STUDIO,
                                                Routes.ROUTE_TEXTURE_STUDIO,
                                                Routes.ROUTE_ARCHIVE_MANAGER
                                            )
                                        ) {
                                            navigateTopLevel(navController, targetRoute)
                                        } else {
                                            navController.navigate(targetRoute) {
                                                launchSingleTop = true
                                            }
                                        }
                                    }
                                )
                            }

                            composable(Routes.ROUTE_SETTINGS) {
                                val vm: SettingsViewModel = viewModel(
                                    factory = SettingsViewModel.Factory(
                                        container.preferencesRepository,
                                        container.workspaceRepository,
                                        container.activityHistoryRepository
                                    )
                                )
                                SettingsScreen(
                                    viewModel = vm,
                                    onNavigateBack = {
                                        dashboardViewModel.refreshWorkspaceStatus()
                                        navController.popBackStack()
                                    },
                                    onOpenDiagnostics = {
                                        navController.navigate(Routes.ROUTE_DIAGNOSTICS)
                                    }
                                )
                            }

                            composable(Routes.ROUTE_DIAGNOSTICS) {
                                val vm: DiagnosticsViewModel = viewModel(
                                    factory = DiagnosticsViewModel.Factory(
                                        container.workspaceRepository,
                                        container.activityHistoryRepository
                                    )
                                )
                                DiagnosticsScreen(
                                    viewModel = vm,
                                    onNavigateBack = {
                                        dashboardViewModel.refreshWorkspaceStatus()
                                        navController.popBackStack()
                                    }
                                )
                            }

                            composable(Routes.ROUTE_DEVICE_VALIDATION) {
                                val vm: DeviceValidationViewModel = viewModel(
                                    factory = DeviceValidationViewModel.Factory(
                                        container.workspaceRepository,
                                        container.deviceValidationRunner
                                    )
                                )
                                DeviceValidationScreen(
                                    viewModel = vm,
                                    onNavigateBack = { navController.popBackStack() }
                                )
                            }

                            composable(Routes.ROUTE_VEHICLE_TRANSFER) {
                                val vm: VehicleTransferViewModel = viewModel(
                                    factory = VehicleTransferViewModel.Factory(
                                        container.workspaceRepository,
                                        container.activityHistoryRepository,
                                        container.vehicleTransferScanner,
                                        container.vehicleTransferExecutor
                                    )
                                )
                                VehicleTransferScreen(
                                    viewModel = vm,
                                    onNavigateBack = { navController.popBackStack() }
                                )
                            }

                            composable(Routes.ROUTE_WORLD_STUDIO) {
                                val vm: WorldStudioViewModel = viewModel(
                                    factory = WorldStudioViewModel.Factory(
                                        appContext,
                                        container.workspaceRepository,
                                        container.activityHistoryRepository,
                                        container.safDocumentHelper,
                                        container.ultimateStudioRepository
                                    )
                                )
                                WorldStudioScreen(
                                    viewModel = vm,
                                    onNavigateBack = { navController.popBackStack() }
                                )
                            }

                            composable(Routes.ROUTE_ASSET_BROWSER) {
                                val vm: AssetBrowserViewModel = viewModel(
                                    factory = AssetBrowserViewModel.Factory(
                                        container.workspaceRepository,
                                        container.safDocumentHelper,
                                        container.advancedModValidator
                                    )
                                )
                                AssetBrowserScreen(
                                    viewModel = vm,
                                    onOpenInStudio = { uriStr, fileName, ext, route ->
                                        container.studioLaunchCoordinator.requestOpen(uriStr, fileName, ext, route)
                                        if (route in setOf(
                                                Routes.ROUTE_VEHICLE_STUDIO,
                                                Routes.ROUTE_TEXTURE_STUDIO,
                                                Routes.ROUTE_ARCHIVE_MANAGER
                                            )
                                        ) {
                                            navigateTopLevel(navController, route)
                                        } else {
                                            navController.navigate(route) { launchSingleTop = true }
                                        }
                                    },
                                    onNavigateBack = { navController.popBackStack() }
                                )
                            }

                            composable(Routes.ROUTE_PROJECT_MANAGER) {
                                val vm: ProjectManagerViewModel = viewModel(
                                    factory = ProjectManagerViewModel.Factory(
                                        appContext,
                                        container.workspaceRepository,
                                        container.ultimateStudioRepository
                                    )
                                )
                                ProjectManagerScreen(
                                    viewModel = vm,
                                    onNavigateBack = { navController.popBackStack() }
                                )
                            }

                            composable(Routes.ROUTE_BATCH_EDITOR) {
                                val vm: BatchEditorViewModel = viewModel(
                                    factory = BatchEditorViewModel.Factory(
                                        appContext,
                                        container.safDocumentHelper,
                                        container.txdReader,
                                        container.txdWriter,
                                        container.advancedModValidator,
                                        container.ultimateStudioRepository
                                    )
                                )
                                BatchEditorScreen(
                                    viewModel = vm,
                                    onNavigateBack = { navController.popBackStack() }
                                )
                            }

                            composable(Routes.ROUTE_EXPORT_CENTER) {
                                val vm: ExportCenterViewModel = viewModel(
                                    factory = ExportCenterViewModel.Factory(
                                        appContext,
                                        container.safDocumentHelper,
                                        container.advancedModValidator,
                                        container.ultimateStudioRepository
                                    )
                                )
                                ExportCenterScreen(
                                    viewModel = vm,
                                    onNavigateBack = { navController.popBackStack() }
                                )
                            }
                        }
                    }
                }
            }

            if (showMoreSheet) {
                ModalBottomSheet(
                    onDismissRequest = { showMoreSheet = false },
                    sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
                    containerColor = SaytoColors.DarkNavy
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = strings.moreModulesTitle,
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = strings.moreModulesSubtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(4.dp))

                        MoreSheetActionRow(
                            icon = Icons.Default.FolderOpen,
                            title = strings.explorerTitle,
                            subtitle = strings.explorerSubtitle,
                            testTag = "more_open_explorer",
                            onClick = {
                                showMoreSheet = false
                                fileExplorerViewModel.initializeOrResumeSession()
                                navController.navigate(Routes.ROUTE_FILE_EXPLORER)
                            }
                        )
                        MoreSheetActionRow(
                            icon = Icons.Default.Person,
                            title = strings.characterStudioTitle,
                            subtitle = strings.characterStudioDesc,
                            testTag = "more_open_character",
                            onClick = {
                                showMoreSheet = false
                                navController.navigate(Routes.ROUTE_CHARACTER_STUDIO)
                            }
                        )
                        MoreSheetActionRow(
                            icon = Icons.Default.GraphicEq,
                            title = strings.audioStudioTitle,
                            subtitle = strings.audioStudioDesc,
                            testTag = "more_open_audio",
                            onClick = {
                                showMoreSheet = false
                                navController.navigate(Routes.ROUTE_AUDIO_STUDIO)
                            }
                        )
                        MoreSheetActionRow(
                            icon = Icons.AutoMirrored.Filled.CompareArrows,
                            title = if (isArabic) "نقل المركبات" else "Vehicle Transfer Studio",
                            subtitle = if (isArabic) "نقل DFF/TXD/COL والإعدادات بين نسختين" else "Source -> Target vehicle migration",
                            testTag = "more_open_vehicle_transfer",
                            onClick = {
                                showMoreSheet = false
                                navController.navigate(Routes.ROUTE_VEHICLE_TRANSFER)
                            }
                        )
                        MoreSheetActionRow(
                            icon = Icons.Default.Map,
                            title = if (isArabic) "استوديو العالم والخرائط" else "Interactive World Studio",
                            subtitle = if (isArabic) "خريطة سان أندرياس، IPL/IDE/COL وتصدير الإحداثيات" else "SA map coordinates, IPL/IDE/COL & placement",
                            testTag = "more_open_world_studio",
                            onClick = {
                                showMoreSheet = false
                                navController.navigate(Routes.ROUTE_WORLD_STUDIO)
                            }
                        )
                        MoreSheetActionRow(
                            icon = Icons.Default.Inventory2,
                            title = if (isArabic) "مستعرض أصول اللعبة" else "GTA SA Asset Browser",
                            subtitle = if (isArabic) "تصنيف 10 فئات، فحص التكرار و TXD المفقود" else "10 categories, dependency & duplicate checks",
                            testTag = "more_open_asset_browser",
                            onClick = {
                                showMoreSheet = false
                                navController.navigate(Routes.ROUTE_ASSET_BROWSER)
                            }
                        )
                        MoreSheetActionRow(
                            icon = Icons.Default.Workspaces,
                            title = if (isArabic) "إدارة المشاريع وسجل التراجع" else "Mod Profiles & Recovery History",
                            subtitle = if (isArabic) "ملفات التعريف، المقارنة، والتراجع الموحد" else "Profiles, diff, JSON export & unified history",
                            testTag = "more_open_project_manager",
                            onClick = {
                                showMoreSheet = false
                                navController.navigate(Routes.ROUTE_PROJECT_MANAGER)
                            }
                        )
                        MoreSheetActionRow(
                            icon = Icons.Default.Layers,
                            title = if (isArabic) "المحرر الجماعي (Batch)" else "Batch Editor & Sweep",
                            subtitle = if (isArabic) "معالجة متعددة للخامات والفحص المتزامن" else "Cancellable multi-file TXD & validation",
                            testTag = "more_open_batch_editor",
                            onClick = {
                                showMoreSheet = false
                                navController.navigate(Routes.ROUTE_BATCH_EDITOR)
                            }
                        )
                        MoreSheetActionRow(
                            icon = Icons.Default.Publish,
                            title = if (isArabic) "مركز التصدير والفحص 5-Tier" else "Export Center & 5-Tier Validator",
                            subtitle = if (isArabic) "تصدير حزمة ZIP وتقارير JSON/Markdown" else "Validated ZIP bundle & JSON/MD reports",
                            testTag = "more_open_export_center",
                            onClick = {
                                showMoreSheet = false
                                navController.navigate(Routes.ROUTE_EXPORT_CENTER)
                            }
                        )
                        MoreSheetActionRow(
                            icon = Icons.Default.Extension,
                            title = strings.modManagerTitle,
                            subtitle = strings.modManagerDesc,
                            testTag = "more_open_mod_manager",
                            onClick = {
                                showMoreSheet = false
                                navController.navigate(Routes.ROUTE_MOD_MANAGER)
                            }
                        )
                        MoreSheetActionRow(
                            icon = Icons.Default.VerifiedUser,
                            title = strings.diagnosticsTitle,
                            subtitle = strings.diagOverviewTitle,
                            testTag = "more_open_diagnostics",
                            onClick = {
                                showMoreSheet = false
                                navController.navigate(Routes.ROUTE_DIAGNOSTICS)
                            }
                        )
                        MoreSheetActionRow(
                            icon = Icons.Default.PhoneAndroid,
                            title = strings.deviceValidationTitle,
                            subtitle = strings.deviceValidationSubtitle,
                            testTag = "more_open_device_validation",
                            onClick = {
                                showMoreSheet = false
                                navController.navigate(Routes.ROUTE_DEVICE_VALIDATION)
                            }
                        )
                        MoreSheetActionRow(
                            icon = Icons.Default.Settings,
                            title = strings.settingsTitle,
                            subtitle = strings.settingsLanguageSection,
                            testTag = "more_open_settings",
                            onClick = {
                                showMoreSheet = false
                                navController.navigate(Routes.ROUTE_SETTINGS)
                            }
                        )
                        Spacer(modifier = Modifier.height(18.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun MoreSheetActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    testTag: String,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag),
        shape = MaterialTheme.shapes.medium,
        color = SaytoColors.DarkNavyElevated,
        border = BorderStroke(1.dp, SaytoColors.SubtleBlueGreyBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = SaytoColors.CyanBlue,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

private fun navigateTopLevel(navController: NavHostController, route: String) {
    navController.navigate(route) {
        popUpTo(navController.graph.findStartDestination().id) {
            saveState = true
        }
        launchSingleTop = true
        restoreState = true
    }
}

private fun navigateToModule(navController: NavHostController, module: StudioModule) {
    val targetRoute = when (module) {
        StudioModule.VEHICLE -> Routes.ROUTE_VEHICLE_STUDIO
        StudioModule.CHARACTER -> Routes.ROUTE_CHARACTER_STUDIO
        StudioModule.TEXTURE -> Routes.ROUTE_TEXTURE_STUDIO
        StudioModule.AUDIO -> Routes.ROUTE_AUDIO_STUDIO
        StudioModule.ARCHIVE -> Routes.ROUTE_ARCHIVE_MANAGER
        StudioModule.MOD_MANAGER -> Routes.ROUTE_MOD_MANAGER
    }
    if (targetRoute in setOf(
            Routes.ROUTE_VEHICLE_STUDIO,
            Routes.ROUTE_TEXTURE_STUDIO,
            Routes.ROUTE_ARCHIVE_MANAGER
        )
    ) {
        navigateTopLevel(navController, targetRoute)
    } else {
        navController.navigate(targetRoute) {
            launchSingleTop = true
        }
    }
}
