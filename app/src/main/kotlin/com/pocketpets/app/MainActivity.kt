package com.pocketpets.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import com.pocketpets.app.ui.nav.AppNav
import com.pocketpets.app.ui.theme.PocketPetsTheme

/** The player tapped a notification about this pet. The [number] tells two taps for the same pet apart. */
data class NotificationTap(
    val petId: Long,
    val number: Int,
)

/** The last tap on a notification, also long after it was followed. */
val LocalNotificationTap = compositionLocalOf<NotificationTap?> { null }

class MainActivity : ComponentActivity() {
    private val notifPermission =
        registerForActivityResult(
            ActivityResultContracts.RequestPermission(),
        ) { /* result ignored — UI fallback already shown when denied */ }

    private var tap by mutableStateOf<NotificationTap?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        // The room is always lit, so system bar icons stay dark on it.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        // The volume keys set the volume of the game, even while it is quiet.
        volumeControlStream = AudioManager.STREAM_MUSIC
        requestNotifPermissionIfNeeded()
        // The intent stays the same when the phone is turned, or when the app comes back from the recent
        // apps. The tap in it is over by then, so what was saved counts, and never the intent.
        if (savedInstanceState != null) {
            tap = savedInstanceState.tap()
        } else if (intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0) {
            follow(intent)
        }
        setContent {
            PocketPetsTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    CompositionLocalProvider(LocalNotificationTap provides tap) {
                        AppNav()
                    }
                }
            }
        }
    }

    /** A tap while the app is running, on the screen or not. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        follow(intent)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        tap?.let {
            outState.putLong(TAPPED_PET, it.petId)
            outState.putInt(TAP_NUMBER, it.number)
        }
    }

    private fun Bundle.tap() = if (containsKey(TAP_NUMBER)) NotificationTap(getLong(TAPPED_PET), getInt(TAP_NUMBER)) else null

    private fun follow(intent: Intent) {
        val petId = intent.getLongExtra("petId", -1L)
        if (petId > 0) tap = NotificationTap(petId, number = (tap?.number ?: 0) + 1)
    }

    private fun requestNotifPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            if (granted != PackageManager.PERMISSION_GRANTED) {
                notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    private companion object {
        const val TAPPED_PET = "tapped_pet"
        const val TAP_NUMBER = "tap_number"
    }
}
