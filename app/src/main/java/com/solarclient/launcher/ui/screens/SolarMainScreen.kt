package com.solarclient.launcher.ui.screens

import androidx.compose.animation.animateColorAsState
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
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.solarclient.launcher.core.account.OfflineModePolicy
import com.solarclient.launcher.core.hardware.DeviceSpecs
import com.solarclient.launcher.core.profile.MemoryBudgetResult
import com.solarclient.launcher.core.profile.SolarPerformanceProfile
import com.solarclient.launcher.core.version.MinecraftCompatibilityCatalog
import com.solarclient.launcher.core.version.MinecraftVersionPreset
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
import com.solarclient.launcher.ui.theme.SolarSurface
import com.solarclient.launcher.ui.theme.SolarSurfaceHigh
import com.solarclient.launcher.ui.theme.SolarSurfaceLow
import com.solarclient.launcher.ui.theme.SolarTextMuted
import com.solarclient.launcher.ui.theme.SolarTextPrimary
import com.solarclient.launcher.ui.theme.SolarTextSecondary

@Composable
fun SolarMainScreen(
    state: SolarUiState,
    onSelectTab: (SolarTab) -> Unit,
    onSelectProfile: (SolarPerformanceProfile) -> Unit,
    onSelectVersion: (MinecraftVersionPreset) -> Unit,
    onToggleAmoled: (Boolean) -> Unit,
    onToggle120Hz: (Boolean) -> Unit,
    onRefreshHardware: () -> Unit
) {
    var showStageNoticeDialog by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            SolarTopHeader(
                specs = state.deviceSpecs,
                selectedProfile = state.selectedProfile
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
                    onSelectProfile = onSelectProfile,
                    onSelectVersion = onSelectVersion,
                    onClickLaunchPreview = { showStageNoticeDialog = true },
                    onGoToAccounts = { onSelectTab(SolarTab.ACCOUNTS) }
                )

                SolarTab.PROFILES -> ProfilesTabContent(
                    state = state,
                    onSelectProfile = onSelectProfile,
                    onToggleAmoled = onToggleAmoled,
                    onToggle120Hz = onToggle120Hz
                )

                SolarTab.ACCOUNTS -> AccountsAndOfflineTabContent(
                    hasValidatedMicrosoftLicense = state.hasValidatedMicrosoftLicense,
                    onClickMicrosoftLoginPreview = { showStageNoticeDialog = true }
                )

                SolarTab.HARDWARE -> HardwareTabContent(
                    specs = state.deviceSpecs,
                    budget = state.memoryBudget,
                    onRefreshHardware = onRefreshHardware
                )
            }
        }
    }

    if (showStageNoticeDialog) {
        AlertDialog(
            onDismissRequest = { showStageNoticeDialog = false },
            containerColor = SolarSurface,
            titleContentColor = SolarGold,
            textContentColor = SolarTextPrimary,
            title = {
                Text(
                    text = "Etapa 2 — Fundação Solar UI Concluída",
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Text(
                    text = "Transparência total: nesta Etapa 2 construímos o aplicativo base Android 120 Hz, " +
                        "o Detector Real de Hardware, os 3 Perfis com cálculo automático de memória segura e o " +
                        "desenho transparente do Login Microsoft + Modo Offline Legítimo.\n\n" +
                        "O download real de versões/mods (Mojang + Fabric + Modrinth) e a autenticação Microsoft " +
                        "entram na Etapa 3, e o motor nativo OpenJDK/OpenGL entra na Etapa 4.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(onClick = { showStageNoticeDialog = false }) {
                    Text("Entendi", color = SolarAmber, fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}

@Composable
private fun SolarTopHeader(
    specs: DeviceSpecs,
    selectedProfile: SolarPerformanceProfile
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
                    .padding(horizontal = 18.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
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
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "SOLAR CLIENT",
                            style = MaterialTheme.typography.titleLarge,
                            color = SolarTextPrimary
                        )
                        Text(
                            text = "${specs.model} • ${specs.totalRamGbApprox} GB RAM • ${specs.maxRefreshRateHz} Hz",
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
            SolarTab.PROFILES to Icons.Default.Speed,
            SolarTab.ACCOUNTS to Icons.Default.AccountCircle,
            SolarTab.HARDWARE to Icons.Default.Memory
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
    onSelectProfile: (SolarPerformanceProfile) -> Unit,
    onSelectVersion: (MinecraftVersionPreset) -> Unit,
    onClickLaunchPreview: () -> Unit,
    onGoToAccounts: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            HeroLaunchCard(
                state = state,
                onClickLaunchPreview = onClickLaunchPreview,
                onGoToAccounts = onGoToAccounts
            )
        }

        item {
            SectionHeader(
                title = "Versão do Minecraft (Suporte Multi-Versão)",
                subtitle = "Prioridade máxima calibrada na 1.21.11 + compatibilidade de 1.8.9 até 26.x"
            )
            Spacer(modifier = Modifier.height(10.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(MinecraftCompatibilityCatalog.featuredVersions) { preset ->
                    VersionChipCard(
                        preset = preset,
                        isSelected = preset.versionId == state.selectedVersion.versionId,
                        onClick = { onSelectVersion(preset) }
                    )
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
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Bolt,
                            contentDescription = null,
                            tint = SolarAmber,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Configuração Automática para ${state.selectedVersion.versionId}",
                            style = MaterialTheme.typography.titleMedium,
                            color = SolarTextPrimary
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "• Runtime Java: ${state.selectedVersion.requiredJava.displayLabel}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = SolarTextSecondary
                    )
                    Text(
                        text = "• Renderizador Mobile: ${state.selectedVersion.recommendedRenderer.displayLabel}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = SolarTextSecondary
                    )
                    Text(
                        text = "• Memória Java Segura (-Xmx): ${state.memoryBudget.recommendedHeapMb} MB " +
                            "(calculada para ${state.deviceSpecs.totalRamGbApprox} GB RAM)",
                        style = MaterialTheme.typography.bodyMedium,
                        color = SolarGold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = state.selectedVersion.notesPt,
                        style = MaterialTheme.typography.labelSmall,
                        color = SolarTextMuted
                    )
                }
            }
        }

        item {
            SectionHeader(
                title = "Troca Rápida de Perfil Solar",
                subtitle = "Toque para recalibrar escala de resolução, chunks e memória segura na hora"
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
private fun HeroLaunchCard(
    state: SolarUiState,
    onClickLaunchPreview: () -> Unit,
    onGoToAccounts: () -> Unit
) {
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
                        colors = listOf(
                            Color(0xFF281704),
                            SolarSurface,
                            SolarSurfaceLow
                        )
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
                        text = if (state.selectedVersion.isPrimaryTarget) {
                            "FOCO PRINCIPAL • MC ${state.selectedVersion.versionId}"
                        } else {
                            "COMPATÍVEL • MC ${state.selectedVersion.versionId}"
                        },
                        backgroundColor = SolarAmber.copy(alpha = 0.18f),
                        contentColor = SolarGold
                    )

                    if (state.deviceSpecs.isSnapdragon685OrAdreno610Class) {
                        SolarPillBadge(
                            text = "CALIBRADO P/ ADRENO 610",
                            backgroundColor = SolarSuccess.copy(alpha = 0.18f),
                            contentColor = SolarSuccess
                        )
                    }
                }

                Text(
                    text = "Minecraft ${state.selectedVersion.versionId}",
                    style = MaterialTheme.typography.headlineLarge,
                    color = SolarTextPrimary
                )

                Text(
                    text = "Perfil ${state.selectedProfile.titlePt} • Escala ${state.selectedProfile.resolutionScalePercent}% • " +
                        "${state.selectedProfile.renderDistanceChunks} Chunks • Heap ${state.memoryBudget.recommendedHeapMb} MB",
                    style = MaterialTheme.typography.bodyMedium,
                    color = SolarTextSecondary
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onClickLaunchPreview,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SolarAmber,
                            contentColor = Color(0xFF170E00)
                        ),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(52.dp)
                    ) {
                        Icon(imageVector = Icons.Default.PlayArrow, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "PREPARAR JOGO (ETAPA 3/4)",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }

                    OutlinedButton(
                        onClick = onGoToAccounts,
                        border = BorderStroke(1.dp, SolarBorder),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.height(52.dp)
                    ) {
                        Text(text = "Conta", color = SolarGold)
                    }
                }
            }
        }
    }
}

@Composable
private fun VersionChipCard(
    preset: MinecraftVersionPreset,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val bgColor by animateColorAsState(
        targetValue = if (isSelected) Color(0xFF2D1B03) else SolarSurface,
        label = "versionBg"
    )
    val borderColor by animateColorAsState(
        targetValue = if (isSelected) SolarAmber else SolarBorder,
        label = "versionBorder"
    )

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = bgColor),
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier
            .width(168.dp)
            .clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = preset.versionId,
                    style = MaterialTheme.typography.titleLarge,
                    color = if (isSelected) SolarGold else SolarTextPrimary
                )
                if (preset.isPrimaryTarget) {
                    SolarPillBadge(
                        text = "ALVO #1",
                        backgroundColor = SolarAmber,
                        contentColor = Color(0xFF1A1000)
                    )
                }
            }
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = preset.familyLabel,
                style = MaterialTheme.typography.labelSmall,
                color = SolarTextSecondary
            )
            Text(
                text = "Java ${preset.requiredJava.majorVersion}",
                style = MaterialTheme.typography.labelSmall,
                color = SolarTextMuted
            )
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
    hasValidatedMicrosoftLicense: Boolean,
    onClickMicrosoftLoginPreview: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            SectionHeader(
                title = "Contas & Modo Offline Legítimo",
                subtitle = "Transparência total e respeito integral ao EULA oficial da Mojang / Microsoft"
            )
        }

        // Card 1: Login Oficial Microsoft (Padrão)
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = SolarSurface),
                border = BorderStroke(1.5.dp, SolarAmber),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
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

                    Text(
                        text = OfflineModePolicy.OFFICIAL_AUTH_DESCRIPTION,
                        style = MaterialTheme.typography.bodyMedium,
                        color = SolarTextPrimary
                    )

                    Text(
                        text = "• Permite jogar em servidores originais (online-mode ligado), carregar sua skin/capa oficial e liberar o Modo Offline Legítimo neste aparelho.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = SolarTextSecondary
                    )

                    Button(
                        onClick = onClickMicrosoftLoginPreview,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = SolarAmber,
                            contentColor = Color(0xFF1A1000)
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "ENTRAR COM MICROSOFT (CÓDIGO NA TELA — ETAPA 3)",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                }
            }
        }

        // Card 2: Modo Offline Legítimo (Bloqueado até validar conta Microsoft)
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
                                tint = if (hasValidatedMicrosoftLicense) SolarSuccess else SolarOrange
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Modo Offline Legítimo",
                                style = MaterialTheme.typography.titleLarge,
                                color = SolarTextPrimary
                            )
                        }

                        SolarPillBadge(
                            text = if (hasValidatedMicrosoftLicense) "DESBLOQUEADO" else "AGUARDANDO CONTA OFICIAL",
                            backgroundColor = if (hasValidatedMicrosoftLicense) {
                                SolarSuccess.copy(alpha = 0.2f)
                            } else {
                                SolarOrange.copy(alpha = 0.18f)
                            },
                            contentColor = if (hasValidatedMicrosoftLicense) SolarSuccess else SolarGold
                        )
                    }

                    Text(
                        text = SolarStateFactory.offlineStatusSummary(hasValidatedMicrosoftLicense),
                        style = MaterialTheme.typography.bodyMedium,
                        color = SolarGold
                    )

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
                        onClick = {},
                        enabled = hasValidatedMicrosoftLicense,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = if (hasValidatedMicrosoftLicense) {
                                "Iniciar Sessão Offline Legítima"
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
private fun SectionHeader(title: String, subtitle: String) {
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
