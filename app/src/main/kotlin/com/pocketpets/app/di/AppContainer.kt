package com.pocketpets.app.di

import android.content.Context
import androidx.room.Room
import com.pocketpets.app.data.db.AppDatabase
import com.pocketpets.app.data.repo.CollectionRepo
import com.pocketpets.app.data.repo.CollectionRepository
import com.pocketpets.app.data.repo.PetRepository
import com.pocketpets.app.data.settings.SettingsDataStore
import com.pocketpets.app.sound.SoundPlayer
import com.pocketpets.app.sound.SoundPoolPlayer
import kotlinx.datetime.TimeZone
import kotlin.time.Clock

class AppContainer(
    context: Context,
) {
    private val appContext = context.applicationContext

    val clock: Clock = Clock.System

    val database: AppDatabase by lazy {
        Room
            .databaseBuilder(appContext, AppDatabase::class.java, "pocket_pets.db")
            .addMigrations(*AppDatabase.MIGRATIONS)
            .fallbackToDestructiveMigration(dropAllTables = true)
            .build()
    }

    val petRepository: PetRepository by lazy {
        PetRepository(database, clock, TimeZone.currentSystemDefault())
    }

    val collection: CollectionRepo by lazy {
        CollectionRepository(database, clock)
    }

    val settings: SettingsDataStore by lazy {
        SettingsDataStore(appContext)
    }

    /** Plays whatever it is given. The screens go through `GameSounds`, which knows when to be quiet. */
    val speaker: SoundPlayer by lazy {
        SoundPoolPlayer(appContext)
    }
}
