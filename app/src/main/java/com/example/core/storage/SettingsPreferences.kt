package com.example.core.storage

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.nexPrefs: DataStore<Preferences> by preferencesDataStore(name = "nexbuild_settings")

data class StudioSettings(
    val onboardingDone: Boolean = false,
    val selectedModel: String = "gemini-3.5-flash-lite",
    val fallbackModel: String = "gemini-3.5-flash-lite",
    val allowAutoFailover: Boolean = true,
    val includeProjectContextInAi: Boolean = true,
    val requirePatchApproval: Boolean = true,
    val redactSecretsBeforeAi: Boolean = true,
    val editorFontSizeSp: Int = 13,
    val editorTabSpaces: Int = 4,
    val autosaveEnabled: Boolean = true,
    val lineNumbersEnabled: Boolean = true,
    val thermalGuardEnabled: Boolean = true,
    val offlineCacheMode: Boolean = false,
    val maxRamAllocationMb: Int = 1536,
    val runtimeMirrorUrl: String = "",
    val themeId: String = "aurora"
)

class SettingsPreferences(private val context: Context) {

    val settingsFlow: Flow<StudioSettings> = context.nexPrefs.data.map { p ->
        StudioSettings(
            onboardingDone = p[ONBOARDING_DONE] ?: false,
            selectedModel = p[SELECTED_MODEL] ?: "gemini-3.5-flash-lite",
            fallbackModel = p[FALLBACK_MODEL] ?: "gemini-3.5-flash-lite",
            allowAutoFailover = p[ALLOW_FAILOVER] ?: true,
            includeProjectContextInAi = p[INCLUDE_CONTEXT] ?: true,
            requirePatchApproval = p[REQUIRE_APPROVAL] ?: true,
            redactSecretsBeforeAi = p[REDACT_SECRETS] ?: true,
            editorFontSizeSp = p[EDITOR_FONT_SIZE] ?: 13,
            editorTabSpaces = p[EDITOR_TAB_SPACES] ?: 4,
            autosaveEnabled = p[AUTOSAVE] ?: true,
            lineNumbersEnabled = p[LINE_NUMBERS] ?: true,
            thermalGuardEnabled = p[THERMAL_GUARD] ?: true,
            offlineCacheMode = p[OFFLINE_MODE] ?: false,
            maxRamAllocationMb = p[MAX_RAM_MB] ?: 1536,
            runtimeMirrorUrl = p[RUNTIME_MIRROR_URL] ?: "",
                themeId = p[THEME_ID] ?: "aurora"
        )
    }

    suspend fun update(transform: (StudioSettings) -> StudioSettings) {
        context.nexPrefs.edit { prefs ->
            val current = StudioSettings(
                onboardingDone = prefs[ONBOARDING_DONE] ?: false,
                selectedModel = prefs[SELECTED_MODEL] ?: "gemini-3.5-flash-lite",
                fallbackModel = prefs[FALLBACK_MODEL] ?: "gemini-3.5-flash-lite",
                allowAutoFailover = prefs[ALLOW_FAILOVER] ?: true,
                includeProjectContextInAi = prefs[INCLUDE_CONTEXT] ?: true,
                requirePatchApproval = prefs[REQUIRE_APPROVAL] ?: true,
                redactSecretsBeforeAi = prefs[REDACT_SECRETS] ?: true,
                editorFontSizeSp = prefs[EDITOR_FONT_SIZE] ?: 13,
                editorTabSpaces = prefs[EDITOR_TAB_SPACES] ?: 4,
                autosaveEnabled = prefs[AUTOSAVE] ?: true,
                lineNumbersEnabled = prefs[LINE_NUMBERS] ?: true,
                thermalGuardEnabled = prefs[THERMAL_GUARD] ?: true,
                offlineCacheMode = prefs[OFFLINE_MODE] ?: false,
                maxRamAllocationMb = prefs[MAX_RAM_MB] ?: 1536,
                runtimeMirrorUrl = prefs[RUNTIME_MIRROR_URL] ?: "",
                themeId = prefs[THEME_ID] ?: "aurora"
            )
            val next = transform(current)
            prefs[ONBOARDING_DONE] = next.onboardingDone
            prefs[SELECTED_MODEL] = next.selectedModel
            prefs[FALLBACK_MODEL] = next.fallbackModel
            prefs[ALLOW_FAILOVER] = next.allowAutoFailover
            prefs[INCLUDE_CONTEXT] = next.includeProjectContextInAi
            prefs[REQUIRE_APPROVAL] = next.requirePatchApproval
            prefs[REDACT_SECRETS] = next.redactSecretsBeforeAi
            prefs[EDITOR_FONT_SIZE] = next.editorFontSizeSp
            prefs[EDITOR_TAB_SPACES] = next.editorTabSpaces
            prefs[AUTOSAVE] = next.autosaveEnabled
            prefs[LINE_NUMBERS] = next.lineNumbersEnabled
            prefs[THERMAL_GUARD] = next.thermalGuardEnabled
            prefs[OFFLINE_MODE] = next.offlineCacheMode
            prefs[MAX_RAM_MB] = next.maxRamAllocationMb
            prefs[RUNTIME_MIRROR_URL] = next.runtimeMirrorUrl
            prefs[THEME_ID] = next.themeId
        }
    }

    companion object {
        private val THEME_ID = stringPreferencesKey("theme_id")
        private val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
        private val SELECTED_MODEL = stringPreferencesKey("selected_model")
        private val FALLBACK_MODEL = stringPreferencesKey("fallback_model")
        private val ALLOW_FAILOVER = booleanPreferencesKey("allow_failover")
        private val INCLUDE_CONTEXT = booleanPreferencesKey("include_context")
        private val REQUIRE_APPROVAL = booleanPreferencesKey("require_approval")
        private val REDACT_SECRETS = booleanPreferencesKey("redact_secrets")
        private val EDITOR_FONT_SIZE = intPreferencesKey("editor_font_size")
        private val EDITOR_TAB_SPACES = intPreferencesKey("editor_tab_spaces")
        private val AUTOSAVE = booleanPreferencesKey("autosave")
        private val LINE_NUMBERS = booleanPreferencesKey("line_numbers")
        private val THERMAL_GUARD = booleanPreferencesKey("thermal_guard")
        private val OFFLINE_MODE = booleanPreferencesKey("offline_mode")
        private val MAX_RAM_MB = intPreferencesKey("max_ram_mb")
        private val RUNTIME_MIRROR_URL = stringPreferencesKey("runtime_mirror_url")
    }
}
