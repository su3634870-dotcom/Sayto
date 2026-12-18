package com.sayto.gtastudio.features.settings

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ColorLens
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sayto.gtastudio.core.components.KeyValueRow
import com.sayto.gtastudio.core.components.NoticeBanner
import com.sayto.gtastudio.core.components.SectionHeader
import com.sayto.gtastudio.core.components.StatusPill
import com.sayto.gtastudio.core.components.StudioModuleTopBar
import com.sayto.gtastudio.core.components.WorkstationPanel
import com.sayto.gtastudio.core.constants.AppConstants
import com.sayto.gtastudio.core.localization.LocalAppStrings
import com.sayto.gtastudio.core.theme.SaytoColors
import com.sayto.gtastudio.domain.models.AppLanguage
import com.sayto.gtastudio.domain.models.WorkspaceStatus

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    viewModel: SettingsViewModel,
    onNavigateBack: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onNavigateBack)
    val strings = LocalAppStrings.current
    val settings by viewModel.settingsState.collectAsStateWithLifecycle()
    val workspace by viewModel.workspaceInfo.collectAsStateWithLifecycle()
    val historyCleared by viewModel.historyClearedFlag.collectAsStateWithLifecycle()

    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) viewModel.selectWorkspaceFolder(uri)
    }

    Scaffold(
        modifier = modifier.testTag("settings_screen"),
        containerColor = SaytoColors.DeepCharcoal,
        topBar = {
            StudioModuleTopBar(
                title = strings.settingsTitle,
                subtitle = strings.appTitle,
                onNavigateBack = onNavigateBack
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (historyCleared) {
                item {
                    NoticeBanner(
                        icon = Icons.Default.CheckCircle,
                        message = strings.clearedNotice,
                        accentColor = SaytoColors.SuccessGreen,
                        containerColor = SaytoColors.SuccessContainer
                    )
                }
            }

            // Language Switcher
            item {
                WorkstationPanel {
                    SectionHeader(
                        title = strings.settingsLanguageSection,
                        icon = Icons.Default.Language
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FilterChip(
                            selected = settings.language == AppLanguage.ARABIC,
                            onClick = {
                                viewModel.dismissClearedNotice()
                                viewModel.setLanguage(AppLanguage.ARABIC)
                            },
                            label = { Text(strings.arabicLabel) },
                            modifier = Modifier.testTag("settings_lang_arabic")
                        )
                        FilterChip(
                            selected = settings.language == AppLanguage.ENGLISH,
                            onClick = {
                                viewModel.dismissClearedNotice()
                                viewModel.setLanguage(AppLanguage.ENGLISH)
                            },
                            label = { Text(strings.englishLabel) },
                            modifier = Modifier.testTag("settings_lang_english")
                        )
                    }
                }
            }

            // Appearance & UI Preferences
            item {
                WorkstationPanel {
                    SectionHeader(
                        title = strings.settingsAppearanceSection,
                        icon = Icons.Default.ColorLens,
                        trailing = {
                            StatusPill(
                                label = "Dark Luxury",
                                foregroundColor = SaytoColors.CyanBlue,
                                backgroundColor = SaytoColors.CyanBlueMuted
                            )
                        }
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = strings.darkLuxuryThemeLabel,
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        text = strings.darkLuxuryThemeDesc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    SettingsToggleRow(
                        label = strings.compactDashboardLabel,
                        checked = settings.compactDashboardCards,
                        onCheckedChange = { viewModel.setCompactDashboardCards(it) }
                    )
                }
            }

            // Workspace & Storage Status
            item {
                WorkstationPanel {
                    SectionHeader(
                        title = strings.settingsWorkspaceSection,
                        icon = Icons.Default.FolderOpen
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    KeyValueRow(
                        label = strings.workspaceStatusTitle,
                        value = strings.workspaceStatusLabel(workspace.status)
                    )
                    KeyValueRow(
                        label = strings.folderNameLabel,
                        value = workspace.folderName ?: "—",
                        monospaceValue = true
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(onClick = { folderPicker.launch(null) }) {
                            Text(
                                if (workspace.status == WorkspaceStatus.NO_FOLDER_SELECTED) {
                                    strings.selectGameFolder
                                } else {
                                    strings.changeFolder
                                }
                            )
                        }
                        if (workspace.status != WorkspaceStatus.NO_FOLDER_SELECTED) {
                            OutlinedButton(onClick = { viewModel.clearWorkspace() }) {
                                Text(strings.removeWorkspace, color = SaytoColors.ErrorCrimson)
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    SettingsToggleRow(
                        label = strings.autoVerifyLabel,
                        checked = settings.autoVerifyWorkspaceOnLaunch,
                        onCheckedChange = { viewModel.setAutoVerifyWorkspace(it) }
                    )
                    SettingsToggleRow(
                        label = strings.confirmOverwriteLabel,
                        checked = settings.confirmBeforeFileOverwrite,
                        onCheckedChange = { viewModel.setConfirmBeforeOverwrite(it) }
                    )
                }
            }

            // File Associations
            item {
                val assoc = settings.fileAssociations
                WorkstationPanel {
                    SectionHeader(
                        title = strings.fileAssociationsSection,
                        icon = Icons.Default.Extension
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    SettingsToggleRow(
                        label = strings.assocDffLabel,
                        checked = assoc.associateDffWithVehicle,
                        onCheckedChange = {
                            viewModel.updateFileAssociations(assoc.copy(associateDffWithVehicle = it))
                        }
                    )
                    SettingsToggleRow(
                        label = strings.assocTxdLabel,
                        checked = assoc.associateTxdWithTexture,
                        onCheckedChange = {
                            viewModel.updateFileAssociations(assoc.copy(associateTxdWithTexture = it))
                        }
                    )
                    SettingsToggleRow(
                        label = strings.assocImgLabel,
                        checked = assoc.associateImgWithArchive,
                        onCheckedChange = {
                            viewModel.updateFileAssociations(assoc.copy(associateImgWithArchive = it))
                        }
                    )
                    SettingsToggleRow(
                        label = strings.assocAudioLabel,
                        checked = assoc.associateAudioWithStudio,
                        onCheckedChange = {
                            viewModel.updateFileAssociations(assoc.copy(associateAudioWithStudio = it))
                        }
                    )
                }
            }

            // Recent Activity Management
            item {
                WorkstationPanel {
                    SectionHeader(
                        title = strings.recentActivityMgmtSection,
                        icon = Icons.Default.DeleteSweep
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(onClick = { viewModel.clearRecentActivities() }) {
                            Text(strings.clearRecentActivity)
                        }
                        OutlinedButton(onClick = { viewModel.clearRecentProjects() }) {
                            Text(strings.clearRecentProjects)
                        }
                    }
                }
            }

            // App Information & Diagnostics Link
            item {
                WorkstationPanel {
                    SectionHeader(
                        title = strings.diagAboutTitle,
                        icon = Icons.Default.Info
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    KeyValueRow(strings.diagAppVersionLabel, "${AppConstants.DEV_VERSION} (Target ${AppConstants.TARGET_RELEASE_VERSION})", monospaceValue = true)
                    KeyValueRow("Application ID", AppConstants.APP_ID, monospaceValue = true)
                    Spacer(modifier = Modifier.height(10.dp))
                    FilledTonalButton(
                        onClick = onOpenDiagnostics,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("settings_open_diagnostics_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.VerifiedUser,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(strings.openDiagnosticsAction)
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsToggleRow(
    label: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange
        )
    }
}
