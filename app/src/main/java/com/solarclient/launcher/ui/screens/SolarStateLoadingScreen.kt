package com.solarclient.launcher.ui.screens

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.WbSunny
import com.solarclient.launcher.ui.theme.SolarAmber
import com.solarclient.launcher.ui.theme.SolarFlare
import com.solarclient.launcher.ui.theme.SolarGold
import com.solarclient.launcher.ui.theme.SolarOrange
import com.solarclient.launcher.ui.theme.SolarTextMuted
import com.solarclient.launcher.ui.theme.SolarTextPrimary
import com.solarclient.launcher.ui.theme.SolarTextSecondary

/**
 * Tela de carregamento exibida **imediatamente** na abertura.
 *
 * Antes (Etapa 3), o `onCreate` travava a Main thread lendo hardware, Keystore e disco,
 * então o usuário via uma tela preta. Agora o tema (preto AMOLED) e o logo Solar aparecem
 * no primeiro frame e o trabalho pesado acontece em `Dispatchers.IO`.
 */
@Composable
fun SolarStateLoadingScreen(
    errorMessagePt: String?,
    onRetry: () -> Unit
) {
    val transition = rememberInfiniteTransition(label = "solar_pulse")
    val pulse by transition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1_400),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF050507)),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(32.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(84.dp)
                    .scale(pulse)
                    .background(
                        brush = Brush.linearGradient(
                            listOf(SolarGold, SolarOrange, SolarFlare)
                        ),
                        shape = CircleShape
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.WbSunny,
                    contentDescription = "Solar Client",
                    tint = Color(0xFF140B00),
                    modifier = Modifier.size(46.dp)
                )
            }

            Spacer(modifier = Modifier.height(22.dp))
            Text(
                text = "SOLAR CLIENT",
                style = MaterialTheme.typography.headlineLarge,
                color = SolarTextPrimary
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Minecraft: Java Edition • Android",
                style = MaterialTheme.typography.labelLarge,
                color = SolarGold
            )

            Spacer(modifier = Modifier.height(28.dp))

            if (errorMessagePt == null) {
                CircularProgressIndicator(
                    color = SolarAmber,
                    trackColor = Color(0xFF1A1C24),
                    modifier = Modifier.size(34.dp)
                )
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "Detectando hardware e preparando suas instâncias…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = SolarTextSecondary,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Isso roda fora da thread da interface para o app abrir rápido.",
                    style = MaterialTheme.typography.labelSmall,
                    color = SolarTextMuted,
                    textAlign = TextAlign.Center
                )
            } else {
                Text(
                    text = errorMessagePt,
                    style = MaterialTheme.typography.bodyMedium,
                    color = SolarFlare,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(18.dp))
                Button(
                    onClick = onRetry,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = SolarAmber,
                        contentColor = Color(0xFF1A1000)
                    )
                ) {
                    Text("Tentar novamente")
                }
            }
        }
    }
}
