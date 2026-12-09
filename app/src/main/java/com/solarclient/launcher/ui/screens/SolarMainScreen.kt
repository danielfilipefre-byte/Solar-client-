package com.solarclient.launcher.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FolderSpecial
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.solarclient.launcher.BuildConfig
import com.solarclient.launcher.core.account.OfflineModePolicy
import com.solarclient.launcher.core.hardware.DeviceSpecs
import com.solarclient.launcher.core.instance.InstanceReadyStatus
import com.solarclient.launcher.core.instance.ModLoaderType
import com.solarclient.launcher.core.instance.SolarInstance
import com.solarclient.launcher.core.profile.MemoryBudgetResult
import com.solarclient.launcher.core.profile.SolarPerformanceProfile
import com.solarclient.launcher.core.version.MinecraftCompatibilityCatalog
import com.solarclient.launcher.ui.SolarStateFactory
import com.solarclient.launcher.ui.SolarTab
import com.solarclient.launcher.ui.SolarUiState
import com.solarclient.launcher.ui.theme.SolarAmber
import com.solarclient.launcher.ui.theme.SolarBorder
import com.solarclient.launcher.ui.theme.SolarDanger
import com.solarclient.launcher.ui.theme.SolarFlare
import com.solarclient.launcher.ui.theme.SolarGold
import com.solarclient.launcher.ui.theme.SolarOrange
import com.solarclient.launcher.ui.theme.SolarSuccess
import com.solarclient.launcher.ui.theme.SolarWarning
import com.solarclient.launcher.ui.theme.SolarSurface
import com.solarclient.launcher.ui.theme.SolarSurfaceHigh
import com.solarclient.launcher.ui.theme.SolarSurfaceLow
import com.solarclient.launcher.ui.theme.SolarTextMuted
import com.solarclient.launcher.ui.theme.SolarTextPrimary
import com.solarclient.launcher.ui.theme.SolarTextSecondary

@Composable
fun SolarMainScreen(
    state: SolarUiState,
    installedModsForSelected: List<String>,
    optionsTxtPreview: String,
    buildInfoLabel: String,
    onSelectTab: (SolarTab) -> Unit,
    onSelectProfile: (SolarPerformanceProfile) -> Unit,
    onToggleAmoled: (Boolean) -> Unit,
    onToggle120Hz: (Boolean) -> Unit,
    onRefreshHardware: () -> Unit,
    onSaveCustomClientId: (String) -> Unit,
    onStartMicrosoftDeviceSignIn: () -> Unit,
    onCancelMicrosoftSignIn: () -> Unit,
    onSignOutAccount: () -> Unit,
    onActivateLegitimateOfflineMode: () -> Unit,
    onFetchMojangCatalog: () -> Unit,
    onToggleSnapshotsInCatalog: (Boolean) -> Unit,
    onCreateInstance: (name: String, mcVersion: String, loader: ModLoaderType, boostPack: Boolean) -> Unit,
    onSelectInstance: (String) -> Unit,
    onDeleteInstance: (String) -> Unit,
    onDownloadAndVerifyInstance: (SolarInstance) -> Unit,
    onRunPreflight: (SolarInstance) -> Unit,
    onInstallJavaRuntime: () -> Unit,
    onLaunchGame: (SolarInstance) -> Unit,
    onExportDiagnostic: (List<String>) -> Unit,
    onClearLogs: () -> Unit,
    onRefreshDiagnostics: () -> Unit
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            SolarTopHeader(
                specs = state.deviceSpecs,
                selectedProfile = state.selectedProfile,
                accountName = state.validatedAccount?.minecraftUsername
            )
        },
        bottomBar = {
            SolarBottomNavigation(
                currentTab = state.currentTab,
                onSelectTab = onSelectTab
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when (state.currentTab) {
                SolarTab.HOME -> HomeTabContent(
                    state = state,
                    installedModsForSelected = installedModsForSelected,
                    onSelectProfile = onSelectProfile,
                    onGoToInstances = { onSelectTab(SolarTab.INSTANCES) },
                    onGoToAccounts = { onSelectTab(SolarTab.ACCOUNTS) },
                    onInstallSelected = { instance -> onDownloadAndVerifyInstance(instance) },
                    onLaunchReadyInstancePreview = { instance ->
                        onRunPreflight(instance)
                    },
                    onOpenGameWindow = { instance -> onLaunchGame(instance) },
                    onGoToDiagnostics = { onSelectTab(SolarTab.DIAGNOSTICS) }
                )

                SolarTab.INSTANCES -> InstancesTabContent(
                    state = state,
                    installedModsForSelected = installedModsForSelected,
                    optionsTxtPreview = optionsTxtPreview,
                    onFetchMojangCatalog = onFetchMojangCatalog,
                    onToggleSnapshots = onToggleSnapshotsInCatalog,
                    onCreateInstance = onCreateInstance,
                    onSelectInstance = onSelectInstance,
                    onDeleteInstance = onDeleteInstance,
                    onDownloadAndVerifyInstance = onDownloadAndVerifyInstance
                )

                SolarTab.PROFILES -> ProfilesTabContent(
                    state = state,
                    onSelectProfile = onSelectProfile,
                    onToggleAmoled = onToggleAmoled,
                    onToggle120Hz = onToggle120Hz
                )

                SolarTab.ACCOUNTS -> AccountsAndOfflineTabContent(
                    state = state,
                    onSaveCustomClientId = onSaveCustomClientId,
                    onStartMicrosoftDeviceSignIn = onStartMicrosoftDeviceSignIn,
                    onCancelMicrosoftSignIn = onCancelMicrosoftSignIn,
                    onSignOutAccount = onSignOutAccount,
                    onActivateLegitimateOfflineMode = onActivateLegitimateOfflineMode
                )

                SolarTab.HARDWARE -> HardwareTabContent(
                    specs = state.deviceSpecs,
                    budget = state.memoryBudget,
                    onRefreshHardware = onRefreshHardware
                )

                SolarTab.DIAGNOSTICS -> DiagnosticsTabContent(
                    state = state,
                    buildInfoLabel = buildInfoLabel,
                    onRefreshDiagnostics = onRefreshDiagnostics,
                    onExportDiagnostic = onExportDiagnostic,
                    onClearLogs = onClearLogs,
                    onInstallJavaRuntime = onInstallJavaRuntime
                )
            }
        }
    }

}

@Composable
private fun SolarTopHeader(
    specs: DeviceSpecs,
    selectedProfile: SolarPerformanceProfile,
    accountName: String?
) {
    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier
            .fillMaxWidth()
            .statusBarsPadding()
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(SolarGold, SolarOrange, SolarFlare)
                                )
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.WbSunny,
                            contentDescription = "Logo Solar Client",
                            tint = Color(0xFF140B00),
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = "SOLAR CLIENT",
                            style = MaterialTheme.typography.titleLarge,
                            color = SolarTextPrimary
                        )
                        Text(
                            text = "${accountName ?: "Sem conta ativa"} • ${specs.totalRamGbApprox} GB • ${specs.maxRefreshRateHz} Hz",
                            style = MaterialTheme.typography.labelSmall,
                            color = SolarGold
                        )
                    }
                }

                SolarPillBadge(
                    text = selectedProfile.titlePt,
                    backgroundColor = Color(0xFF2B1C04),
                    contentColor = SolarAmber
                )
            }
            HorizontalDivider(color = SolarBorder.copy(alpha = 0.55f), thickness = 1.dp)
        }
    }
}

@Composable
private fun SolarBottomNavigation(
    currentTab: SolarTab,
    onSelectTab: (SolarTab) -> Unit
) {
    NavigationBar(
        containerColor = SolarSurfaceLow,
        tonalElevation = 0.dp,
        modifier = Modifier.navigationBarsPadding()
    ) {
        val items = listOf(
            SolarTab.HOME to Icons.Default.Home,
            SolarTab.INSTANCES to Icons.Default.FolderSpecial,
            SolarTab.PROFILES to Icons.Default.Speed,
            SolarTab.ACCOUNTS to Icons.Default.AccountCircle,
            SolarTab.HARDWARE to Icons.Default.Memory,
            SolarTab.DIAGNOSTICS to Icons.Default.BugReport
        )

        items.forEach { (tab, icon) ->
            NavigationBarItem(
                selected = currentTab == tab,
                onClick = { onSelectTab(tab) },
                icon = { Icon(imageVector = icon, contentDescription = tab.labelPt) },
                label = { Text(text = tab.labelPt, style = MaterialTheme.typography.labelSmall) },
                colors = NavigationBarItemDefaults.colors(
                    selectedIconColor = Color(0xFF1A1000),
                    selectedTextColor = SolarGold,
                    indicatorColor = SolarAmber,
                    unselectedIconColor = SolarTextMuted,
                    unselectedTextColor = SolarTextMuted
                )
            )
        }
    }
}

@Composable
private fun HomeTabContent(
    state: SolarUiState,
    installedModsForSelected: List<String>,
    onSelectProfile: (SolarPerformanceProfile) -> Unit,
    onGoToInstances: () -> Unit,
    onGoToAccounts: () -> Unit,
    onInstallSelected: (SolarInstance) -> Unit,
    onLaunchReadyInstancePreview: (SolarInstance) -> Unit,
    onOpenGameWindow: (SolarInstance) -> Unit,
    onGoToDiagnostics: () -> Unit
) {
    val activeInstance = state.selectedInstance
    val (requiredJava, recommendedRenderer) = MinecraftCompatibilityCatalog.resolveRuntimeForAnyVersion(
        activeInstance?.minecraftVersion ?: MinecraftCompatibilityCatalog.PRIMARY_PRIORITY_VERSION
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(1.dp, SolarAmber.copy(alpha = 0.55f)),
                colors = CardDefaults.cardColors(containerColor = SolarSurface),
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(Color(0xFF281704), SolarSurface, SolarSurfaceLow)
                            )
                        )
                        .padding(20.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            SolarPillBadge(
                                text = activeInstance?.loaderType?.displayLabel ?: "Fabric Loader",
                                backgroundColor = SolarAmber.copy(alpha = 0.18f),
                                contentColor = SolarGold
                            )
                            SolarPillBadge(
                                text = activeInstance?.status?.labelPt ?: "Pronto para instalar",
                                backgroundColor = if (activeInstance?.status == InstanceReadyStatus.READY_FOR_STAGE4_ENGINE) {
                                    SolarSuccess.copy(alpha = 0.2f)
                                } else {
                                    SolarSurfaceHigh
                                },
                                contentColor = if (activeInstance?.status == InstanceReadyStatus.READY_FOR_STAGE4_ENGINE) {
                                    SolarSuccess
                                } else {
                                    SolarGold
                                }
                            )
                        }

                        Text(
                            text = activeInstance?.displayName ?: "Solar 1.21.11 (Otimizado)",
                            style = MaterialTheme.typography.headlineLarge,
                            color = SolarTextPrimary
                        )

                        Text(
                            text = "MC ${activeInstance?.minecraftVersion ?: "1.21.11"} • Perfil ${state.selectedProfile.titlePt} • " +
                                "Escala ${state.selectedProfile.resolutionScalePercent}% • Heap ${state.memoryBudget.recommendedHeapMb} MB",
                            style = MaterialTheme.typography.bodyMedium,
                            color = SolarTextSecondary
                        )

                        if (state.activeDownloadProgress != null) {
                            val prog = state.activeDownloadProgress
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(
                                    text = "${prog.stageTitlePt} — ${prog.detailPt}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SolarGold
                                )
                                LinearProgressIndicator(
                                    progress = { prog.fraction },
                                    color = SolarAmber,
                                    trackColor = SolarSurfaceHigh,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(4.dp))
                                )
                            }
                        }

                        state.downloaderStatusMessagePt?.let { msg ->
                            Text(
                                text = msg,
                                style = MaterialTheme.typography.labelSmall,
                                color = SolarGold
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            val isInstalling = state.activeDownloadProgress != null
                            val isReady = activeInstance?.status == InstanceReadyStatus.READY_FOR_STAGE4_ENGINE

                            Button(
                                onClick = {
                                    if (activeInstance != null) {
                                        if (isReady) {
                                            onLaunchReadyInstancePreview(activeInstance)
                                        } else {
                                            onInstallSelected(activeInstance)
                                        }
                                    }
                                },
                                enabled = !isInstalling && activeInstance != null,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = SolarAmber,
                                    contentColor = Color(0xFF170E00)
                                ),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(52.dp)
                            ) {
                                Icon(
                                    imageVector = if (isReady) Icons.Default.PlayArrow else Icons.Default.CloudDownload,
                                    contentDescription = null
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = when {
                                        isInstalling -> "BAIXANDO E VERIFICANDO..."
                                        isReady -> "VERIFICAR E JOGAR"
                                        else -> "BAIXAR JOGO + BOOST PACK"
                                    },
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }

                            OutlinedButton(
                                onClick = onGoToInstances,
                                border = BorderStroke(1.dp, SolarBorder),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.height(52.dp)
                            ) {
                                Text(text = "Instâncias", color = SolarGold)
                            }
                        }

                        // Pré-voo: resultado real da checagem (arquivos, Java, conta, RAM, térmico)
                        state.lastPreflight?.let { preflight ->
                            val color = when {
                                preflight.hasBlocker -> SolarDanger
                                preflight.warningCount > 0 -> SolarWarning
                                else -> SolarSuccess
                            }
                            Surface(
                                color = SolarSurfaceHigh,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(
                                        text = "PRÉ-VOO DE LANÇAMENTO",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = color
                                    )
                                    Text(
                                        text = preflight.summaryPt(),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SolarTextSecondary
                                    )
                                    if (preflight.hasBlocker) {
                                        TextButton(onClick = onGoToDiagnostics) {
                                            Text(
                                                text = "Ver diagnóstico completo ->",
                                                style = MaterialTheme.typography.labelSmall,
                                                color = SolarAmber
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (activeInstance != null && activeInstance.status == InstanceReadyStatus.READY_FOR_STAGE4_ENGINE) {
                            OutlinedButton(
                                onClick = { onOpenGameWindow(activeInstance) },
                                border = BorderStroke(1.dp, SolarAmber.copy(alpha = 0.7f)),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(46.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.PlayArrow,
                                    contentDescription = null,
                                    tint = SolarGold
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "ABRIR JANELA DO JOGO (GLES 3.2 + HUD)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SolarGold
                                )
                            }
                        }

                        if (!state.hasValidatedMicrosoftLicense) {
                            TextButton(onClick = onGoToAccounts) {
                                Text(
                                    text = "Dica: entre com sua conta Microsoft na aba Contas para validar licença e liberar o Modo Offline Legítimo ->",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SolarAmber
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = SolarSurface),
                border = BorderStroke(1.dp, SolarBorder),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Bolt,
                            contentDescription = null,
                            tint = SolarAmber,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Diagnóstico da Instância Selecionada",
                            style = MaterialTheme.typography.titleMedium,
                            color = SolarTextPrimary
                        )
                    }
                    Text(
                        text = "• Runtime selecionado: ${requiredJava.displayLabel}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = SolarTextSecondary
                    )
                    Text(
                        text = "• Renderizador mobile: ${recommendedRenderer.displayLabel}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = SolarTextSecondary
                    )
                    Text(
                        text = "• Mods instalados na pasta isolada (.minecraft/mods): ${installedModsForSelected.size}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = SolarGold
                    )
                    if (installedModsForSelected.isNotEmpty()) {
                        Text(
                            text = installedModsForSelected.joinToString(", "),
                            style = MaterialTheme.typography.labelSmall,
                            color = SolarSuccess
                        )
                    }
                }
            }
        }

        item {
            SectionHeader(
                title = "Troca Rápida de Perfil Solar",
                subtitle = "Atualiza automaticamente a memória segura (-Xmx) e reescreve o options.txt da instância"
            )
        }

        items(SolarPerformanceProfile.entries) { profile ->
            CompactProfileSelectorRow(
                profile = profile,
                isSelected = state.selectedProfile == profile,
                onSelect = { onSelectProfile(profile) }
            )
        }
    }
}

@Composable
private fun InstancesTabContent(
    state: SolarUiState,
    installedModsForSelected: List<String>,
    optionsTxtPreview: String,
    onFetchMojangCatalog: () -> Unit,
    onToggleSnapshots: (Boolean) -> Unit,
    onCreateInstance: (name: String, mcVersion: String, loader: ModLoaderType, boostPack: Boolean) -> Unit,
    onSelectInstance: (String) -> Unit,
    onDeleteInstance: (String) -> Unit,
    onDownloadAndVerifyInstance: (SolarInstance) -> Unit
) {
    var newInstanceName by remember { mutableStateOf("") }
    var selectedVersionToCreate by remember {
        mutableStateOf(MinecraftCompatibilityCatalog.PRIMARY_PRIORITY_VERSION)
    }
    var selectedLoader by remember { mutableStateOf(ModLoaderType.FABRIC) }
    var includeBoostPack by remember { mutableStateOf(true) }

    val visibleVersions = remember(state.mojangCatalog, state.showSnapshotsInCatalog) {
        if (state.mojangCatalog.isEmpty()) {
            MinecraftCompatibilityCatalog.featuredVersions.map { it.versionId }
        } else {
            state.mojangCatalog
                .filter { state.showSnapshotsInCatalog || it.type == "release" }
                .map { it.id }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            SectionHeader(
                title = "Instâncias Isoladas & Downloader Oficial",
                subtitle = "Cada instância tem sua própria pasta .minecraft, mods/ e options.txt verificado"
            )
        }

        // Criador de nova instância conectado ao version_manifest_v2.json completo da Mojang
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = SolarSurface),
                border = BorderStroke(1.dp, SolarBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Criar Nova Instância Isolada",
                            style = MaterialTheme.typography.titleMedium,
                            color = SolarGold
                        )
                        OutlinedButton(
                            onClick = onFetchMojangCatalog,
                            enabled = !state.isFetchingCatalog,
                            border = BorderStroke(1.dp, SolarAmber),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = null,
                                tint = SolarGold,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (state.isFetchingCatalog) {
                                    "Buscando..."
                                } else if (state.mojangCatalog.isEmpty()) {
                                    "Carregar Todas Versões Mojang"
                                } else {
                                    "${state.mojangCatalog.size} versões oficiais"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = SolarGold
                            )
                        }
                    }

                    OutlinedTextField(
                        value = newInstanceName,
                        onValueChange = { newInstanceName = it },
                        label = { Text("Nome da Instância (opcional)") },
                        placeholder = { Text("Ex.: Survival Amigos $selectedVersionToCreate") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Versão selecionada: $selectedVersionToCreate",
                            style = MaterialTheme.typography.labelLarge,
                            color = SolarTextPrimary
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "Snapshots",
                                style = MaterialTheme.typography.labelSmall,
                                color = SolarTextMuted
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Switch(
                                checked = state.showSnapshotsInCatalog,
                                onCheckedChange = onToggleSnapshots
                            )
                        }
                    }

                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(visibleVersions.take(80)) { verId ->
                            val isPrimary = verId == MinecraftCompatibilityCatalog.PRIMARY_PRIORITY_VERSION
                            FilterChip(
                                selected = selectedVersionToCreate == verId,
                                onClick = { selectedVersionToCreate = verId },
                                label = {
                                    Text(if (isPrimary) "$verId ★" else verId)
                                }
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        ModLoaderType.entries.forEach { loader ->
                            FilterChip(
                                selected = selectedLoader == loader,
                                onClick = { selectedLoader = loader },
                                label = { Text(loader.displayLabel) }
                            )
                        }
                    }

                    if (selectedLoader == ModLoaderType.FABRIC) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Solar Boost Pack (Modrinth SHA-512)",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = SolarTextPrimary
                                )
                                Text(
                                    text = "Baixa Sodium, Lithium, FerriteCore, ImmediatelyFast e EntityCulling oficiais.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SolarTextSecondary
                                )
                            }
                            Switch(
                                checked = includeBoostPack,
                                onCheckedChange = { includeBoostPack = it }
                            )
                        }
                    }

                    Button(
                        onClick = {
                            val finalName = newInstanceName.trim().ifBlank {
                                "Solar $selectedVersionToCreate (${selectedLoader.displayLabel})"
                            }
                            onCreateInstance(
                                finalName,
                                selectedVersionToCreate,
                                selectedLoader,
                                includeBoostPack
                            )
                            newInstanceName = ""
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SolarAmber,
                            contentColor = Color(0xFF1A1000)
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(imageVector = Icons.Default.Add, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("CRIAR INSTÂNCIA COM OPTIONS.TXT OTIMIZADO")
                    }
                }
            }
        }

        // Lista de instâncias criadas
        items(state.instances) { instance ->
            val isSelected = state.selectedInstance?.id == instance.id
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (isSelected) Color(0xFF231706) else SolarSurface
                ),
                border = BorderStroke(
                    width = if (isSelected) 1.5.dp else 1.dp,
                    color = if (isSelected) SolarAmber else SolarBorder
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onSelectInstance(instance.id) }
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = instance.displayName,
                                style = MaterialTheme.typography.titleMedium,
                                color = if (isSelected) SolarGold else SolarTextPrimary
                            )
                            Text(
                                text = "MC ${instance.minecraftVersion} • ${instance.loaderType.displayLabel}" +
                                    (instance.fabricLoaderVersion?.let { " ($it)" } ?: "") +
                                    " • Perfil ${instance.performanceProfile.titlePt}",
                                style = MaterialTheme.typography.labelSmall,
                                color = SolarTextSecondary
                            )
                        }

                        if (state.instances.size > 1) {
                            IconButton(onClick = { onDeleteInstance(instance.id) }) {
                                Icon(
                                    imageVector = Icons.Default.Delete,
                                    contentDescription = "Remover instância",
                                    tint = SolarDanger
                                )
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "${instance.status.labelPt} • ${instance.installedModCount} mods",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (instance.status == InstanceReadyStatus.READY_FOR_STAGE4_ENGINE) {
                                SolarSuccess
                            } else {
                                SolarGold
                            }
                        )

                        OutlinedButton(
                            onClick = { onDownloadAndVerifyInstance(instance) },
                            enabled = state.activeDownloadProgress == null,
                            border = BorderStroke(1.dp, SolarAmber),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CloudDownload,
                                contentDescription = null,
                                tint = SolarGold,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (instance.status == InstanceReadyStatus.READY_FOR_STAGE4_ENGINE) {
                                    "Reverificar SHA"
                                } else {
                                    "Baixar Oficial"
                                },
                                color = SolarGold
                            )
                        }
                    }
                }
            }
        }

        // Inspeção transparente do options.txt real gravado no disco
        if (optionsTxtPreview.isNotBlank()) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = SolarSurfaceLow),
                    border = BorderStroke(1.dp, SolarBorder),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Arquivo real gravado (.minecraft/options.txt):",
                            style = MaterialTheme.typography.labelLarge,
                            color = SolarGold
                        )
                        Text(
                            text = optionsTxtPreview,
                            style = MaterialTheme.typography.labelSmall,
                            color = SolarTextSecondary
                        )
                        if (installedModsForSelected.isNotEmpty()) {
                            HorizontalDivider(color = SolarBorder)
                            Text(
                                text = "Mods SHA-512 presentes em .minecraft/mods/:",
                                style = MaterialTheme.typography.labelLarge,
                                color = SolarSuccess
                            )
                            Text(
                                text = installedModsForSelected.joinToString("\n"),
                                style = MaterialTheme.typography.labelSmall,
                                color = SolarTextPrimary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CompactProfileSelectorRow(
    profile: SolarPerformanceProfile,
    isSelected: Boolean,
    onSelect: () -> Unit
) {
    val borderColor = if (isSelected) SolarAmber else SolarBorder
    val containerColor = if (isSelected) Color(0xFF221606) else SolarSurface

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(if (isSelected) 1.5.dp else 1.dp, borderColor),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onSelect)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = profile.titlePt,
                        style = MaterialTheme.typography.titleMedium,
                        color = if (isSelected) SolarGold else SolarTextPrimary
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    SolarPillBadge(
                        text = profile.badgePt,
                        backgroundColor = SolarSurfaceHigh,
                        contentColor = SolarAmber
                    )
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = profile.summaryPt,
                    style = MaterialTheme.typography.bodyMedium,
                    color = SolarTextSecondary
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            if (isSelected) {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = "Selecionado",
                    tint = SolarAmber,
                    modifier = Modifier.size(26.dp)
                )
            }
        }
    }
}

@Composable
private fun ProfilesTabContent(
    state: SolarUiState,
    onSelectProfile: (SolarPerformanceProfile) -> Unit,
    onToggleAmoled: (Boolean) -> Unit,
    onToggle120Hz: (Boolean) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            SectionHeader(
                title = "Perfis de Desempenho & Memória Segura",
                subtitle = "Calibrados automaticamente para ${state.deviceSpecs.totalRamMb} MB de RAM detectados neste aparelho"
            )
        }

        items(SolarPerformanceProfile.entries) { profile ->
            DetailedProfileCard(
                profile = profile,
                isSelected = state.selectedProfile == profile,
                onSelect = { onSelectProfile(profile) }
            )
        }

        item {
            MemoryBudgetBreakdownCard(budget = state.memoryBudget)
        }

        item {
            DisplayAndThemePreferencesCard(
                amoledTrueBlack = state.amoledTrueBlack,
                prefer120HzUi = state.prefer120HzUi,
                maxSupportedHz = state.deviceSpecs.maxRefreshRateHz,
                onToggleAmoled = onToggleAmoled,
                onToggle120Hz = onToggle120Hz
            )
        }
    }
}

@Composable
private fun DetailedProfileCard(
    profile: SolarPerformanceProfile,
    isSelected: Boolean,
    onSelect: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) Color(0xFF231706) else SolarSurface
        ),
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) SolarAmber else SolarBorder
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onSelect)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = profile.titlePt,
                    style = MaterialTheme.typography.titleLarge,
                    color = if (isSelected) SolarGold else SolarTextPrimary
                )
                SolarPillBadge(
                    text = profile.badgePt,
                    backgroundColor = if (isSelected) SolarAmber else SolarSurfaceHigh,
                    contentColor = if (isSelected) Color(0xFF1A1000) else SolarGold
                )
            }

            Text(
                text = profile.summaryPt,
                style = MaterialTheme.typography.bodyMedium,
                color = SolarTextSecondary
            )

            HorizontalDivider(color = SolarBorder.copy(alpha = 0.6f))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                MetricMiniColumn("Escala Res.", "${profile.resolutionScalePercent}%")
                MetricMiniColumn("Visão / Sim.", "${profile.renderDistanceChunks} / ${profile.simulationDistanceChunks} ch")
                MetricMiniColumn("Alvo FPS", "Até ${profile.targetFpsCap} FPS")
                MetricMiniColumn("Pausa G1GC", "${profile.maxGcPauseMillis} ms")
            }

            Text(
                text = "Gráficos: ${profile.graphicsPresetPt} • Partículas: ${profile.particlesSettingPt}",
                style = MaterialTheme.typography.labelSmall,
                color = SolarTextMuted
            )
        }
    }
}

@Composable
private fun MemoryBudgetBreakdownCard(budget: MemoryBudgetResult) {
    val heapFraction = (budget.recommendedHeapMb.toFloat() / budget.totalDeviceRamMb.toFloat())
        .coerceIn(0.1f, 0.9f)

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = SolarSurface),
        border = BorderStroke(1.dp, SolarBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Cálculo Automático de Memória Segura",
                style = MaterialTheme.typography.titleLarge,
                color = SolarGold
            )

            Text(
                text = "Heap Java Recomendada (-Xmx): ${budget.recommendedHeapMb} MB",
                style = MaterialTheme.typography.titleMedium,
                color = SolarTextPrimary
            )

            LinearProgressIndicator(
                progress = { heapFraction },
                color = SolarAmber,
                trackColor = SolarSurfaceHigh,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp)
                    .clip(RoundedCornerShape(6.dp))
            )

            Text(
                text = budget.explanationPt,
                style = MaterialTheme.typography.bodyMedium,
                color = SolarTextSecondary
            )

            Surface(
                color = SolarSurfaceLow,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, SolarBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = "Argumentos JVM G1GC gerados para este perfil:",
                        style = MaterialTheme.typography.labelLarge,
                        color = SolarAmber
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = budget.jvmFlagsPreview.joinToString(" "),
                        style = MaterialTheme.typography.labelSmall,
                        color = SolarTextSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun DisplayAndThemePreferencesCard(
    amoledTrueBlack: Boolean,
    prefer120HzUi: Boolean,
    maxSupportedHz: Int,
    onToggleAmoled: (Boolean) -> Unit,
    onToggle120Hz: (Boolean) -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = SolarSurface),
        border = BorderStroke(1.dp, SolarBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Tela AMOLED & Fluidez Solar (120 Hz)",
                style = MaterialTheme.typography.titleMedium,
                color = SolarTextPrimary
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Preto Puro AMOLED (#050507)",
                        style = MaterialTheme.typography.bodyLarge,
                        color = SolarTextPrimary
                    )
                    Text(
                        text = "Desliga pixels escuros na tela AMOLED do Redmi Note 14 4G para poupar bateria.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = SolarTextSecondary
                    )
                }
                Switch(
                    checked = amoledTrueBlack,
                    onCheckedChange = onToggleAmoled,
                    colors = SwitchDefaults.colors(checkedThumbColor = SolarAmber)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Priorizar Taxa Máxima da Tela (${maxSupportedHz} Hz)",
                        style = MaterialTheme.typography.bodyLarge,
                        color = SolarTextPrimary
                    )
                    Text(
                        text = "Solicita ao Android o modo de atualização mais fluido suportado pelo painel.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = SolarTextSecondary
                    )
                }
                Switch(
                    checked = prefer120HzUi,
                    onCheckedChange = onToggle120Hz,
                    colors = SwitchDefaults.colors(checkedThumbColor = SolarAmber)
                )
            }
        }
    }
}

@Composable
private fun AccountsAndOfflineTabContent(
    state: SolarUiState,
    onSaveCustomClientId: (String) -> Unit,
    onStartMicrosoftDeviceSignIn: () -> Unit,
    onCancelMicrosoftSignIn: () -> Unit,
    onSignOutAccount: () -> Unit,
    onActivateLegitimateOfflineMode: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val uriHandler = LocalUriHandler.current
    var clientIdInput by remember(state.customMicrosoftClientId) {
        mutableStateOf(state.customMicrosoftClientId)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            SectionHeader(
                title = "Contas & Modo Offline Legítimo",
                subtitle = "Criptografia Android Keystore (AES-256-GCM) e conformidade total com o EULA da Mojang"
            )
        }

        // Configuração Opção A: Secret do GitHub + Campo configurável no app
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = SolarSurfaceLow),
                border = BorderStroke(1.dp, SolarBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Configuração do Microsoft Client ID (Opção A)",
                        style = MaterialTheme.typography.titleMedium,
                        color = SolarGold
                    )
                    val hasSecretBuildId = BuildConfig.MICROSOFT_CLIENT_ID.isNotBlank()
                    Text(
                        text = if (hasSecretBuildId) {
                            "• Secret do GitHub Actions detectado no APK! Você também pode sobrescrevê-lo abaixo se desejar."
                        } else {
                            "• Nenhum Secret MICROSOFT_CLIENT_ID embutido neste build. Cole abaixo seu Application (client) ID do Azure ou adicione nos Secrets do GitHub."
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = SolarTextSecondary
                    )

                    OutlinedTextField(
                        value = clientIdInput,
                        onValueChange = { clientIdInput = it },
                        label = { Text("Application (client) ID — Azure") },
                        placeholder = { Text("xxxxxxxx-xxxx-xxxx-xxxx-xxxxxxxxxxxx") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (state.effectiveMicrosoftClientId != null) {
                                "ID válido configurado"
                            } else {
                                "Aguardando GUID válido"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = if (state.effectiveMicrosoftClientId != null) SolarSuccess else SolarOrange
                        )
                        OutlinedButton(
                            onClick = { onSaveCustomClientId(clientIdInput) },
                            border = BorderStroke(1.dp, SolarAmber),
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Text("Salvar ID no App", color = SolarGold)
                        }
                    }

                    Text(
                        text = OfflineModePolicy.AZURE_MOJANG_APPROVAL_EXPLANATION,
                        style = MaterialTheme.typography.labelSmall,
                        color = SolarTextMuted
                    )
                }
            }
        }

        // Card 1: Login Oficial Microsoft (Device Code -> Xbox -> XSTS -> Minecraft Services)
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = SolarSurface),
                border = BorderStroke(1.5.dp, SolarAmber),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Security,
                            contentDescription = null,
                            tint = SolarGold
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = OfflineModePolicy.OFFICIAL_AUTH_HEADLINE,
                            style = MaterialTheme.typography.titleLarge,
                            color = SolarGold
                        )
                    }

                    if (state.validatedAccount != null) {
                        val acc = state.validatedAccount
                        Surface(
                            color = SolarSuccess.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, SolarSuccess),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = "Conta Oficial Validada: ${acc.minecraftUsername}",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = SolarSuccess
                                )
                                Text(
                                    text = "UUID Oficial: ${acc.minecraftUuid}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SolarTextPrimary
                                )
                                Text(
                                    text = "Licença Minecraft: Java Edition confirmada • Tokens criptografados no Android Keystore",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SolarTextSecondary
                                )
                            }
                        }

                        OutlinedButton(
                            onClick = onSignOutAccount,
                            border = BorderStroke(1.dp, SolarDanger),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Sair e Apagar Cofre Criptografado", color = SolarDanger)
                        }
                    } else {
                        Text(
                            text = OfflineModePolicy.OFFICIAL_AUTH_DESCRIPTION,
                            style = MaterialTheme.typography.bodyMedium,
                            color = SolarTextPrimary
                        )

                        if (state.activeDeviceChallenge != null) {
                            val challenge = state.activeDeviceChallenge
                            Surface(
                                color = SolarSurfaceLow,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, SolarAmber),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        text = "Digite este código em ${challenge.verificationUri}:",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = SolarTextSecondary
                                    )
                                    Text(
                                        text = challenge.userCode,
                                        style = MaterialTheme.typography.headlineLarge,
                                        color = SolarGold
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(
                                            onClick = {
                                                clipboard.setText(AnnotatedString(challenge.userCode))
                                            }
                                        ) {
                                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Copiar Código")
                                        }
                                        Button(
                                            onClick = {
                                                clipboard.setText(AnnotatedString(challenge.userCode))
                                                runCatching { uriHandler.openUri(challenge.verificationUri) }
                                            },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = SolarAmber,
                                                contentColor = Color(0xFF1A1000)
                                            )
                                        ) {
                                            Icon(Icons.Default.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Abrir Navegador")
                                        }
                                    }
                                    TextButton(onClick = onCancelMicrosoftSignIn) {
                                        Text("Cancelar tentativa", color = SolarDanger)
                                    }
                                }
                            }
                        } else {
                            Button(
                                onClick = onStartMicrosoftDeviceSignIn,
                                enabled = !state.isSigningIn && state.effectiveMicrosoftClientId != null,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = SolarAmber,
                                    contentColor = Color(0xFF1A1000)
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = if (state.effectiveMicrosoftClientId != null) {
                                        "ENTRAR COM MICROSOFT (GERAR CÓDIGO NA TELA)"
                                    } else {
                                        "CONFIGURE O CLIENT ID ACIMA PARA ENTRAR"
                                    },
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }

                    state.authStatusMessagePt?.let { statusMsg ->
                        Text(
                            text = statusMsg,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (state.isAuthPendingMojangApproval) SolarOrange else SolarGold
                        )
                    }
                }
            }
        }

        // Card 2: Modo Offline Legítimo (Destravado apenas após validação Microsoft real)
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = SolarSurface),
                border = BorderStroke(1.dp, SolarBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = null,
                                tint = if (state.hasValidatedMicrosoftLicense) SolarSuccess else SolarOrange
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Modo Offline Legítimo",
                                style = MaterialTheme.typography.titleLarge,
                                color = SolarTextPrimary
                            )
                        }

                        SolarPillBadge(
                            text = if (state.hasValidatedMicrosoftLicense) "LIBERADO" else "BLOQUEADO",
                            backgroundColor = if (state.hasValidatedMicrosoftLicense) {
                                SolarSuccess.copy(alpha = 0.2f)
                            } else {
                                SolarOrange.copy(alpha = 0.18f)
                            },
                            contentColor = if (state.hasValidatedMicrosoftLicense) SolarSuccess else SolarGold
                        )
                    }

                    Text(
                        text = SolarStateFactory.offlineStatusSummary(state.validatedAccount),
                        style = MaterialTheme.typography.bodyMedium,
                        color = SolarGold
                    )

                    if (state.activeOfflineSession != null) {
                        Surface(
                            color = SolarSurfaceLow,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, SolarSuccess),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = "Sessão Offline Legítima pronta: Jogador ${state.activeOfflineSession.username} " +
                                    "(UUID fixo oficial ${state.activeOfflineSession.uuid}).",
                                style = MaterialTheme.typography.labelSmall,
                                color = SolarSuccess,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }

                    HorizontalDivider(color = SolarBorder)

                    Text(
                        text = "Para que serve o Modo Offline (Uso Permitido):",
                        style = MaterialTheme.typography.titleMedium,
                        color = SolarSuccess
                    )
                    OfflineModePolicy.allowedUsesPt.forEach { allowed ->
                        BulletRow(text = allowed, bulletColor = SolarSuccess)
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    Text(
                        text = "O que o Modo Offline NÃO faz (Aviso Claro):",
                        style = MaterialTheme.typography.titleMedium,
                        color = SolarDanger
                    )
                    OfflineModePolicy.clearLimitationsPt.forEach { limitation ->
                        BulletRow(text = limitation, bulletColor = SolarDanger)
                    }

                    OutlinedButton(
                        onClick = onActivateLegitimateOfflineMode,
                        enabled = state.hasValidatedMicrosoftLicense,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (state.hasValidatedMicrosoftLicense) {
                                "Ativar Sessão Offline Legítima (${state.validatedAccount?.minecraftUsername})"
                            } else {
                                "Bloqueado: valide sua conta Microsoft primeiro"
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HardwareTabContent(
    specs: DeviceSpecs,
    budget: MemoryBudgetResult,
    onRefreshHardware: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Raio-X Real do Aparelho",
                        style = MaterialTheme.typography.headlineMedium,
                        color = SolarTextPrimary
                    )
                    Text(
                        text = "Dados lidos ao vivo do Android e do driver OpenGL ES (nada simulado)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = SolarTextSecondary
                    )
                }
                OutlinedButton(
                    onClick = onRefreshHardware,
                    border = BorderStroke(1.dp, SolarAmber),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("Atualizar", color = SolarGold)
                }
            }
        }

        item {
            HardwareGroupCard(
                title = "Aparelho & Sistema",
                rows = listOf(
                    "Fabricante / Marca" to "${specs.manufacturer} (${specs.brand})",
                    "Modelo / Codinome" to "${specs.model} (${specs.deviceCodename})",
                    "Versão do Android" to "Android ${specs.androidRelease} (API ${specs.sdkInt})",
                    "Tela & Taxa Máxima" to "${specs.displayResolution} • até ${specs.maxRefreshRateHz} Hz"
                )
            )
        }

        item {
            HardwareGroupCard(
                title = "Processador (CPU) & Placa Gráfica (GPU)",
                rows = listOf(
                    "SoC / Plataforma" to specs.socModel,
                    "Arquitetura / Núcleos" to "${specs.cpuArchitecture} • ${specs.cpuCores} núcleos",
                    "Clock Máximo Lido" to (specs.maxCpuFreqMhz?.let { "$it MHz" } ?: "Não exposto pelo kernel"),
                    "Fornecedor GPU" to specs.gpuVendor,
                    "Modelo GPU (Renderer)" to specs.gpuRenderer,
                    "Versão OpenGL ES" to specs.glEsVersion
                )
            )
        }

        item {
            HardwareGroupCard(
                title = "Memória RAM (Tempo Real)",
                rows = listOf(
                    "RAM Total Visível" to "${specs.totalRamMb} MB (~${specs.totalRamGbApprox} GB)",
                    "RAM Livre Agora" to "${specs.availableRamMb} MB",
                    "Reserva Android/HyperOS" to "~${budget.estimatedAndroidOsReserveMb} MB",
                    "Reserva Gráfica/Nativa" to "~${budget.estimatedNativeAndGlOverheadMb} MB",
                    "Heap Java Segura (-Xmx)" to "${budget.recommendedHeapMb} MB (faixa ${budget.minSafeHeapMb}–${budget.maxSafeHeapMb} MB)"
                )
            )
        }

        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = SolarSurfaceLow),
                border = BorderStroke(1.dp, SolarBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (specs.isSnapdragon685OrAdreno610Class) {
                            Icons.Default.Info
                        } else {
                            Icons.Default.Warning
                        },
                        contentDescription = null,
                        tint = SolarGold
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = if (specs.isSnapdragon685OrAdreno610Class) {
                            "Hardware alvo detectado (família Snapdragon 685 / Adreno 610)! Os perfis Solar estão usando a curva exata de memória e OpenGL ES 3.2 para este dispositivo."
                        } else {
                            "Aparelho compatível detectado! O Solar Client adaptou automaticamente o limite de memória segura para ${specs.totalRamMb} MB de RAM."
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = SolarTextSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun HardwareGroupCard(
    title: String,
    rows: List<Pair<String, String>>
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = SolarSurface),
        border = BorderStroke(1.dp, SolarBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = SolarGold
            )
            rows.forEachIndexed { index, (label, value) ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodyMedium,
                        color = SolarTextMuted,
                        modifier = Modifier.weight(0.44f)
                    )
                    Text(
                        text = value,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = SolarTextPrimary,
                        modifier = Modifier.weight(0.56f)
                    )
                }
                if (index < rows.lastIndex) {
                    HorizontalDivider(color = SolarBorder.copy(alpha = 0.45f))
                }
            }
        }
    }
}

@Composable
internal fun SectionHeader(title: String, subtitle: String) {
    Column {
        Text(
            text = title,
            style = MaterialTheme.typography.titleLarge,
            color = SolarTextPrimary
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = SolarTextSecondary
        )
    }
}

@Composable
private fun MetricMiniColumn(label: String, value: String) {
    Column {
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = SolarTextMuted)
        Text(text = value, style = MaterialTheme.typography.labelLarge, color = SolarGold)
    }
}

@Composable
private fun SolarPillBadge(
    text: String,
    backgroundColor: Color,
    contentColor: Color
) {
    Surface(
        color = backgroundColor,
        shape = RoundedCornerShape(50),
        modifier = Modifier.padding(vertical = 2.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = contentColor,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun BulletRow(text: String, bulletColor: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .padding(top = 7.dp)
                .size(7.dp)
                .clip(CircleShape)
                .background(bulletColor)
        )
        Spacer(modifier = Modifier.width(10.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = SolarTextSecondary
        )
    }
}
