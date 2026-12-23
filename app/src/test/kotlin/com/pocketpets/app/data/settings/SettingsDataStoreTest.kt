package com.pocketpets.app.data.settings

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SettingsDataStoreTest {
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
}
