package com.pocketpets.app.ui.select

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pocketpets.app.data.repo.PetRepo
import com.pocketpets.app.domain.GrowthStage
import com.pocketpets.app.domain.Pet
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlin.time.Clock

class PetSelectorViewModel(
    private val repo: PetRepo,
    private val clock: Clock,
) : ViewModel() {
    val pets: Flow<List<Pet>> = repo.observeAll()

    fun stageOf(pet: Pet): GrowthStage = GrowthStage.fromAge(pet.bornAt, clock.now())

    fun ageInDays(pet: Pet): Int = (clock.now() - pet.bornAt).inWholeDays.toInt()

    fun rename(
        id: Long,
        name: String,
    ) {
        viewModelScope.launch { repo.rename(id, name) }
    }

    fun select(id: Long) {
        viewModelScope.launch { repo.setActive(id) }
    }
}
