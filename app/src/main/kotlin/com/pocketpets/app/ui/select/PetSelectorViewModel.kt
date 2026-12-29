package com.pocketpets.app.ui.select

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pocketpets.app.data.repo.PetRepo
import com.pocketpets.app.domain.GrowthStage
import com.pocketpets.app.domain.Pet
import com.pocketpets.app.work.NotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlin.time.Clock

class PetSelectorViewModel(
    private val repo: PetRepo,
    private val clock: Clock,
    private val notifications: NotificationHelper,
    /** Outlives this screen, so that nothing of a released pet stays behind. */
    private val appScope: CoroutineScope,
) : ViewModel() {
    val pets: Flow<List<Pet>> = repo.observeAll()

    /** Nobody lives here any more: the last pet has been released. */
    val isHomeEmpty: Flow<Boolean> = pets.map { it.isEmpty() }

    fun stageOf(pet: Pet): GrowthStage = GrowthStage.fromAge(pet.bornAt, clock.now())

    fun ageInDays(pet: Pet): Int = (clock.now() - pet.bornAt).inWholeDays.toInt()

    fun rename(
        id: Long,
        name: String,
    ) {
        viewModelScope.launch { repo.rename(id, name) }
    }

    fun release(id: Long) {
        appScope.launch {
            repo.release(id)
            notifications.forget(id)
        }
    }

    fun select(id: Long) {
        viewModelScope.launch { repo.setActive(id) }
    }
}
