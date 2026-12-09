package com.solarclient.launcher.ui

import com.solarclient.launcher.BuildConfig
import com.solarclient.launcher.core.account.OfflineLaunchSession
import com.solarclient.launcher.core.account.OfflineModePolicy
import com.solarclient.launcher.core.auth.DeviceCodeChallenge
import com.solarclient.launcher.core.download.DownloadProgressSnapshot
import com.solarclient.launcher.core.download.MojangManifestEntry
import com.solarclient.launcher.core.hardware.DeviceSpecs
import com.solarclient.launcher.core.instance.SolarInstance
import com.solarclient.launcher.core.profile.MemoryBudgetResult
import com.solarclient.launcher.core.profile.SafeMemoryCalculator
import com.solarclient.launcher.core.profile.SolarPerformanceProfile
import com.solarclient.launcher.core.security.MicrosoftClientIdResolver
import com.solarclient.launcher.core.security.ValidatedMinecraftAccount

enum class SolarTab(val labelPt: String) {
    HOME("Início"),
    INSTANCES("Instâncias"),
    MODULES("Módulos"),
    PROFILES("Perfis & FPS"),
    ACCOUNTS("Contas"),
    HARDWARE("Hardware")
}

data class SolarUiState(
    val currentTab: SolarTab = SolarTab.HOME,
    val selectedProfile: SolarPerformanceProfile = SolarPerformanceProfile.BALANCED,
    val amoledTrueBlack: Boolean = true,
    val prefer120HzUi: Boolean = true,
    val deviceSpecs: DeviceSpecs,
    val memoryBudget: MemoryBudgetResult,
    // Contas e Autenticação (Etapa 3)
    val validatedAccount: ValidatedMinecraftAccount? = null,
    val activeOfflineSession: OfflineLaunchSession? = null,
    val customMicrosoftClientId: String = "",
    val activeDeviceChallenge: DeviceCodeChallenge? = null,
    val isSigningIn: Boolean = false,
    val authStatusMessagePt: String? = null,
    val isAuthPendingMojangApproval: Boolean = false,
    // Instâncias e Catálogo Mojang (Etapa 3)
    val instances: List<SolarInstance> = emptyList(),
    val selectedInstanceId: String = "",
    val mojangCatalog: List<MojangManifestEntry> = emptyList(),
    val showSnapshotsInCatalog: Boolean = false,
    val isFetchingCatalog: Boolean = false,
    val activeDownloadProgress: DownloadProgressSnapshot? = null,
    val downloaderStatusMessagePt: String? = null,
    // Módulos estilo Lunar Client
    val moduleState: com.solarclient.launcher.core.modules.ModuleToggleState = com.solarclient.launcher.core.modules.ModuleToggleState()
) {
    val hasValidatedMicrosoftLicense: Boolean
        get() = OfflineModePolicy.canUseLegitimateOfflineMode(validatedAccount)

    val effectiveMicrosoftClientId: String?
        get() = MicrosoftClientIdResolver.resolveEffectiveClientId(
            customClientIdInApp = customMicrosoftClientId,
            buildConfigClientId = BuildConfig.MICROSOFT_CLIENT_ID
        )

    val selectedInstance: SolarInstance?
        get() = instances.firstOrNull { it.id == selectedInstanceId } ?: instances.firstOrNull()
}

object SolarStateFactory {

    fun createInitialState(
        specs: DeviceSpecs,
        savedAccount: ValidatedMinecraftAccount?,
        savedCustomClientId: String,
        initialInstances: List<SolarInstance>
    ): SolarUiState {
        val primaryInstance = initialInstances.firstOrNull()
        val defaultProfile = primaryInstance?.performanceProfile ?: SolarPerformanceProfile.BALANCED
        val budget = SafeMemoryCalculator.calculate(
            totalRamMb = specs.totalRamMb,
            availableRamMb = specs.availableRamMb,
            profile = defaultProfile,
            isLowRamDevice = specs.isLowRamDevice
        )
        return SolarUiState(
            selectedProfile = defaultProfile,
            deviceSpecs = specs,
            memoryBudget = budget,
            validatedAccount = savedAccount,
            customMicrosoftClientId = savedCustomClientId,
            instances = initialInstances,
            selectedInstanceId = primaryInstance?.id.orEmpty()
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

    fun offlineStatusSummary(account: ValidatedMinecraftAccount?): String {
        return if (OfflineModePolicy.canUseLegitimateOfflineMode(account)) {
            "Liberado neste aparelho para a conta validada ${account?.minecraftUsername} (${account?.minecraftUuid})."
        } else {
            OfflineModePolicy.OFFLINE_UNLOCK_REQUIREMENT
        }
    }
}
