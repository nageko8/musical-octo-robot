package app.yoinks

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import yoinks.core.addToHistory
import yoinks.core.removeFromHistory

enum class ThemeMode { SYSTEM, LIGHT, DARK }

class Prefs(context: Context) {
    private val sp = context.getSharedPreferences("yoinks", Context.MODE_PRIVATE)

    private val _themeMode = MutableStateFlow(
        runCatching { ThemeMode.valueOf(sp.getString(KEY_THEME, null) ?: "") }.getOrDefault(ThemeMode.SYSTEM),
    )
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    fun setThemeMode(mode: ThemeMode) {
        _themeMode.value = mode
        sp.edit { putString(KEY_THEME, mode.name) }
    }

    private val _history = MutableStateFlow(
        sp.getString(KEY_HISTORY, null)?.split('\n')?.filter { it.isNotBlank() } ?: emptyList(),
    )
    val history: StateFlow<List<String>> = _history.asStateFlow()

    fun addHistory(url: String) = saveHistory { addToHistory(it, url) }

    fun removeHistory(url: String) = saveHistory { removeFromHistory(it, url) }

    private fun saveHistory(change: (List<String>) -> List<String>) {
        _history.update(change)
        sp.edit { putString(KEY_HISTORY, _history.value.joinToString("\n")) }
    }

    /** Epoch millis after which yt-dlp should check for updates again. */
    var nextUpdateCheckAt: Long
        get() = sp.getLong(KEY_NEXT_UPDATE, 0L)
        set(value) = sp.edit { putLong(KEY_NEXT_UPDATE, value) }

    private companion object {
        const val KEY_THEME = "theme"
        const val KEY_HISTORY = "history"
        const val KEY_NEXT_UPDATE = "next_update_check"
    }
}
