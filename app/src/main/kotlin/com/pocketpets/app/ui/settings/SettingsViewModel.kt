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

    private val _soundsOn = MutableStateFlow<Boolean?>(null)
    val soundsOn: StateFlow<Boolean?> = _soundsOn

    private val _vibrationOn = MutableStateFlow<Boolean?>(null)
    val vibrationOn: StateFlow<Boolean?> = _vibrationOn

    init {
        viewModelScope.launch {
            _soundsOn.value = store.soundsOn.first()
            _vibrationOn.value = store.vibrationOn.first()
            _settings.value = store.notificationSettings.first()
        }
    }

    fun update(s: NotificationSettings) {
        _settings.value = s
        viewModelScope.launch { store.setNotificationSettings(s) }
    }

    fun setSoundsOn(on: Boolean) {
        _soundsOn.value = on
        viewModelScope.launch { store.setSoundsOn(on) }
    }

    fun setVibrationOn(on: Boolean) {
        _vibrationOn.value = on
        viewModelScope.launch { store.setVibrationOn(on) }
    }
}
