package com.pocketpets.app.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/** Losing the settings is better than an app that can't start. */
internal val startAfreshWhenDamaged = ReplaceFileCorruptionHandler { emptyPreferences() }

private val Context.dataStore by preferencesDataStore("pocket_pets_settings", startAfreshWhenDamaged)

data class NotificationSettings(
    val masterOn: Boolean,
    val hungryOn: Boolean,
    val dirtyOn: Boolean,
    val sadOn: Boolean,
    val quietStartHour: Int,
    val quietEndHour: Int,
)

class SettingsDataStore internal constructor(
    private val store: DataStore<Preferences>,
) {
    constructor(context: Context) : this(context.dataStore)

    private object Keys {
        val MASTER = booleanPreferencesKey("notif_master_on")
        val HUNGRY = booleanPreferencesKey("notif_hungry_on")
        val DIRTY = booleanPreferencesKey("notif_dirty_on")
        val SAD = booleanPreferencesKey("notif_sad_on")
        val QUIET_START = intPreferencesKey("quiet_start_hour")
        val QUIET_END = intPreferencesKey("quiet_end_hour")
        val SOUNDS = booleanPreferencesKey("sounds_on")
        val VIBRATION = booleanPreferencesKey("vibration_on")

        fun notifyFlag(
            petId: Long,
            kind: String,
        ) = booleanPreferencesKey(notifyFlags(petId) + kind)

        /** What the flags of a pet start with. */
        fun notifyFlags(petId: Long) = "notif_flag_${petId}_"
    }

    val notificationSettings: Flow<NotificationSettings> =
        store.data.map { prefs ->
            NotificationSettings(
                masterOn = prefs[Keys.MASTER] ?: true,
                hungryOn = prefs[Keys.HUNGRY] ?: true,
                dirtyOn = prefs[Keys.DIRTY] ?: true,
                sadOn = prefs[Keys.SAD] ?: true,
                quietStartHour = prefs[Keys.QUIET_START] ?: 22,
                quietEndHour = prefs[Keys.QUIET_END] ?: 7,
            )
        }

    suspend fun setNotificationSettings(s: NotificationSettings) {
        store.edit {
            it[Keys.MASTER] = s.masterOn
            it[Keys.HUNGRY] = s.hungryOn
            it[Keys.DIRTY] = s.dirtyOn
            it[Keys.SAD] = s.sadOn
            it[Keys.QUIET_START] = s.quietStartHour
            it[Keys.QUIET_END] = s.quietEndHour
        }
    }

    val soundsOn: Flow<Boolean> = store.data.map { it[Keys.SOUNDS] ?: true }

    suspend fun setSoundsOn(on: Boolean) {
        store.edit { it[Keys.SOUNDS] = on }
    }

    val vibrationOn: Flow<Boolean> = store.data.map { it[Keys.VIBRATION] ?: true }

    suspend fun setVibrationOn(on: Boolean) {
        store.edit { it[Keys.VIBRATION] = on }
    }

    suspend fun isNotifyFlagSet(
        petId: Long,
        kind: String,
    ): Boolean =
        store.data
            .map { it[Keys.notifyFlag(petId, kind)] ?: false }
            .first()

    suspend fun setNotifyFlag(
        petId: Long,
        kind: String,
        value: Boolean,
    ) {
        store.edit { it[Keys.notifyFlag(petId, kind)] = value }
    }

    /** Nothing in the settings mentions this pet any more. */
    suspend fun forgetNotifyFlags(petId: Long) {
        store.edit { prefs ->
            prefs
                .asMap()
                .keys
                .filter { it.name.startsWith(Keys.notifyFlags(petId)) }
                .forEach { prefs.remove(it) }
        }
    }
}
