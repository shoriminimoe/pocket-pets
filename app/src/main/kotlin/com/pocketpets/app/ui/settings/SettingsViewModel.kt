package com.pocketpets.app.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pocketpets.app.data.settings.NotificationSettings
import com.pocketpets.app.data.settings.SettingsDataStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class SettingsViewModel(
    private val store: SettingsDataStore,
) : ViewModel() {
    private val _settings = MutableStateFlow<NotificationSettings?>(null)
    val settings: StateFlow<NotificationSettings?> = _settings

    init {
        viewModelScope.launch {
            _settings.value = store.notificationSettings.first()
        }
    }

    fun update(s: NotificationSettings) {
        _settings.value = s
        viewModelScope.launch { store.setNotificationSettings(s) }
    }
}
