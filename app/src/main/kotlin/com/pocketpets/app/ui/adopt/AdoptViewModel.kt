package com.pocketpets.app.ui.adopt

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pocketpets.app.data.repo.PetRepo
import com.pocketpets.app.domain.Coat
import com.pocketpets.app.domain.Litters
import com.pocketpets.app.domain.PetName
import com.pocketpets.app.domain.Species
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.random.Random

data class AdoptState(
    val name: String = "",
    val species: Species = Species.CAT,
    /** The kittens to choose from. */
    val litter: List<Coat>,
    val picked: Coat? = null,
) {
    val canSubmit get() = picked != null && PetName.isValid(name)
}

class AdoptViewModel(
    private val repo: PetRepo,
    rng: Random = Random.Default,
) : ViewModel() {
    private val litters = Litters(rng)
    private val _state = MutableStateFlow(AdoptState(litter = litters.next()))
    val state: StateFlow<AdoptState> = _state

    fun setName(s: String) {
        _state.update { it.copy(name = s) }
    }

    fun pick(coat: Coat) {
        _state.update { if (coat in it.litter) it.copy(picked = coat) else it }
    }

    /** The name stays: it was meant for whoever comes home. */
    fun meetAnotherLitter() {
        val litter = litters.next()
        _state.update { it.copy(litter = litter, picked = null) }
    }

    fun adopt(onDone: (Long) -> Unit) {
        val s = _state.value
        val coat = s.picked ?: return
        if (!s.canSubmit) return
        viewModelScope.launch {
            val id = repo.adopt(s.name, s.species, coat)
            onDone(id)
        }
    }
}
