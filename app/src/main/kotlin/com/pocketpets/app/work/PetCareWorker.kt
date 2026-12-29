package com.pocketpets.app.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.pocketpets.app.PocketPetsApp
import com.pocketpets.app.data.repo.PetRepo
import com.pocketpets.app.data.settings.SettingsDataStore
import kotlinx.coroutines.flow.first

class PetCareWorker(
    appContext: Context,
    params: WorkerParameters,
    private val repo: PetRepo,
    private val settings: SettingsDataStore,
    private val notifications: NotificationHelper,
    private val canReadPets: suspend () -> Boolean,
) : CoroutineWorker(appContext, params) {
    constructor(appContext: Context, params: WorkerParameters) : this(
        appContext,
        params,
        repo = (appContext.applicationContext as PocketPetsApp).container.petRepository,
        settings = (appContext.applicationContext as PocketPetsApp).container.settings,
        notifications =
            NotificationHelper(
                appContext,
                (appContext.applicationContext as PocketPetsApp).container.settings,
            ),
        canReadPets = (appContext.applicationContext as PocketPetsApp).container::canReadPets,
    )

    override suspend fun doWork(): Result {
        // The app itself tells the player. There is nothing to do until it is updated.
        if (!canReadPets()) return Result.success()
        val pets = repo.observeAll().first()
        val ns = settings.notificationSettings.first()
        for (pet in pets) {
            repo.runDecayTick(pet.id)
            val refreshed = repo.getById(pet.id) ?: continue
            notifications.maybeNotify(refreshed, ns)
            // The player may have released it in the meantime.
            if (repo.getById(pet.id) == null) notifications.forget(pet.id)
        }
        return Result.success()
    }
}
