package com.solarclient.launcher.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.solarclient.launcher.core.game.PreflightSeverity
import com.solarclient.launcher.core.runtime.NativeRuntimeCatalog
import com.solarclient.launcher.core.version.MinecraftCompatibilityCatalog
import com.solarclient.launcher.ui.SolarUiState
import com.solarclient.launcher.ui.theme.SolarAmber
import com.solarclient.launcher.ui.theme.SolarBorder
import com.solarclient.launcher.ui.theme.SolarDanger
import com.solarclient.launcher.ui.theme.SolarGold
import com.solarclient.launcher.ui.theme.SolarSuccess
import com.solarclient.launcher.ui.theme.SolarSurface
import com.solarclient.launcher.ui.theme.SolarSurfaceHigh
import com.solarclient.launcher.ui.theme.SolarSurfaceLow
import com.solarclient.launcher.ui.theme.SolarTextMuted
import com.solarclient.launcher.ui.theme.SolarTextPrimary
import com.solarclient.launcher.ui.theme.SolarTextSecondary
import com.solarclient.launcher.ui.theme.SolarWarning

/**
 * Centro de Diagnóstico — item **obrigatório** da Etapa 4.
 *
 * Entrega:
 *  - Log do launcher em tempo real (já filtrado na entrada por `PiiRedactor`).
 *  - Botão de exportar `.txt` via `FileProvider` (sem tokens, e-mails ou UUIDs).
 *  - Resultado do pré-voo de lançamento, com o que aconteceu e o que fazer em português.
 *  - Botão para instalar o Java ARM64 correto da versão selecionada.
 *  - Estado honesto do motor (quantos componentes nativos já têm SHA-256 fixado).
 */
@Composable
fun DiagnosticsTabContent(
    state: SolarUiState,
    buildInfoLabel: String,
    onRefreshDiagnostics: () -> Unit,
    onExportDiagnostic: (List<String>) -> Unit,
    onClearLogs: () -> Unit,
    onInstallJavaRuntime: () -> Unit
) {
    val specs = state.deviceSpecs
    val instance = state.selectedInstance
    val (expectedJava, renderer) = MinecraftCompatibilityCatalog.resolveRuntimeForAnyVersion(
        instance?.minecraftVersion ?: MinecraftCompatibilityCatalog.PRIMARY_PRIORITY_VERSION
    )

    val environmentLines = listOf(
        "App: $buildInfoLabel",
        "Aparelho: ${specs.manufacturer} ${specs.model} (${specs.deviceCodename})",
        "SoC: ${specs.socModel} • ${specs.cpuCores} núcleos • ${specs.cpuArchitecture}",
        "GPU: ${specs.gpuVendor} / ${specs.gpuRenderer}",
        "OpenGL ES: ${specs.glEsVersion}",
        "Android: ${specs.androidRelease} (SDK ${specs.sdkInt})",
        "Tela: ${specs.displayResolution} • até ${specs.maxRefreshRateHz} Hz",
        "RAM total: ${specs.totalRamMb} MB • livre: ${specs.availableRamMb} MB",
        "Perfil ativo: ${state.selectedProfile.titlePt} • Heap: ${state.memoryBudget.recommendedHeapMb} MB",
        "Instância: ${instance?.displayName ?: "nenhuma"} • MC ${instance?.minecraftVersion ?: "—"}",
        "Java esperado: ${expectedJava.displayLabel}",
        "Renderizador recomendado: ${renderer.displayLabel}",
        "Conta: ${if (state.validatedAccount != null) "Microsoft validada" else "nenhuma / offline"}"
    )

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        item {
            SectionHeader(
                title = "Diagnóstico & Logs",
                subtitle = "Exporte um arquivo .txt sem tokens, senhas ou dados pessoais"
            )
        }

        // Exportação
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = SolarSurface),
                border = BorderStroke(1.dp, SolarAmber.copy(alpha = 0.55f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.BugReport,
                            contentDescription = null,
                            tint = SolarGold,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Exportar diagnóstico",
                            style = MaterialTheme.typography.titleMedium,
                            color = SolarTextPrimary
                        )
                    }
                    Text(
                        text = "O arquivo inclui modelo do aparelho, versão do Android, GPU, " +
                            "perfil ativo e as últimas linhas de log. Tokens, e-mails, UUIDs e " +
                            "senhas são removidos automaticamente antes de gravar.",
                        style = MaterialTheme.typography.labelSmall,
                        color = SolarTextSecondary
                    )

                    state.diagnosticsStatusPt?.let { status ->
                        Text(
                            text = status,
                            style = MaterialTheme.typography.labelSmall,
                            color = SolarGold
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { onExportDiagnostic(environmentLines) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SolarAmber,
                                contentColor = Color(0xFF1A1000)
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Share,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Exportar .txt", fontWeight = FontWeight.Bold)
                        }
                        OutlinedButton(
                            onClick = onRefreshDiagnostics,
                            border = BorderStroke(1.dp, SolarBorder),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = null,
                                tint = SolarGold,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        OutlinedButton(
                            onClick = onClearLogs,
                            border = BorderStroke(1.dp, SolarBorder),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.height(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = null,
                                tint = SolarDanger,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        // Pré-voo
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = SolarSurfaceLow),
                border = BorderStroke(1.dp, SolarBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Pré-voo de lançamento",
                        style = MaterialTheme.typography.titleMedium,
                        color = SolarGold
                    )
                    val preflight = state.lastPreflight
                    if (preflight == null) {
                        Text(
                            text = "Ainda não executado. Toque em \"Verificar e Jogar\" na aba " +
                                "Início para checar arquivos, Java, conta, memória e temperatura.",
                            style = MaterialTheme.typography.labelSmall,
                            color = SolarTextMuted
                        )
                    } else {
                        Text(
                            text = preflight.summaryPt(),
                            style = MaterialTheme.typography.labelSmall,
                            color = when {
                                preflight.hasBlocker -> SolarDanger
                                preflight.warningCount > 0 -> SolarWarning
                                else -> SolarSuccess
                            }
                        )
                        HorizontalDivider(color = SolarBorder)
                        preflight.checks.forEach { check ->
                            Row(verticalAlignment = Alignment.Top) {
                                val color = when (check.severity) {
                                    PreflightSeverity.OK -> SolarSuccess
                                    PreflightSeverity.WARNING -> SolarWarning
                                    PreflightSeverity.BLOCKER -> SolarDanger
                                }
                                val symbol = when (check.severity) {
                                    PreflightSeverity.OK -> "OK"
                                    PreflightSeverity.WARNING -> "!"
                                    PreflightSeverity.BLOCKER -> "X"
                                }
                                Text(
                                    text = "[$symbol]",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = color
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Column {
                                    Text(
                                        text = check.titlePt,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = SolarTextPrimary
                                    )
                                    Text(
                                        text = check.detailPt,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SolarTextSecondary
                                    )
                                    check.fixActionPt?.let { fix ->
                                        Text(
                                            text = "→ $fix",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = SolarAmber
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Runtime Java
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = SolarSurface),
                border = BorderStroke(1.dp, SolarBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Runtime Java ARM64",
                        style = MaterialTheme.typography.titleMedium,
                        color = SolarGold
                    )
                    Text(
                        text = "Para Minecraft ${instance?.minecraftVersion ?: "1.21.11"} o Solar " +
                            "Client usa ${expectedJava.displayLabel}, baixado do projeto oficial " +
                            "AngelAuraMC OpenJDK com verificação SHA-256.",
                        style = MaterialTheme.typography.labelSmall,
                        color = SolarTextSecondary
                    )
                    state.runtimeStatusMessagePt?.let { status ->
                        Text(
                            text = status,
                            style = MaterialTheme.typography.labelSmall,
                            color = SolarAmber
                        )
                    }
                    OutlinedButton(
                        onClick = onInstallJavaRuntime,
                        border = BorderStroke(1.dp, SolarAmber),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(
                            imageVector = Icons.Default.CloudDownload,
                            contentDescription = null,
                            tint = SolarGold,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Baixar/Verificar ${expectedJava.displayLabel}",
                            color = SolarGold
                        )
                    }
                }
            }
        }

        // Estado do motor (honesto)
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = SolarSurfaceLow),
                border = BorderStroke(1.dp, SolarWarning.copy(alpha = 0.45f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = null,
                            tint = SolarWarning,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Estado do motor de jogo",
                            style = MaterialTheme.typography.titleMedium,
                            color = SolarWarning
                        )
                    }
                    Text(
                        text = "Etapa 4A entregue: superfície OpenGL ES 3.2, escala de resolução, " +
                            "HUD de FPS/1% Low/RAM/temperatura, controles editáveis e runtime Java.",
                        style = MaterialTheme.typography.labelSmall,
                        color = SolarTextPrimary
                    )
                    Text(
                        text = "Etapa 4B (próxima): ponte JNI libpojavexec.so + LWJGL + MobileGlues " +
                            "desenhando o mundo do Minecraft nesta superfície.",
                        style = MaterialTheme.typography.labelSmall,
                        color = SolarTextSecondary
                    )
                    Text(
                        text = NativeRuntimeCatalog.readinessSummary(),
                        style = MaterialTheme.typography.labelSmall,
                        color = SolarTextMuted
                    )
                }
            }
        }

        // Log
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color(0xFF07080B)),
                border = BorderStroke(1.dp, SolarBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Text(
                        text = "Log do launcher (filtrado)",
                        style = MaterialTheme.typography.labelLarge,
                        color = SolarGold
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Box(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = state.diagnosticsLogPreview.ifBlank {
                                "Nenhuma linha ainda. Toque no ícone de atualizar acima."
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp
                            ),
                            color = SolarTextSecondary
                        )
                    }
                }
            }
        }
    }
}
