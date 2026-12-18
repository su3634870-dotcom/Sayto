package com.sayto.gtastudio.domain.repositories

import android.net.Uri
import com.sayto.gtastudio.domain.models.AppLanguage
import com.sayto.gtastudio.domain.models.AppSettingsState
import com.sayto.gtastudio.domain.models.FileAssociationPreferences
import kotlinx.coroutines.flow.Flow

interface PreferencesRepository {
    val settingsFlow: Flow<AppSettingsState>
    val savedWorkspaceUriFlow: Flow<String?>
    val savedWorkspaceNameFlow: Flow<String?>

    suspend fun setLanguage(language: AppLanguage)
    suspend fun setConfirmBeforeFileOverwrite(enabled: Boolean)
    suspend fun setCompactDashboardCards(enabled: Boolean)
    suspend fun setAutoVerifyWorkspaceOnLaunch(enabled: Boolean)
    suspend fun updateFileAssociations(associations: FileAssociationPreferences)

    suspend fun saveWorkspaceSelection(uri: Uri, folderName: String)
    suspend fun clearWorkspaceSelection()
}
