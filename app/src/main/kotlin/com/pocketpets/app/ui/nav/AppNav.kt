package com.pocketpets.app.ui.nav

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.pocketpets.app.LocalDeepLinkPetId
import com.pocketpets.app.PocketPetsApp
import com.pocketpets.app.domain.speech.CatSpeech
import com.pocketpets.app.sound.GameSounds
import com.pocketpets.app.sound.Sound
import com.pocketpets.app.sound.SoundCue
import com.pocketpets.app.sound.isPhoneSilent
import com.pocketpets.app.ui.adopt.AdoptPetScreen
import com.pocketpets.app.ui.adopt.AdoptViewModel
import com.pocketpets.app.ui.pet.PetScreen
import com.pocketpets.app.ui.pet.PetViewModel
import com.pocketpets.app.ui.pixel.LocalClickSound
import com.pocketpets.app.ui.select.PetSelectorSheet
import com.pocketpets.app.ui.select.PetSelectorViewModel
import com.pocketpets.app.ui.settings.SettingsScreen
import com.pocketpets.app.ui.settings.SettingsViewModel
import kotlinx.coroutines.flow.first
import kotlinx.datetime.TimeZone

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

    // Decided once, when the first read lands. Until then the themed window
    // background shows, rather than a flash of the adoption screen.
    val start by produceState<String?>(initialValue = null, container) {
        val pets =
            container.petRepository
                .observeAll()
                .first()
        value = if (pets.isEmpty()) "adopt" else "pet"
    }

    CompositionLocalProvider(LocalClickSound provides { sounds.play(SoundCue(Sound.Tick)) }) {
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
                        nav.navigate("pet") { popUpTo("adopt") { inclusive = true } }
                    },
                )
            }
            composable("pet") {
                var sheetOpen by remember { mutableStateOf(false) }
                val deepLinkId = LocalDeepLinkPetId.current
                LaunchedEffect(deepLinkId) {
                    if (deepLinkId != null) container.petRepository.setActive(deepLinkId)
                }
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
                                initializer { PetSelectorViewModel(container.petRepository, container.clock) }
                            },
                    )
                PetScreen(
                    vm = petVm,
                    onOpenSettings = { nav.navigate("settings") },
                    onOpenSelector = { sheetOpen = true },
                    sounds = sounds,
                )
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
            composable("settings") {
                val vm: SettingsViewModel =
                    viewModel(
                        factory =
                            viewModelFactory {
                                initializer { SettingsViewModel(container.settings) }
                            },
                    )
                SettingsScreen(vm, onBack = { nav.popBackStack() })
            }
        }
    }
}
