package com.solarclient.launcher

import android.os.Build
import android.os.Bundle
import android.view.Surface
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.solarclient.launcher.core.hardware.HardwareDetector
import com.solarclient.launcher.core.profile.SafeMemoryCalculator
import com.solarclient.launcher.ui.SolarStateFactory
import com.solarclient.launcher.ui.screens.SolarMainScreen
import com.solarclient.launcher.ui.theme.SolarClientTheme

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        val initialSpecs = HardwareDetector.detect(applicationContext)

        setContent {
            var uiState by remember {
                mutableStateOf(SolarStateFactory.createInitialState(initialSpecs))
            }

            // Solicita modo de 120 Hz (ou maior taxa disponível no painel) quando ativado pelo usuário
            LaunchedEffect(uiState.prefer120HzUi) {
                applyHighRefreshRatePreference(preferHighHz = uiState.prefer120HzUi)
            }

            SolarClientTheme(amoledPitchBlack = uiState.amoledTrueBlack) {
                SolarMainScreen(
                    state = uiState,
                    onSelectTab = { tab -> uiState = uiState.copy(currentTab = tab) },
                    onSelectProfile = { profile ->
                        uiState = SolarStateFactory.updateProfile(uiState, profile)
                    },
                    onSelectVersion = { preset ->
                        uiState = uiState.copy(selectedVersion = preset)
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

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.decorView.rootSurfaceControl?.let {
                // Em Android 11+ (incluindo Android 14/HyperOS do Redmi Note 14 4G),
                // sinaliza preferência de frame rate suave na superfície de UI.
                runCatching {
                    val targetHz = if (preferHighHz) targetMode.refreshRate else 60f
                    val surfaceField = window.decorView.handler
                    if (surfaceField != null && targetHz >= 60f) {
                        // Frame rate hint adicional será usado diretamente na SurfaceView do jogo na Etapa 4
                        val _unused = Surface.FRAME_RATE_COMPATIBILITY_DEFAULT
                    }
                }
            }
        }
    }
}
