package com.solarclient.launcher

import android.content.Intent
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
import com.solarclient.launcher.core.android.AndroidPerformanceDataSource
import com.solarclient.launcher.core.auth.AuthStepResult
import com.solarclient.launcher.core.auth.MicrosoftMinecraftAuthService
import com.solarclient.launcher.core.diagnostics.DiagnosticsLogCenter
import com.solarclient.launcher.core.diagnostics.PiiRedactor
import com.solarclient.launcher.core.download.DownloadTaskResult
import com.solarclient.launcher.core.download.OfficialContentDownloader
import com.solarclient.launcher.core.game.LaunchPreflight
import com.solarclient.launcher.core.hardware.HardwareDetector
import com.solarclient.launcher.core.instance.SolarInstanceManager
import com.solarclient.launcher.core.profile.SafeMemoryCalculator
import com.solarclient.launcher.core.runtime.JavaRuntimeCatalog
import com.solarclient.launcher.core.runtime.JavaRuntimeInstaller
import com.solarclient.launcher.core.security.AndroidKeystoreVault
import com.solarclient.launcher.core.version.MinecraftCompatibilityCatalog
import com.solarclient.launcher.game.SolarGameActivity
import com.solarclient.launcher.ui.SolarStateFactory
import com.solarclient.launcher.ui.SolarTab
import com.solarclient.launcher.ui.SolarUiState
import com.solarclient.launcher.ui.screens.SolarMainScreen
import com.solarclient.launcher.ui.screens.SolarStateLoadingScreen
import com.solarclient.launcher.ui.theme.SolarClientTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class MainActivity : ComponentActivity() {

    private lateinit var logCenter: DiagnosticsLogCenter
    private lateinit var runtimeInstaller: JavaRuntimeInstaller
    private lateinit var instanceManager: SolarInstanceManager
    private lateinit var keystoreVault: AndroidKeystoreVault
    private lateinit var performanceDataSource: AndroidPerformanceDataSource
    private lateinit var authService: MicrosoftMinecraftAuthService
    private lateinit var downloader: OfficialContentDownloader

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        // CORREÇÃO DE AUDITORIA: nada pesado na thread principal.
        // HardwareDetector abre contexto EGL, o vault descriptografa no Keystore e o
        // instanceManager lê disco — tudo isso agora roda em Dispatchers.IO com uma tela
        // de carregamento enquanto o primeiro frame do launcher aparece imediatamente.
        logCenter = DiagnosticsLogCenter(File(filesDir, "diagnostics"))
        instanceManager = SolarInstanceManager(applicationContext.filesDir)
        keystoreVault = AndroidKeystoreVault(applicationContext)
        performanceDataSource = AndroidPerformanceDataSource(applicationContext)
        authService = MicrosoftMinecraftAuthService()
        downloader = OfficialContentDownloader()
        runtimeInstaller = JavaRuntimeInstaller(
            runtimeRootDir = File(filesDir, "runtime"),
            downloadToFile = { url, destination ->
                com.solarclient.launcher.core.download.UrlConnectionOfficialFetcher
                    .downloadToFile(url, destination)
            }
        )

        logCenter.info("MainActivity", "Solar Client ${BuildConfig.VERSION_NAME} iniciando")

        setContent {
            val scope = rememberCoroutineScope()
            var isLoading by remember { mutableStateOf(true) }
            var uiState by remember {
                mutableStateOf<SolarUiState?>(
                    SolarStateFactory.createLoadingState(BuildConfig.VERSION_NAME)
                )
            }
            var loadErrorPt by remember { mutableStateOf<String?>(null) }

            LaunchedEffect(Unit) {
                val loaded = withContext(Dispatchers.IO) {
                    runCatching {
                        val specs = HardwareDetector.detect(applicationContext)
                        val savedAccount = keystoreVault.loadAccount()
                        val savedCustomClientId = keystoreVault.loadCustomClientId()
                        val instances = instanceManager.ensureDefaultPrimaryInstance()
                        Triple(specs, savedAccount, savedCustomClientId) to instances
                    }
                }
                loaded.onSuccess { (triple, instances) ->
                    val (specs, savedAccount, customClientId) = triple
                    uiState = SolarStateFactory.createInitialState(
                        specs = specs,
                        savedAccount = savedAccount,
                        savedCustomClientId = customClientId,
                        initialInstances = instances
                    )
                    isLoading = false
                    logCenter.info(
                        "MainActivity",
                        "Hardware: ${specs.socModel} / ${specs.gpuRenderer} / " +
                            "${specs.totalRamMb} MB / ${specs.maxRefreshRateHz} Hz"
                    )
                }.onFailure { failure ->
                    loadErrorPt = "Não foi possível ler o hardware do aparelho: " +
                        (failure.message ?: "erro desconhecido")
                    logCenter.error("MainActivity", loadErrorPt!!)
                    isLoading = false
                }
            }

            SolarClientTheme(amoledPitchBlack = uiState?.amoledTrueBlack ?: true) {
                val current = uiState
                if (isLoading || current == null) {
                    SolarStateLoadingScreen(
                        errorMessagePt = loadErrorPt,
                        onRetry = {
                            loadErrorPt = null
                            isLoading = true
                        }
                    )
                } else {
                    LauncherContent(
                        uiState = current,
                        onUiStateChange = { uiState = it },
                        scopeLaunch = { block -> scope.launch { block() } },
                        authService = authService,
                        downloader = downloader,
                        instanceManager = instanceManager,
                        keystoreVault = keystoreVault,
                        logCenter = logCenter,
                        runtimeInstaller = runtimeInstaller,
                        performanceDataSource = performanceDataSource,
                        onApplyHighRefreshRate = { prefer -> applyHighRefreshRatePreference(prefer) }
                    )
                }
            }
        }
    }

    /**
     * Conteúdo do launcher. Extraído para uma função Composable própria porque
     * `MainActivity.onCreate` estava com 300+ linhas de lambda — e porque as correções de
     * auditoria (thread correta, estado consistente) ficam mais faceis de revisar.
     */
    @androidx.compose.runtime.Composable
    private fun LauncherContent(
        uiState: SolarUiState,
        onUiStateChange: (SolarUiState) -> Unit,
        scopeLaunch: (suspend () -> Unit) -> Unit,
        authService: MicrosoftMinecraftAuthService,
        downloader: OfficialContentDownloader,
        instanceManager: SolarInstanceManager,
        keystoreVault: AndroidKeystoreVault,
        logCenter: DiagnosticsLogCenter,
        runtimeInstaller: JavaRuntimeInstaller,
        performanceDataSource: AndroidPerformanceDataSource,
        onApplyHighRefreshRate: (Boolean) -> Unit
    ) {
        var signInJob by remember { mutableStateOf<Job?>(null) }
        val scope = rememberCoroutineScope()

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
                if (file.exists()) com.solarclient.launcher.core.io.AtomicFiles
                    .readTextOrNull(file)
                    ?.trim()
                    .orEmpty() else ""
            }.orEmpty()
        }

        LaunchedEffect(uiState.prefer120HzUi) {
            onApplyHighRefreshRate(uiState.prefer120HzUi)
        }

        SolarMainScreen(
            state = uiState,
            installedModsForSelected = installedMods,
            optionsTxtPreview = optionsTxtPreview,
            buildInfoLabel = "Solar ${BuildConfig.VERSION_NAME} • ${Build.MODEL} • Java runtime sob demanda",
            onSelectTab = { tab -> onUiStateChange(uiState.copy(currentTab = tab)) },
            onSelectProfile = { profile ->
                val updatedState = SolarStateFactory.updateProfile(uiState, profile)
                val active = updatedState.selectedInstance
                val updatedInstances = if (active != null) {
                    val rewritten = instanceManager.applyProfileToInstance(active, profile)
                    updatedState.instances.map { if (it.id == rewritten.id) rewritten else it }
                } else {
                    updatedState.instances
                }
                onUiStateChange(updatedState.copy(instances = updatedInstances))
            },
            onToggleAmoled = { enabled -> onUiStateChange(uiState.copy(amoledTrueBlack = enabled)) },
            onToggle120Hz = { enabled -> onUiStateChange(uiState.copy(prefer120HzUi = enabled)) },
            onRefreshHardware = {
                scopeLaunch {
                    val (refreshedSpecs, budget) = withContext(Dispatchers.IO) {
                        val specs = HardwareDetector.detect(applicationContext)
                        val calculated = SafeMemoryCalculator.calculate(
                            totalRamMb = specs.totalRamMb,
                            availableRamMb = specs.availableRamMb,
                            profile = uiState.selectedProfile,
                            isLowRamDevice = specs.isLowRamDevice
                        )
                        specs to calculated
                    }
                    onUiStateChange(
                        uiState.copy(deviceSpecs = refreshedSpecs, memoryBudget = budget)
                    )
                }
            },
            onSaveCustomClientId = { rawClientId ->
                val cleaned = rawClientId.trim()
                scopeLaunch {
                    withContext(Dispatchers.IO) { keystoreVault.saveCustomClientId(cleaned) }
                    onUiStateChange(
                        uiState.copy(
                            customMicrosoftClientId = cleaned,
                            authStatusMessagePt = if (cleaned.isBlank()) {
                                "Client ID customizado limpo (usando Secret do APK se configurado)."
                            } else {
                                "Application (client) ID salvo no aparelho."
                            },
                            isAuthPendingMojangApproval = false
                        )
                    )
                }
            },
            onStartMicrosoftDeviceSignIn = {
                val clientId = uiState.effectiveMicrosoftClientId
                if (clientId == null) {
                    onUiStateChange(
                        uiState.copy(
                            authStatusMessagePt = "Configure um Application (client) ID válido antes de iniciar o login."
                        )
                    )
                } else {
                    signInJob?.cancel()
                    signInJob = scope.launch {
                        onUiStateChange(
                            uiState.copy(
                                isSigningIn = true,
                                authStatusMessagePt = "Solicitando código de dispositivo à Microsoft...",
                                isAuthPendingMojangApproval = false
                            )
                        )
                        val challengeRes = withContext(Dispatchers.IO) {
                            authService.requestDeviceCode(clientId)
                        }
                        when (challengeRes) {
                            is AuthStepResult.Failure -> onUiStateChange(
                                uiState.copy(
                                    isSigningIn = false,
                                    activeDeviceChallenge = null,
                                    authStatusMessagePt = challengeRes.userMessagePt
                                )
                            )

                            is AuthStepResult.Success -> {
                                val challenge = challengeRes.value
                                onUiStateChange(
                                    uiState.copy(
                                        activeDeviceChallenge = challenge,
                                        authStatusMessagePt = "Aguardando confirmação do código em microsoft.com/link..."
                                    )
                                )
                                val finalRes = withContext(Dispatchers.IO) {
                                    authService.pollAndCompleteSignIn(
                                        clientId = clientId,
                                        challenge = challenge,
                                        onProgressPt = { stepMsg ->
                                            // CORREÇÃO: progresso chega de IO, mas o estado
                                            // do Compose só é escrito na Main.
                                            scope.launch {
                                                onUiStateChange(
                                                    uiState.copy(authStatusMessagePt = stepMsg)
                                                )
                                            }
                                        }
                                    )
                                }
                                when (finalRes) {
                                    is AuthStepResult.Success -> {
                                        withContext(Dispatchers.IO) {
                                            keystoreVault.saveAccount(finalRes.value)
                                        }
                                        logCenter.info(
                                            "Auth",
                                            "Conta validada com posse de Java Edition confirmada."
                                        )
                                        onUiStateChange(
                                            uiState.copy(
                                                isSigningIn = false,
                                                activeDeviceChallenge = null,
                                                validatedAccount = finalRes.value,
                                                authStatusMessagePt = "Bem-vindo, ${finalRes.value.minecraftUsername}! " +
                                                    "Licença oficial validada e Modo Offline Legítimo liberado.",
                                                isAuthPendingMojangApproval = false
                                            )
                                        )
                                    }

                                    is AuthStepResult.Failure -> onUiStateChange(
                                        uiState.copy(
                                            isSigningIn = false,
                                            activeDeviceChallenge = null,
                                            authStatusMessagePt = finalRes.userMessagePt,
                                            isAuthPendingMojangApproval = finalRes.isPendingMojangApproval
                                        )
                                    )
                                }
                            }
                        }
                    }
                }
            },
            onCancelMicrosoftSignIn = {
                signInJob?.cancel()
                onUiStateChange(
                    uiState.copy(
                        isSigningIn = false,
                        activeDeviceChallenge = null,
                        authStatusMessagePt = "Login cancelado pelo usuário."
                    )
                )
            },
            onSignOutAccount = {
                signInJob?.cancel()
                scopeLaunch {
                    withContext(Dispatchers.IO) { keystoreVault.clearAccount() }
                    onUiStateChange(
                        uiState.copy(
                            validatedAccount = null,
                            activeOfflineSession = null,
                            authStatusMessagePt = "Sessão encerrada e tokens removidos do Android Keystore. " +
                                "Modo Offline bloqueado novamente."
                        )
                    )
                }
            },
            onActivateLegitimateOfflineMode = {
                val session = OfflineModePolicy.createLegitimateOfflineSession(uiState.validatedAccount)
                onUiStateChange(
                    if (session != null) {
                        uiState.copy(
                            activeOfflineSession = session,
                            authStatusMessagePt = "Sessão Offline Legítima ativada para ${session.username} " +
                                "(Singleplayer / LAN)."
                        )
                    } else {
                        uiState.copy(
                            authStatusMessagePt = "Modo Offline bloqueado: valide sua conta Microsoft oficial primeiro."
                        )
                    }
                )
            },
            onFetchMojangCatalog = {
                scopeLaunch {
                    onUiStateChange(
                        uiState.copy(
                            isFetchingCatalog = true,
                            downloaderStatusMessagePt = "Consultando version_manifest_v2.json oficial da Mojang..."
                        )
                    )
                    val res = withContext(Dispatchers.IO) { downloader.fetchMojangCatalog() }
                    onUiStateChange(
                        when (res) {
                            is DownloadTaskResult.Success -> uiState.copy(
                                isFetchingCatalog = false,
                                mojangCatalog = res.data,
                                downloaderStatusMessagePt = "Catálogo oficial Mojang carregado " +
                                    "(${res.data.size} versões, 1.21.11 em destaque)."
                            )

                            is DownloadTaskResult.Failure -> uiState.copy(
                                isFetchingCatalog = false,
                                downloaderStatusMessagePt = res.errorMessagePt
                            )
                        }
                    )
                }
            },
            onToggleSnapshotsInCatalog = { show ->
                onUiStateChange(uiState.copy(showSnapshotsInCatalog = show))
            },
            onCreateInstance = { name, mcVersion, loader, boostPack ->
                scopeLaunch {
                    val created = withContext(Dispatchers.IO) {
                        instanceManager.createInstance(
                            displayName = name,
                            minecraftVersion = mcVersion,
                            loaderType = loader,
                            includeSolarBoostPack = boostPack,
                            profile = uiState.selectedProfile
                        )
                    }
                    val refreshed = withContext(Dispatchers.IO) { instanceManager.loadAllInstances() }
                    onUiStateChange(
                        uiState.copy(
                            instances = refreshed,
                            selectedInstanceId = created.id,
                            downloaderStatusMessagePt = "Instância '${created.displayName}' criada com " +
                                "pasta isolada e options.txt gravado."
                        )
                    )
                }
            },
            onSelectInstance = { instanceId ->
                val chosen = uiState.instances.firstOrNull { it.id == instanceId }
                if (chosen != null) {
                    onUiStateChange(
                        SolarStateFactory
                            .updateProfile(uiState, chosen.performanceProfile)
                            .copy(selectedInstanceId = chosen.id)
                    )
                }
            },
            onDeleteInstance = { instanceId ->
                scopeLaunch {
                    val remaining = withContext(Dispatchers.IO) {
                        instanceManager.deleteInstance(instanceId)
                        instanceManager.ensureDefaultPrimaryInstance()
                    }
                    onUiStateChange(
                        uiState.copy(
                            instances = remaining,
                            selectedInstanceId = remaining.firstOrNull()?.id.orEmpty()
                        )
                    )
                }
            },
            onDownloadAndVerifyInstance = { targetInstance ->
                scopeLaunch {
                    val markingInstalling = withContext(Dispatchers.IO) {
                        instanceManager.updateInstanceInstallationState(
                            instance = targetInstance,
                            status = com.solarclient.launcher.core.instance.InstanceReadyStatus.INSTALLING
                        )
                    }
                    onUiStateChange(
                        uiState.copy(
                            instances = uiState.instances.map {
                                if (it.id == markingInstalling.id) markingInstalling else it
                            },
                            downloaderStatusMessagePt = null
                        )
                    )

                    val result = withContext(Dispatchers.IO) {
                        downloader.installOrVerifyInstance(
                            instance = markingInstalling,
                            instanceManager = instanceManager,
                            manifestCatalog = uiState.mojangCatalog,
                            onProgress = { progress ->
                                // CORREÇÃO: callbacks de progresso vêm da thread de download.
                                scope.launch {
                                    onUiStateChange(uiState.copy(activeDownloadProgress = progress))
                                }
                            }
                        )
                    }

                    when (result) {
                        is DownloadTaskResult.Success -> {
                            val all = withContext(Dispatchers.IO) { instanceManager.loadAllInstances() }
                            logCenter.info("Downloader", "Instância ${result.data.displayName} pronta.")
                            onUiStateChange(
                                uiState.copy(
                                    activeDownloadProgress = null,
                                    instances = all,
                                    downloaderStatusMessagePt = "Sucesso! ${result.data.displayName} " +
                                        "baixada e verificada (${result.data.installedModCount} mods)."
                                )
                            )
                        }

                        is DownloadTaskResult.Failure -> {
                            logCenter.error("Downloader", result.errorMessagePt)
                            val reverted = withContext(Dispatchers.IO) {
                                instanceManager.updateInstanceInstallationState(
                                    instance = targetInstance,
                                    status = com.solarclient.launcher.core.instance.InstanceReadyStatus.NOT_DOWNLOADED
                                )
                            }
                            onUiStateChange(
                                uiState.copy(
                                    activeDownloadProgress = null,
                                    instances = uiState.instances.map {
                                        if (it.id == reverted.id) reverted else it
                                    },
                                    downloaderStatusMessagePt = result.errorMessagePt
                                )
                            )
                        }
                    }
                }
            },
            onRunPreflight = { instance ->
                scopeLaunch {
                    val thermal = withContext(Dispatchers.IO) {
                        runCatching { performanceDataSource.readThermal() }.getOrNull()
                    }
                    val freeStorageMb = withContext(Dispatchers.IO) {
                        filesDir.usableSpace / (1024L * 1024L)
                    }
                    val sharedCache = instanceManager.sharedCacheRootDir
                    val (expectedJava, _) =
                        MinecraftCompatibilityCatalog.resolveRuntimeForAnyVersion(instance.minecraftVersion)
                    val result = LaunchPreflight.run(
                        LaunchPreflight.Inputs(
                            minecraftVersion = instance.minecraftVersion,
                            versionJsonFile = File(
                                sharedCache,
                                "versions/${instance.minecraftVersion}/${instance.minecraftVersion}.json"
                            ),
                            clientJarFile = File(
                                sharedCache,
                                "versions/${instance.minecraftVersion}/${instance.minecraftVersion}.jar"
                            ),
                            assetsObjectsDir = File(sharedCache, "assets/objects"),
                            librariesDir = File(sharedCache, "libraries"),
                            javaRuntimeDir = runtimeInstaller.runtimeDirectoryFor(expectedJava),
                            validatedAccount = uiState.validatedAccount,
                            offlineSession = uiState.activeOfflineSession,
                            recommendedHeapMb = uiState.memoryBudget.recommendedHeapMb,
                            maxSafeHeapMb = uiState.memoryBudget.maxSafeHeapMb,
                            freeStorageMb = freeStorageMb,
                            batteryTemperatureC = thermal?.displayTemperatureC,
                            thermalSeverityPercent = thermal?.throttlingSeverityPercent ?: 0,
                            isCharging = false
                        )
                    )
                    onUiStateChange(
                        uiState.copy(
                            lastPreflight = result,
                            currentTab = SolarTab.DIAGNOSTICS
                        )
                    )
                    logCenter.info("Preflight", result.summaryPt())
                }
            },
            onInstallJavaRuntime = {
                scopeLaunch {
                    val (expectedJava, _) = MinecraftCompatibilityCatalog
                        .resolveRuntimeForAnyVersion(
                            uiState.selectedInstance?.minecraftVersion
                                ?: MinecraftCompatibilityCatalog.PRIMARY_PRIORITY_VERSION
                        )
                    val descriptor = JavaRuntimeCatalog.forJava(expectedJava)
                    if (descriptor == null) {
                        onUiStateChange(
                            uiState.copy(
                                runtimeStatusMessagePt = "Runtime ${expectedJava.displayLabel} " +
                                    "não catalogado para arm64-v8a."
                            )
                        )
                    } else {
                        onUiStateChange(
                            uiState.copy(
                                runtimeStatusMessagePt = "Baixando ${expectedJava.displayLabel} " +
                                    "(~${descriptor.archiveSizeBytes / (1024 * 1024)} MB) com SHA-256..."
                            )
                        )
                        val installResult = withContext(Dispatchers.IO) {
                            runtimeInstaller.install(descriptor)
                        }
                        onUiStateChange(
                            when (installResult) {
                                is com.solarclient.launcher.core.runtime.RuntimeInstallResult.Installed -> uiState.copy(
                                    runtimeStatusMessagePt = "Java ${expectedJava.majorVersion} instalado " +
                                        "(${installResult.extractedEntries} arquivos, " +
                                        "${installResult.elapsedMillis} ms)."
                                )

                                is com.solarclient.launcher.core.runtime.RuntimeInstallResult.AlreadyInstalled -> uiState.copy(
                                    runtimeStatusMessagePt = "Java ${expectedJava.majorVersion} já está instalado " +
                                        "e verificado."
                                )

                                is com.solarclient.launcher.core.runtime.RuntimeInstallResult.Failure -> uiState.copy(
                                    runtimeStatusMessagePt = installResult.messagePt
                                )
                            }
                        )
                    }
                }
            },
            onLaunchGame = { instance ->
                val intent = Intent(this@MainActivity, SolarGameActivity::class.java).apply {
                    putExtra(SolarGameActivity.EXTRA_INSTANCE_ID, instance.id)
                    putExtra(SolarGameActivity.EXTRA_DISPLAY_NAME, instance.displayName)
                    putExtra(SolarGameActivity.EXTRA_MC_VERSION, instance.minecraftVersion)
                    putExtra(
                        SolarGameActivity.EXTRA_SCALE_PERCENT,
                        instance.performanceProfile.resolutionScalePercent
                    )
                    putExtra(SolarGameActivity.EXTRA_SURFACE_SELF_TEST, true)
                }
                logCenter.info(
                    "Launcher",
                    "Abrindo janela do jogo (superfície GLES 3.2) para ${instance.displayName}"
                )
                startActivity(intent)
            },
            onExportDiagnostic = { environmentLines ->
                scopeLaunch {
                    val memoryText = runCatching {
                        val mem = performanceDataSource.readMemory()
                        "Heap Java: ${mem.javaHeapUsedMb}/${mem.javaHeapMaxMb} MB\n" +
                            "RAM: ${mem.deviceAvailableMb} MB livres de ${mem.deviceTotalMb} MB"
                    }.getOrDefault("Não disponível")
                    val exported = withContext(Dispatchers.IO) {
                        runCatching {
                            logCenter.exportDiagnosticReport(
                                environmentLines = environmentLines,
                                includeMemoryInfo = memoryText
                            )
                        }
                    }
                    exported.onSuccess { file ->
                        val uri = androidx.core.content.FileProvider.getUriForFile(
                            this@MainActivity,
                            "$packageName.fileprovider",
                            file
                        )
                        val share = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_STREAM, uri)
                            putExtra(
                                Intent.EXTRA_SUBJECT,
                                "Diagnóstico Solar Client (sem dados pessoais)"
                            )
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        startActivity(Intent.createChooser(share, "Enviar diagnóstico"))
                        onUiStateChange(
                            uiState.copy(
                                diagnosticsStatusPt = "Diagnóstico exportado: ${file.name} " +
                                    "(filtrado: sem tokens, e-mails ou UUIDs)."
                            )
                        )
                    }.onFailure { failure ->
                        onUiStateChange(
                            uiState.copy(
                                diagnosticsStatusPt = "Não foi possível exportar: " +
                                    PiiRedactor.redactLine(failure.message ?: "erro desconhecido")
                            )
                        )
                    }
                }
            },
            onClearLogs = {
                logCenter.clear()
                onUiStateChange(uiState.copy(diagnosticsStatusPt = "Logs apagados deste aparelho."))
            },
            onRefreshDiagnostics = {
                onUiStateChange(
                    uiState.copy(
                        diagnosticsLogPreview = logCenter.recentText(limit = 120),
                        diagnosticsStatusPt = "Log atualizado (${logCenter.recentLines().size} linhas)."
                    )
                )
            }
        )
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
