package com.example.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.settingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "infinity_settings")

data class AppSettings(
    val darkTheme: Boolean = true,
    val terminalFontSizeSp: Float = 13f,
    val terminalFontFamily: String = "JetBrains Mono",
    val terminalColorScheme: String = "Infinity Neon",
    val scrollbackLines: Int = 2000,
    val keepSessions: Boolean = true,
    val extraKeyboardEnabled: Boolean = true,
    val bellSoundEnabled: Boolean = false,
    val firstLaunchCompleted: Boolean = false,
    val selectedSetupDistros: Set<String> = emptySet(),
)

class SettingsRepository(private val context: Context) {

    private object Keys {
        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val TERMINAL_FONT_SIZE = floatPreferencesKey("terminal_font_size")
        val TERMINAL_FONT_FAMILY = stringPreferencesKey("terminal_font_family")
        val TERMINAL_COLOR_SCHEME = stringPreferencesKey("terminal_color_scheme")
        val SCROLLBACK_LINES = intPreferencesKey("scrollback_lines")
        val KEEP_SESSIONS = booleanPreferencesKey("keep_sessions")
        val EXTRA_KEYBOARD = booleanPreferencesKey("extra_keyboard")
        val BELL_SOUND = booleanPreferencesKey("bell_sound")
        val FIRST_LAUNCH_COMPLETED = booleanPreferencesKey("first_launch_completed")
        val SELECTED_SETUP_DISTROS = stringSetPreferencesKey("selected_setup_distros")
    }

    val settings: Flow<AppSettings> = context.settingsDataStore.data.map { prefs ->
        AppSettings(
            darkTheme = prefs[Keys.DARK_THEME] ?: true,
            terminalFontSizeSp = prefs[Keys.TERMINAL_FONT_SIZE] ?: 13f,
            terminalFontFamily = prefs[Keys.TERMINAL_FONT_FAMILY] ?: "JetBrains Mono",
            terminalColorScheme = prefs[Keys.TERMINAL_COLOR_SCHEME] ?: "Infinity Neon",
            scrollbackLines = prefs[Keys.SCROLLBACK_LINES] ?: 2000,
            keepSessions = prefs[Keys.KEEP_SESSIONS] ?: true,
            extraKeyboardEnabled = prefs[Keys.EXTRA_KEYBOARD] ?: true,
            bellSoundEnabled = prefs[Keys.BELL_SOUND] ?: false,
            firstLaunchCompleted = prefs[Keys.FIRST_LAUNCH_COMPLETED] ?: false,
            selectedSetupDistros = prefs[Keys.SELECTED_SETUP_DISTROS] ?: emptySet(),
        )
    }

    suspend fun setDarkTheme(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.DARK_THEME] = enabled }
    }

    suspend fun setTerminalFontSize(sizeSp: Float) {
        context.settingsDataStore.edit { it[Keys.TERMINAL_FONT_SIZE] = sizeSp.coerceIn(10f, 22f) }
    }

    suspend fun setTerminalFontFamily(family: String) {
        context.settingsDataStore.edit { it[Keys.TERMINAL_FONT_FAMILY] = family }
    }

    suspend fun setTerminalColorScheme(scheme: String) {
        context.settingsDataStore.edit { it[Keys.TERMINAL_COLOR_SCHEME] = scheme }
    }

    suspend fun setScrollbackLines(lines: Int) {
        context.settingsDataStore.edit { it[Keys.SCROLLBACK_LINES] = lines.coerceIn(500, 10000) }
    }

    suspend fun setKeepSessions(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.KEEP_SESSIONS] = enabled }
    }

    suspend fun setExtraKeyboardEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.EXTRA_KEYBOARD] = enabled }
    }

    suspend fun setBellSoundEnabled(enabled: Boolean) {
        context.settingsDataStore.edit { it[Keys.BELL_SOUND] = enabled }
    }

    suspend fun setFirstLaunchCompleted(completed: Boolean) {
        context.settingsDataStore.edit { it[Keys.FIRST_LAUNCH_COMPLETED] = completed }
    }

    suspend fun setSelectedSetupDistros(distros: Set<String>) {
        context.settingsDataStore.edit { it[Keys.SELECTED_SETUP_DISTROS] = distros }
    }
}
