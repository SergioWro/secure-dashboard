package com.thread.app.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Non-secret preferences. */
class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val _appLock = MutableStateFlow(prefs.getBoolean(KEY_LOCK, false))
    val appLock: StateFlow<Boolean> = _appLock.asStateFlow()

    fun setAppLock(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_LOCK, enabled).apply()
        _appLock.value = enabled
    }

    private companion object { const val KEY_LOCK = "app_lock" }
}
