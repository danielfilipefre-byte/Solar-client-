package com.solarclient.launcher.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.WbSunny
import com.solarclient.launcher.ui.theme.SolarAmber
import com.solarclient.launcher.ui.theme.SolarBorder
import com.solarclient.launcher.ui.theme.SolarDanger
import com.solarclient.launcher.ui.theme.SolarFlare
import com.solarclient.launcher.ui.theme.SolarGold
import com.solarclient.launcher.ui.theme.SolarOrange
import com.solarclient.launcher.ui.theme.SolarSurface
import com.solarclient.launcher.ui.theme.SolarSurfaceHigh
import com.solarclient.launcher.ui.theme.SolarSurfaceLow
import com.solarclient.launcher.ui.theme.SolarTextMuted
import com.solarclient.launcher.ui.theme.SolarTextPrimary
import com.solarclient.launcher.ui.theme.SolarTextSecondary

/**
 * Overlay do jogo (Compose) desenhado **por cima** da `SurfaceView`.
 *
 * Prioridade absoluta: não roubar toque da superfície. Quando recolhido, só existe um
 * botão redondo no canto; o resto da tela passa o toque direto para os controles/ jogo.
 */
@Composable
fun SolarGameOverlay(
    instanceName: String,
    minecraftVersion: String,
    selfTestMode: Boolean,
    expanded: Boolean,
    rendererLabel: String,
    onExpandToggle: (Boolean) -> Unit,
    onToggleHud: () -> Unit,
    onToggleLayoutEditor: () -> Unit,
    onToggleGyroscope: (Boolean) -> Unit,
    onChangeScale: (Int) -> Unit,
    onExit: () -> Unit
) {
    var hudEnabled by remember { mutableStateOf(true) }
    var gyroEnabled by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var scale by remember { mutableStateOf(75) }

    Box(modifier = Modifier.fillMaxSize()) {
        // Botão flutuante discreto (sempre disponível)
        if (!expanded) {
            Box(
                modifier = Modifier
                    .padding(16.dp)
                    .size(46.dp)
                    .background(
                        color = SolarSurface.copy(alpha = 0.72f),
                        shape = CircleShape
                    )
                    .clickable { onExpandToggle(true) },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Settings,
                    contentDescription = "Painel do Solar Client",
                    tint = SolarGold
                )
            }
        }

        AnimatedVisibility(visible = expanded) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0xCC050507))
            ) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = SolarSurface),
                    border = BorderStroke(1.dp, SolarAmber.copy(alpha = 0.6f)),
                    shape = RoundedCornerShape(20.dp),
                    modifier = Modifier
                        .align(Alignment.Center)
                        .padding(20.dp)
                        .fillMaxWidth(0.92f)
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(34.dp)
                                    .background(
                                        color = SolarAmber.copy(alpha = 0.18f),
                                        shape = CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.WbSunny,
                                    contentDescription = null,
                                    tint = SolarGold,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = instanceName,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = SolarTextPrimary
                                )
                                Text(
                                    text = "Minecraft $minecraftVersion • $rendererLabel",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SolarGold
                                )
                            }
                            TextButton(onClick = { onExpandToggle(false) }) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Fechar painel",
                                    tint = SolarTextMuted
                                )
                            }
                        }

                        if (selfTestMode) {
                            Surface(
                                color = SolarSurfaceHigh,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = "Modo de teste da superfície: a GPU do aparelho está " +
                                        "desenhando e o HUD mede FPS/1% Low reais. O mundo do " +
                                        "Minecraft entra na Etapa 4B (motor JNI + JVM).",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = SolarTextSecondary,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }

                        Text(
                            text = "Escala de resolução",
                            style = MaterialTheme.typography.labelLarge,
                            color = SolarTextPrimary
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(65, 75, 100).forEach { option ->
                                FilterChip(
                                    selected = scale == option,
                                    onClick = {
                                        scale = option
                                        onChangeScale(option)
                                    },
                                    label = { Text("$option%") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = SolarAmber,
                                        selectedLabelColor = Color(0xFF1A1000),
                                        labelColor = SolarTextSecondary
                                    )
                                )
                            }
                        }
                        Text(
                            text = when (scale) {
                                65 -> "65%: mais FPS e menos aquecimento (recomendado para PvP)."
                                75 -> "75%: equilíbrio entre nitidez e FPS (recomendado)."
                                else -> "100%: imagem nativa, mais bonita e mais pesada."
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = SolarTextMuted
                        )

                        PreferenceRow(
                            title = "Mostrar HUD (FPS, 1% Low, RAM, temperatura)",
                            icon = Icons.Default.Visibility,
                            checked = hudEnabled,
                            onCheckedChange = {
                                hudEnabled = it
                                onToggleHud()
                            }
                        )

                        PreferenceRow(
                            title = "Editar posição dos botões",
                            icon = Icons.Default.Build,
                            checked = editing,
                            onCheckedChange = {
                                editing = it
                                onToggleLayoutEditor()
                            }
                        )

                        PreferenceRow(
                            title = "Giroscópio para mirar",
                            icon = Icons.Default.Settings,
                            checked = gyroEnabled,
                            onCheckedChange = {
                                gyroEnabled = it
                                onToggleGyroscope(it)
                            }
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onExpandToggle(false) },
                                border = BorderStroke(1.dp, SolarBorder),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(46.dp)
                            ) {
                                Text("Continuar jogando", color = SolarGold)
                            }
                            OutlinedButton(
                                onClick = onExit,
                                border = BorderStroke(1.dp, SolarDanger.copy(alpha = 0.7f)),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(46.dp)
                            ) {
                                Text("Sair do jogo", color = SolarDanger)
                            }
                        }

                        Text(
                            text = "Solar Client • GPL-3.0-or-later • UI 120 Hz em preto AMOLED",
                            style = MaterialTheme.typography.labelSmall,
                            color = SolarTextMuted
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PreferenceRow(
    title: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = SolarOrange,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.bodySmall,
                color = SolarTextSecondary
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
