package com.example.util

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

enum class AppThemeMode(val code: String) {
    SYSTEM("system"),
    LIGHT("light"),
    DARK("dark");

    fun next(): AppThemeMode = when (this) {
        SYSTEM -> LIGHT
        LIGHT -> DARK
        DARK -> SYSTEM
    }

    companion object {
        fun fromCode(code: String?): AppThemeMode =
            entries.firstOrNull { it.code == code } ?: SYSTEM
    }
}

private val Context.themeDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "qr_master_theme_prefs"
)

object ThemeManager {
    private val KEY_THEME_MODE = stringPreferencesKey("app_theme_mode")
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var initialized = false

    private val _themeMode = MutableStateFlow(AppThemeMode.SYSTEM)
    val themeMode: StateFlow<AppThemeMode> = _themeMode.asStateFlow()

    fun init(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            val appContext = context.applicationContext
            val initial = runCatching {
                runBlocking(Dispatchers.IO) {
                    appContext.themeDataStore.data.firstOrNull()?.get(KEY_THEME_MODE)
                }
            }.getOrNull()
            _themeMode.value = AppThemeMode.fromCode(initial)
            initialized = true

            ioScope.launch {
                runCatching {
                    appContext.themeDataStore.data.collect { prefs ->
                        _themeMode.value = AppThemeMode.fromCode(prefs[KEY_THEME_MODE])
                    }
                }
            }
        }
    }

    fun setThemeMode(context: Context, mode: AppThemeMode) {
        _themeMode.value = mode
        val appContext = context.applicationContext
        ioScope.launch {
            runCatching {
                appContext.themeDataStore.edit { prefs ->
                    prefs[KEY_THEME_MODE] = mode.code
                }
            }
        }
    }

    fun cycleThemeMode(context: Context) {
        setThemeMode(context, _themeMode.value.next())
    }
}
