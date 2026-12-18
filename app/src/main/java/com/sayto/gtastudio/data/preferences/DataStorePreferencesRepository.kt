package com.sayto.gtastudio.data.preferences

import android.content.Context
import android.net.Uri
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.sayto.gtastudio.domain.models.AppLanguage
import com.sayto.gtastudio.domain.models.AppSettingsState
import com.sayto.gtastudio.domain.models.FileAssociationPreferences
import com.sayto.gtastudio.domain.repositories.PreferencesRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.saytoPrefsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "sayto_gta_studio_prefs"
)

class DataStorePreferencesRepository(
    private val context: Context
) : PreferencesRepository {

    private object Keys {
        val LANGUAGE_CODE = stringPreferencesKey("language_code")
        val CONFIRM_OVERWRITE = booleanPreferencesKey("confirm_overwrite")
        val COMPACT_DASHBOARD = booleanPreferencesKey("compact_dashboard")
        val AUTO_VERIFY_WORKSPACE = booleanPreferencesKey("auto_verify_workspace")
        val ASSOC_DFF = booleanPreferencesKey("assoc_dff")
        val ASSOC_TXD = booleanPreferencesKey("assoc_txd")
        val ASSOC_IMG = booleanPreferencesKey("assoc_img")
        val ASSOC_AUDIO = booleanPreferencesKey("assoc_audio")
        val WORKSPACE_URI = stringPreferencesKey("workspace_tree_uri")
        val WORKSPACE_NAME = stringPreferencesKey("workspace_folder_name")
    }

    override val settingsFlow: Flow<AppSettingsState> = context.saytoPrefsDataStore.data.map { prefs ->
        val langCode = prefs[Keys.LANGUAGE_CODE] ?: AppLanguage.ARABIC.code
        val language = if (langCode == AppLanguage.ENGLISH.code) {
            AppLanguage.ENGLISH
        } else {
            AppLanguage.ARABIC
        }
        AppSettingsState(
            language = language,
            darkThemeLocked = true,
            confirmBeforeFileOverwrite = prefs[Keys.CONFIRM_OVERWRITE] ?: true,
            compactDashboardCards = prefs[Keys.COMPACT_DASHBOARD] ?: false,
            autoVerifyWorkspaceOnLaunch = prefs[Keys.AUTO_VERIFY_WORKSPACE] ?: true,
            fileAssociations = FileAssociationPreferences(
                associateDffWithVehicle = prefs[Keys.ASSOC_DFF] ?: true,
                associateTxdWithTexture = prefs[Keys.ASSOC_TXD] ?: true,
                associateImgWithArchive = prefs[Keys.ASSOC_IMG] ?: true,
                associateAudioWithStudio = prefs[Keys.ASSOC_AUDIO] ?: true
            )
        )
    }

    override val savedWorkspaceUriFlow: Flow<String?> = context.saytoPrefsDataStore.data.map { prefs ->
        prefs[Keys.WORKSPACE_URI]
    }

    override val savedWorkspaceNameFlow: Flow<String?> = context.saytoPrefsDataStore.data.map { prefs ->
        prefs[Keys.WORKSPACE_NAME]
    }

    override suspend fun setLanguage(language: AppLanguage) {
        context.saytoPrefsDataStore.edit { prefs ->
            prefs[Keys.LANGUAGE_CODE] = language.code
        }
    }

    override suspend fun setConfirmBeforeFileOverwrite(enabled: Boolean) {
        context.saytoPrefsDataStore.edit { prefs ->
            prefs[Keys.CONFIRM_OVERWRITE] = enabled
        }
    }

    override suspend fun setCompactDashboardCards(enabled: Boolean) {
        context.saytoPrefsDataStore.edit { prefs ->
            prefs[Keys.COMPACT_DASHBOARD] = enabled
        }
    }

    override suspend fun setAutoVerifyWorkspaceOnLaunch(enabled: Boolean) {
        context.saytoPrefsDataStore.edit { prefs ->
            prefs[Keys.AUTO_VERIFY_WORKSPACE] = enabled
        }
    }

    override suspend fun updateFileAssociations(associations: FileAssociationPreferences) {
        context.saytoPrefsDataStore.edit { prefs ->
            prefs[Keys.ASSOC_DFF] = associations.associateDffWithVehicle
            prefs[Keys.ASSOC_TXD] = associations.associateTxdWithTexture
            prefs[Keys.ASSOC_IMG] = associations.associateImgWithArchive
            prefs[Keys.ASSOC_AUDIO] = associations.associateAudioWithStudio
        }
    }

    override suspend fun saveWorkspaceSelection(uri: Uri, folderName: String) {
        context.saytoPrefsDataStore.edit { prefs ->
            prefs[Keys.WORKSPACE_URI] = uri.toString()
            prefs[Keys.WORKSPACE_NAME] = folderName
        }
    }

    override suspend fun clearWorkspaceSelection() {
        context.saytoPrefsDataStore.edit { prefs ->
            prefs.remove(Keys.WORKSPACE_URI)
            prefs.remove(Keys.WORKSPACE_NAME)
        }
    }
}
