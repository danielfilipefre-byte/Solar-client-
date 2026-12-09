package com.solarclient.launcher.ui

import com.solarclient.launcher.core.account.OfflineModePolicy
import com.solarclient.launcher.core.hardware.DeviceSpecs
import com.solarclient.launcher.core.profile.MemoryBudgetResult
import com.solarclient.launcher.core.profile.SafeMemoryCalculator
import com.solarclient.launcher.core.profile.SolarPerformanceProfile
import com.solarclient.launcher.core.version.MinecraftCompatibilityCatalog
import com.solarclient.launcher.core.version.MinecraftVersionPreset

enum class SolarTab(val labelPt: String) {
    HOME("Início"),
    PROFILES("Perfis & FPS"),
    ACCOUNTS("Contas"),
    HARDWARE("Hardware")
}

data class SolarUiState(
    val currentTab: SolarTab = SolarTab.HOME,
    val selectedProfile: SolarPerformanceProfile = SolarPerformanceProfile.BALANCED,
    val selectedVersion: MinecraftVersionPreset = MinecraftCompatibilityCatalog.featuredVersions.first(),
    val amoledTrueBlack: Boolean = true,
    val prefer120HzUi: Boolean = true,
    val deviceSpecs: DeviceSpecs,
    val memoryBudget: MemoryBudgetResult,
    val hasValidatedMicrosoftLicense: Boolean = false
)

object SolarStateFactory {
    fun createInitialState(specs: DeviceSpecs): SolarUiState {
        val defaultProfile = SolarPerformanceProfile.BALANCED
        val budget = SafeMemoryCalculator.calculate(
            totalRamMb = specs.totalRamMb,
            availableRamMb = specs.availableRamMb,
            profile = defaultProfile,
            isLowRamDevice = specs.isLowRamDevice
        )
        return SolarUiState(
            selectedProfile = defaultProfile,
            selectedVersion = MinecraftCompatibilityCatalog.featuredVersions.first(), // 1.21.11
            deviceSpecs = specs,
            memoryBudget = budget,
            hasValidatedMicrosoftLicense = false // Etapa 3 conectará a validação real OAuth2
        )
    }

    fun updateProfile(state: SolarUiState, newProfile: SolarPerformanceProfile): SolarUiState {
        val updatedBudget = SafeMemoryCalculator.calculate(
            totalRamMb = state.deviceSpecs.totalRamMb,
            availableRamMb = state.deviceSpecs.availableRamMb,
            profile = newProfile,
            isLowRamDevice = state.deviceSpecs.isLowRamDevice
        )
        return state.copy(
            selectedProfile = newProfile,
            memoryBudget = updatedBudget
        )
    }

    fun offlineStatusSummary(hasValidatedMicrosoftLicense: Boolean): String {
        return if (hasValidatedMicrosoftLicense) {
            "Liberado neste aparelho para uso legítimo sem internet."
        } else {
            OfflineModePolicy.OFFLINE_UNLOCK_REQUIREMENT
        }
    }
}
