package com.pocketpets.app.data.settings

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SettingsDataStoreTest {
    @get:Rule val folder = TemporaryFolder()

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test fun `sounds are on until switched off, and stay off`() =
        runTest {
            val store = SettingsDataStore(context)
            assertThat(store.soundsOn.first()).isTrue()
            try {
                store.setSoundsOn(false)
                store.setNotificationSettings(store.notificationSettings.first())
                assertThat(SettingsDataStore(context).soundsOn.first()).isFalse()
            } finally {
                // All tests in a process share one store.
                store.setSoundsOn(true)
            }
        }

    @Test fun `vibration is on until switched off, and stays off`() =
        runTest {
            val store = SettingsDataStore(context)
            assertThat(store.vibrationOn.first()).isTrue()
            try {
                store.setVibrationOn(false)
                assertThat(SettingsDataStore(context).vibrationOn.first()).isFalse()
                assertThat(store.soundsOn.first()).isTrue()
            } finally {
                // All tests in a process share one store.
                store.setVibrationOn(true)
            }
        }

    @Test fun `a damaged settings file goes back to the defaults`() =
        runTest {
            val file = folder.newFile("damaged.preferences_pb").apply { writeText("not a settings file") }
            val store =
                SettingsDataStore(PreferenceDataStoreFactory.create(startAfreshWhenDamaged, scope = backgroundScope) { file })
            assertThat(store.soundsOn.first()).isTrue()
            store.setSoundsOn(false)
            assertThat(store.soundsOn.first()).isFalse()
        }
}
