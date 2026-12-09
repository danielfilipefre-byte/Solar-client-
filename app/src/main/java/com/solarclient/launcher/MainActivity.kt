package com.solarclient.launcher

import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.solarclient.launcher.core.account.OfflineModePolicy
import com.solarclient.launcher.core.auth.AuthStepResult
import com.solarclient.launcher.core.auth.MicrosoftMinecraftAuthService
import com.solarclient.launcher.core.download.DownloadTaskResult
import com.solarclient.launcher.core.download.OfficialContentDownloader
import com.solarclient.launcher.core.hardware.HardwareDetector
import com.solarclient.launcher.core.instance.SolarInstanceManager
import com.solarclient.launcher.core.profile.SafeMemoryCalculator
import com.solarclient.launcher.core.security.AndroidKeystoreVault
import com.solarclient.launcher.ui.SolarStateFactory
import com.solarclient.launcher.ui.screens.SolarMainScreen
import com.solarclient.launcher.ui.theme.SolarClientTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        val initialSpecs = HardwareDetector.detect(applicationContext)
        val keystoreVault = AndroidKeystoreVault(applicationContext)
        val instanceManager = SolarInstanceManager(applicationContext.filesDir)
        val authService = MicrosoftMinecraftAuthService()
        val downloader = OfficialContentDownloader()

        val savedAccount = keystoreVault.loadAccount()
        val savedCustomClientId = keystoreVault.loadCustomClientId()
        val initialInstances = instanceManager.ensureDefaultPrimaryInstance()

        setContent {
            val scope = rememberCoroutineScope()
            var signInJob by remember { mutableStateOf<Job?>(null) }

            var uiState by remember {
                mutableStateOf(
                    SolarStateFactory.createInitialState(
                        specs = initialSpecs,
                        savedAccount = savedAccount,
                        savedCustomClientId = savedCustomClientId,
                        initialInstances = initialInstances
                    )
                )
            }

            val selectedInstance = uiState.selectedInstance
            val installedMods = remember(selectedInstance?.id, selectedInstance?.installedModCount) {
                selectedInstance?.let { instanceManager.listInstalledModFileNames(it.id) }.orEmpty()
            }
            val optionsTxtPreview = remember(
                selectedInstance?.id,
                selectedInstance?.performanceProfile,
                selectedInstance?.status
            ) {
                selectedInstance?.let {
                    val file = File(instanceManager.getGameDirectory(it.id), "options.txt")
                    if (file.exists()) file.readText(Charsets.UTF_8).trim() else ""
                }.orEmpty()
            }

            LaunchedEffect(uiState.prefer120HzUi) {
                applyHighRefreshRatePreference(preferHighHz = uiState.prefer120HzUi)
            }

            SolarClientTheme(amoledPitchBlack = uiState.amoledTrueBlack) {
                SolarMainScreen(
                    state = uiState,
                    installedModsForSelected = installedMods,
                    optionsTxtPreview = optionsTxtPreview,
                    onSelectTab = { tab -> uiState = uiState.copy(currentTab = tab) },
                    onSelectProfile = { profile ->
                        val updatedState = SolarStateFactory.updateProfile(uiState, profile)
                        val active = updatedState.selectedInstance
                        val updatedInstances = if (active != null) {
                            val rewritten = instanceManager.applyProfileToInstance(active, profile)
                            updatedState.instances.map { if (it.id == rewritten.id) rewritten else it }
                        } else {
                            updatedState.instances
                        }
                        uiState = updatedState.copy(instances = updatedInstances)
                    },
                    onToggleAmoled = { enabled ->
                        uiState = uiState.copy(amoledTrueBlack = enabled)
                    },
                    onToggle120Hz = { enabled ->
                        uiState = uiState.copy(prefer120HzUi = enabled)
                    },
                    onRefreshHardware = {
                        val refreshedSpecs = HardwareDetector.detect(applicationContext)
                        val refreshedBudget = SafeMemoryCalculator.calculate(
                            totalRamMb = refreshedSpecs.totalRamMb,
                            availableRamMb = refreshedSpecs.availableRamMb,
                            profile = uiState.selectedProfile,
                            isLowRamDevice = refreshedSpecs.isLowRamDevice
                        )
                        uiState = uiState.copy(
                            deviceSpecs = refreshedSpecs,
                            memoryBudget = refreshedBudget
                        )
                    },
                    onSaveCustomClientId = { rawClientId ->
                        val cleaned = rawClientId.trim()
                        keystoreVault.saveCustomClientId(cleaned)
                        uiState = uiState.copy(
                            customMicrosoftClientId = cleaned,
                            authStatusMessagePt = if (cleaned.isBlank()) {
                                "Client ID customizado limpo (usando Secret do APK se configurado)."
                            } else {
                                "Application (client) ID salvo no aparelho."
                            },
                            isAuthPendingMojangApproval = false
                        )
                    },
                    onStartMicrosoftDeviceSignIn = {
                        val clientId = uiState.effectiveMicrosoftClientId
                        if (clientId == null) {
                            uiState = uiState.copy(
                                authStatusMessagePt = "Configure um Application (client) ID válido antes de iniciar o login."
                            )
                        } else {
                            signInJob?.cancel()
                            signInJob = scope.launch {
                                uiState = uiState.copy(
                                    isSigningIn = true,
                                    authStatusMessagePt = "Solicitando código de dispositivo à Microsoft...",
                                    isAuthPendingMojangApproval = false
                                )
                                val challengeRes = withContext(Dispatchers.IO) {
                                    authService.requestDeviceCode(clientId)
                                }
                                when (challengeRes) {
                                    is AuthStepResult.Failure -> {
                                        uiState = uiState.copy(
                                            isSigningIn = false,
                                            activeDeviceChallenge = null,
                                            authStatusMessagePt = challengeRes.userMessagePt
                                        )
                                    }

                                    is AuthStepResult.Success -> {
                                        val challenge = challengeRes.value
                                        uiState = uiState.copy(
                                            activeDeviceChallenge = challenge,
                                            authStatusMessagePt = "Aguardando confirmação do código em microsoft.com/link..."
                                        )
                                        val finalRes = withContext(Dispatchers.IO) {
                                            authService.pollAndCompleteSignIn(
                                                clientId = clientId,
                                                challenge = challenge,
                                                onProgressPt = { stepMsg ->
                                                    uiState = uiState.copy(authStatusMessagePt = stepMsg)
                                                }
                                            )
                                        }
                                        when (finalRes) {
                                            is AuthStepResult.Success -> {
                                                withContext(Dispatchers.IO) {
                                                    keystoreVault.saveAccount(finalRes.value)
                                                }
                                                uiState = uiState.copy(
                                                    isSigningIn = false,
                                                    activeDeviceChallenge = null,
                                                    validatedAccount = finalRes.value,
                                                    authStatusMessagePt = "Bem-vindo, ${finalRes.value.minecraftUsername}! Licença oficial validada e Modo Offline Legítimo liberado.",
                                                    isAuthPendingMojangApproval = false
                                                )
                                            }

                                            is AuthStepResult.Failure -> {
                                                uiState = uiState.copy(
                                                    isSigningIn = false,
                                                    activeDeviceChallenge = null,
                                                    authStatusMessagePt = finalRes.userMessagePt,
                                                    isAuthPendingMojangApproval = finalRes.isPendingMojangApproval
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    },
                    onCancelMicrosoftSignIn = {
                        signInJob?.cancel()
                        uiState = uiState.copy(
                            isSigningIn = false,
                            activeDeviceChallenge = null,
                            authStatusMessagePt = "Login cancelado pelo usuário."
                        )
                    },
                    onSignOutAccount = {
                        signInJob?.cancel()
                        keystoreVault.clearAccount()
                        uiState = uiState.copy(
                            validatedAccount = null,
                            activeOfflineSession = null,
                            authStatusMessagePt = "Sessão encerrada e tokens removidos do Android Keystore. Modo Offline bloqueado novamente."
                        )
                    },
                    onActivateLegitimateOfflineMode = {
                        val session = OfflineModePolicy.createLegitimateOfflineSession(uiState.validatedAccount)
                        uiState = if (session != null) {
                            uiState.copy(
                                activeOfflineSession = session,
                                authStatusMessagePt = "Sessão Offline Legítima ativada para ${session.username} (Singleplayer / LAN)."
                            )
                        } else {
                            uiState.copy(
                                authStatusMessagePt = "Modo Offline bloqueado: valide sua conta Microsoft oficial primeiro."
                            )
                        }
                    },
                    onFetchMojangCatalog = {
                        scope.launch {
                            uiState = uiState.copy(
                                isFetchingCatalog = true,
                                downloaderStatusMessagePt = "Consultando version_manifest_v2.json oficial da Mojang..."
                            )
                            val res = withContext(Dispatchers.IO) { downloader.fetchMojangCatalog() }
                            uiState = when (res) {
                                is DownloadTaskResult.Success -> uiState.copy(
                                    isFetchingCatalog = false,
                                    mojangCatalog = res.data,
                                    downloaderStatusMessagePt = "Catálogo oficial Mojang carregado (${res.data.size} versões, 1.21.11 em destaque)."
                                )

                                is DownloadTaskResult.Failure -> uiState.copy(
                                    isFetchingCatalog = false,
                                    downloaderStatusMessagePt = res.errorMessagePt
                                )
                            }
                        }
                    },
                    onToggleSnapshotsInCatalog = { show ->
                        uiState = uiState.copy(showSnapshotsInCatalog = show)
                    },
                    onCreateInstance = { name, mcVersion, loader, boostPack ->
                        val created = instanceManager.createInstance(
                            displayName = name,
                            minecraftVersion = mcVersion,
                            loaderType = loader,
                            includeSolarBoostPack = boostPack,
                            profile = uiState.selectedProfile
                        )
                        val refreshedList = instanceManager.loadAllInstances()
                        uiState = uiState.copy(
                            instances = refreshedList,
                            selectedInstanceId = created.id,
                            downloaderStatusMessagePt = "Instância '${created.displayName}' criada com pasta isolada e options.txt gravado."
                        )
                    },
                    onSelectInstance = { instanceId ->
                        val chosen = uiState.instances.firstOrNull { it.id == instanceId }
                        uiState = if (chosen != null) {
                            val updatedProfileState = SolarStateFactory.updateProfile(
                                uiState,
                                chosen.performanceProfile
                            )
                            updatedProfileState.copy(selectedInstanceId = chosen.id)
                        } else {
                            uiState
                        }
                    },
                    onDeleteInstance = { instanceId ->
                        instanceManager.deleteInstance(instanceId)
                        val remaining = instanceManager.ensureDefaultPrimaryInstance()
                        uiState = uiState.copy(
                            instances = remaining,
                            selectedInstanceId = remaining.first().id
                        )
                    },
                    onToggleModule = { moduleId ->
                        uiState = uiState.copy(moduleState = uiState.moduleState.toggled(moduleId))
                    },
                    onDownloadAndVerifyInstance = { targetInstance ->
                        scope.launch {
                            val markingInstalling = instanceManager.updateInstanceInstallationState(
                                instance = targetInstance,
                                status = com.solarclient.launcher.core.instance.InstanceReadyStatus.INSTALLING
                            )
                            uiState = uiState.copy(
                                instances = uiState.instances.map {
                                    if (it.id == markingInstalling.id) markingInstalling else it
                                },
                                downloaderStatusMessagePt = null
                            )

                            val result = withContext(Dispatchers.IO) {
                                downloader.installOrVerifyInstance(
                                    instance = markingInstalling,
                                    instanceManager = instanceManager,
                                    manifestCatalog = uiState.mojangCatalog,
                                    onProgress = { progress ->
                                        uiState = uiState.copy(activeDownloadProgress = progress)
                                    }
                                )
                            }

                            when (result) {
                                is DownloadTaskResult.Success -> {
                                    val all = instanceManager.loadAllInstances()
                                    uiState = uiState.copy(
                                        activeDownloadProgress = null,
                                        instances = all,
                                        downloaderStatusMessagePt = "Sucesso! ${result.data.displayName} baixada e verificada por SHA-1/SHA-512 (${result.data.installedModCount} mods)."
                                    )
                                }

                                is DownloadTaskResult.Failure -> {
                                    val reverted = instanceManager.updateInstanceInstallationState(
                                        instance = targetInstance,
                                        status = com.solarclient.launcher.core.instance.InstanceReadyStatus.NOT_DOWNLOADED
                                    )
                                    uiState = uiState.copy(
                                        activeDownloadProgress = null,
                                        instances = uiState.instances.map {
                                            if (it.id == reverted.id) reverted else it
                                        },
                                        downloaderStatusMessagePt = result.errorMessagePt
                                    )
                                }
                            }
                        }
                    }
                )
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun applyHighRefreshRatePreference(preferHighHz: Boolean) {
        val display = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            this.display
        } else {
            windowManager.defaultDisplay
        } ?: return

        val modes = display.supportedModes
        if (modes.isNullOrEmpty()) return

        val currentMode = display.mode
        val sameResolutionModes = modes.filter {
            it.physicalWidth == currentMode.physicalWidth &&
                it.physicalHeight == currentMode.physicalHeight
        }.ifEmpty { modes.toList() }

        val targetMode = if (preferHighHz) {
            sameResolutionModes.maxByOrNull { it.refreshRate }
        } else {
            sameResolutionModes.minByOrNull { kotlin.math.abs(it.refreshRate - 60f) }
        } ?: return

        val params = window.attributes
        params.preferredDisplayModeId = targetMode.modeId
        window.attributes = params
    }
}
