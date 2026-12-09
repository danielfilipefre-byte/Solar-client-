package com.solarclient.launcher.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.solarclient.launcher.core.modules.ModuleToggleState
import com.solarclient.launcher.core.modules.SolarModule
import com.solarclient.launcher.core.modules.SolarModuleCatalog
import com.solarclient.launcher.core.modules.SolarModuleCategory
import com.solarclient.launcher.ui.theme.SolarAmber
import com.solarclient.launcher.ui.theme.SolarBorder
import com.solarclient.launcher.ui.theme.SolarGold
import com.solarclient.launcher.ui.theme.SolarSuccess
import com.solarclient.launcher.ui.theme.SolarSurface
import com.solarclient.launcher.ui.theme.SolarSurfaceHigh
import com.solarclient.launcher.ui.theme.SolarTextMuted
import com.solarclient.launcher.ui.theme.SolarTextPrimary
import com.solarclient.launcher.ui.theme.SolarTextSecondary

@Composable
fun ModulesTabContent(
    moduleState: ModuleToggleState,
    onToggleModule: (String) -> Unit
) {
    val grouped = SolarModuleCatalog.all.groupBy { it.category }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Text(
                text = "Módulos Solar (estilo Lunar)",
                style = MaterialTheme.typography.headlineMedium,
                color = SolarTextPrimary
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "HUD e otimizações legítimas. Sem cheats/macros de combate — seguro para servidores.",
                style = MaterialTheme.typography.bodyMedium,
                color = SolarTextSecondary
            )
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = SolarSurface),
                border = BorderStroke(1.dp, SolarAmber.copy(alpha = 0.45f)),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Bolt,
                        contentDescription = null,
                        tint = SolarGold,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Otimização ativa por padrão",
                            style = MaterialTheme.typography.titleSmall,
                            color = SolarTextPrimary,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Sodium + Lithium + FerriteCore + ImmediatelyFast + EntityCulling no Boost Pack. " +
                                "Os módulos abaixo controlam o HUD/qualidade de vida no jogo (aplicados na Etapa 4).",
                            style = MaterialTheme.typography.bodySmall,
                            color = SolarTextSecondary
                        )
                    }
                }
            }
        }

        listOf(SolarModuleCategory.HUD, SolarModuleCategory.DESEMPENHO, SolarModuleCategory.JOGABILIDADE).forEach { category ->
            val modules = grouped[category].orEmpty()
            if (modules.isNotEmpty()) {
                item {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = category.labelPt,
                        style = MaterialTheme.typography.titleMedium,
                        color = SolarGold,
                        fontWeight = FontWeight.Bold
                    )
                }
                items(modules, key = { it.id }) { module ->
                    ModuleRow(
                        module = module,
                        enabled = moduleState.isEnabled(module.id),
                        onToggle = { onToggleModule(module.id) }
                    )
                }
            }
        }

        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = SolarSurfaceHigh),
                border = BorderStroke(1.dp, SolarBorder),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = SolarSuccess,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Todos os módulos listados são permitidos em servidores (sem vantagem injusta).",
                        style = MaterialTheme.typography.bodySmall,
                        color = SolarTextSecondary
                    )
                }
            }
        }
    }
}

@Composable
private fun ModuleRow(
    module: SolarModule,
    enabled: Boolean,
    onToggle: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (enabled) SolarSurface else SolarSurfaceHigh
        ),
        border = BorderStroke(1.dp, if (enabled) SolarAmber.copy(alpha = 0.35f) else SolarBorder),
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (module.category == SolarModuleCategory.DESEMPENHO) Icons.Default.Speed else Icons.Default.Tune,
                contentDescription = null,
                tint = if (enabled) SolarAmber else SolarTextMuted,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = module.name,
                    style = MaterialTheme.typography.titleSmall,
                    color = SolarTextPrimary,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = module.descriptionPt,
                    style = MaterialTheme.typography.bodySmall,
                    color = SolarTextSecondary
                )
            }
            Switch(
                checked = enabled,
                onCheckedChange = { onToggle() },
                colors = SwitchDefaults.colors(
                    checkedThumbColor = Color(0xFF1A1000),
                    checkedTrackColor = SolarAmber,
                    uncheckedThumbColor = SolarTextMuted,
                    uncheckedTrackColor = SolarSurface
                )
            )
        }
    }
}
