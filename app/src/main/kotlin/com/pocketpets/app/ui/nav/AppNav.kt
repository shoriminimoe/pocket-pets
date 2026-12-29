package com.pocketpets.app.ui.nav

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.createSavedStateHandle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.pocketpets.app.LocalNotificationTap
import com.pocketpets.app.PocketPetsApp
import com.pocketpets.app.domain.park.Find
import com.pocketpets.app.domain.park.WalkResult
import com.pocketpets.app.domain.speech.CatSpeech
import com.pocketpets.app.sound.GameSounds
import com.pocketpets.app.sound.Sound
import com.pocketpets.app.sound.SoundCue
import com.pocketpets.app.sound.isPhoneSilent
import com.pocketpets.app.ui.adopt.AdoptPetScreen
import com.pocketpets.app.ui.adopt.AdoptViewModel
import com.pocketpets.app.ui.haptics.GameHaptics
import com.pocketpets.app.ui.park.ParkScreen
import com.pocketpets.app.ui.park.ParkViewModel
import com.pocketpets.app.ui.pet.PetScreen
import com.pocketpets.app.ui.pet.PetViewModel
import com.pocketpets.app.ui.pixel.LocalClickSound
import com.pocketpets.app.ui.select.PetSelectorSheet
import com.pocketpets.app.ui.select.PetSelectorViewModel
import com.pocketpets.app.ui.settings.LicencesScreen
import com.pocketpets.app.ui.settings.SettingsScreen
import com.pocketpets.app.ui.settings.SettingsViewModel
import com.pocketpets.app.ui.shelf.CabinetSheet
import com.pocketpets.app.ui.shelf.ShelfViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.datetime.TimeZone

/** In place of a start destination: a route for it could be left again. */
private const val PETS_ARE_SAFE = "pets are safe"

private const val ROOM = "pet"
private const val PARK = "park/{petId}"

@Composable
fun AppNav() {
    val context = LocalContext.current
    val container = (context.applicationContext as PocketPetsApp).container
    val nav = rememberNavController()

    // Silent until the setting has been read, in case it is off.
    val soundsOn = container.settings.soundsOn.collectAsStateWithLifecycle(initialValue = false)
    val sounds =
        remember(context, container) {
            GameSounds(isOn = { soundsOn.value }, isPhoneSilent = context::isPhoneSilent, out = container.speaker)
        }

    // As with the sounds, still until the setting has been read.
    val vibrationOn = container.settings.vibrationOn.collectAsStateWithLifecycle(initialValue = false)
    val phone = LocalHapticFeedback.current
    val haptics = remember(phone) { GameHaptics(isOn = { vibrationOn.value }, out = phone) }

    // Each tap is followed once, or it would undo a switch to another pet on every return to the room.
    val tap = LocalNotificationTap.current
    var followed by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(tap) {
        if (tap == null || tap.number == followed || !container.canReadPets()) return@LaunchedEffect
        // Nothing happens if the pet is gone, not even on the screen.
        if (!container.petRepository.setActive(tap.petId)) return@LaunchedEffect
        // There is nowhere to go back from until the first screen is there. A walk goes on, and ends in the room.
        val here = nav.currentBackStackEntryFlow.first()
        if (here.destination.route != PARK) nav.popBackStack(ROOM, inclusive = false)
        followed = tap.number
    }

    // Decided once, when the first read lands. Until then the themed window
    // background shows, rather than a flash of the adoption screen.
    val start by produceState<String?>(initialValue = null, container) {
        if (!container.canReadPets()) {
            value = PETS_ARE_SAFE
            return@produceState
        }
        container.settle()
        val pets =
            container.petRepository
                .observeAll()
                .first()
        value = if (pets.isEmpty()) "adopt" else ROOM
    }

    if (start == PETS_ARE_SAFE) {
        PetsAreSafeScreen()
        return
    }

    CompositionLocalProvider(
        LocalClickSound provides { sounds.play(SoundCue(Sound.Tick)) },
        LocalHapticFeedback provides haptics,
    ) {
        NavHost(navController = nav, startDestination = start ?: return@CompositionLocalProvider) {
            composable("adopt") {
                val vm: AdoptViewModel =
                    viewModel(
                        factory =
                            viewModelFactory {
                                initializer { AdoptViewModel(container.petRepository) }
                            },
                    )
                AdoptPetScreen(
                    vm = vm,
                    onAdopt = { _ ->
                        nav.navigate(ROOM) {
                            popUpTo("adopt") { inclusive = true }
                            // Back to the room that is there already, if the player came from it.
                            launchSingleTop = true
                        }
                    },
                    sounds = sounds,
                )
            }
            composable(ROOM) { entry ->
                // A new tap closes both, to show its pet.
                var sheetOpen by remember(followed) { mutableStateOf(false) }
                var cabinetOpen by remember(followed) { mutableStateOf(false) }
                val petVm: PetViewModel =
                    viewModel(
                        factory =
                            viewModelFactory {
                                initializer {
                                    PetViewModel(
                                        repo = container.petRepository,
                                        clock = container.clock,
                                        zone = TimeZone.currentSystemDefault(),
                                        speech = CatSpeech,
                                    )
                                }
                            },
                    )
                val selVm: PetSelectorViewModel =
                    viewModel(
                        factory =
                            viewModelFactory {
                                initializer {
                                    PetSelectorViewModel(
                                        container.petRepository,
                                        container.clock,
                                        container.notifications,
                                        container.appScope,
                                    )
                                }
                            },
                    )
                val shelfVm: ShelfViewModel =
                    viewModel(
                        factory =
                            viewModelFactory {
                                initializer { ShelfViewModel(container.collection, container.petRepository.observeActive().map { it?.id }) }
                            },
                    )
                // The goodbye comes first. It is over when the sheet is closed, however that happens.
                val isHomeEmpty by selVm.isHomeEmpty.collectAsStateWithLifecycle(initialValue = false)
                if (isHomeEmpty && !sheetOpen) {
                    LaunchedEffect(Unit) { nav.navigate("adopt") { popUpTo(ROOM) { inclusive = true } } }
                }
                val treasures by shelfVm.treasures.collectAsStateWithLifecycle()
                LaunchedEffect(entry, petVm) {
                    entry.savedStateHandle.takeWalk()?.let(petVm::onHomecoming)
                }
                PetScreen(
                    vm = petVm,
                    onOpenSettings = { nav.navigate("settings") },
                    onOpenSelector = { sheetOpen = true },
                    sounds = sounds,
                    treasures = treasures,
                    onOpenShelf = { cabinetOpen = true },
                    onGoOut = {
                        petVm.state.value.pet
                            ?.let { nav.navigate("park/${it.id}") { launchSingleTop = true } }
                    },
                )
                if (cabinetOpen) CabinetSheet(shelfVm, onDismiss = { cabinetOpen = false })
                if (sheetOpen) {
                    PetSelectorSheet(
                        vm = selVm,
                        onSelect = { sheetOpen = false },
                        onAdopt = {
                            sheetOpen = false
                            nav.navigate("adopt")
                        },
                        onDismiss = { sheetOpen = false },
                    )
                }
            }
            composable(PARK, listOf(navArgument("petId") { type = NavType.LongType })) { entry ->
                val vm: ParkViewModel =
                    viewModel(
                        factory =
                            viewModelFactory {
                                initializer {
                                    ParkViewModel(
                                        petId = checkNotNull(entry.arguments).getLong("petId"),
                                        repo = container.petRepository,
                                        collection = container.collection,
                                        clock = container.clock,
                                        zone = TimeZone.currentSystemDefault(),
                                        speech = CatSpeech,
                                        saved = createSavedStateHandle(),
                                        appScope = container.appScope,
                                    )
                                }
                            },
                    )
                ParkScreen(
                    vm = vm,
                    onHome = { walk ->
                        if (walk != null) nav.previousBackStackEntry?.savedStateHandle?.putWalk(walk)
                        nav.popBackStack()
                    },
                    sounds = sounds,
                )
            }
            composable("settings") {
                val vm: SettingsViewModel =
                    viewModel(
                        factory =
                            viewModelFactory {
                                initializer { SettingsViewModel(container.settings) }
                            },
                    )
                SettingsScreen(
                    vm,
                    onBack = { nav.popBackStack() },
                    onOpenLicences = { nav.navigate("licences") { launchSingleTop = true } },
                )
            }
            composable("licences") {
                LicencesScreen(onBack = { nav.popBackStack() })
            }
        }
    }
}

/** Leaves word of a walk for the living room, which is told once, with [takeWalk]. */
private fun SavedStateHandle.putWalk(walk: WalkResult) {
    this["walk"] = arrayListOf(walk.petId.toString(), walk.searches.toString(), walk.find?.name.orEmpty(), walk.eaten.toString())
}

private fun SavedStateHandle.takeWalk(): WalkResult? =
    remove<ArrayList<String>>("walk")?.let { (petId, searches, find, eaten) ->
        WalkResult(petId.toLong(), searches.toInt(), Find.entries.firstOrNull { it.name == find }, eaten.toInt())
    }
