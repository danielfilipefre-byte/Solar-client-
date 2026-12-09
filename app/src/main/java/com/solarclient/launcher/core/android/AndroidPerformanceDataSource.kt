package com.solarclient.launcher.core.android

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.Debug
import android.os.PowerManager
import com.solarclient.launcher.core.diagnostics.MemorySnapshot
import com.solarclient.launcher.core.diagnostics.PerformanceDataSource
import com.solarclient.launcher.core.diagnostics.ThermalSnapshot
import com.solarclient.launcher.core.diagnostics.ThermalStatusTranslator
import java.io.File

/**
 * Implementação Android real do medidor de RAM e temperatura.
 *
 * Honestidade acima de tudo: o Android 10+ **esconde** grande parte das zonas térmicas
 * (`/sys/class/thermal/*` deixou de ser legível para apps comuns). Quando o dado não
 * existe, devolvemos `null` e a UI mostra "Não informado pelo Android" — nunca um
 * número inventado.
 *
 * Fontes usadas (todas públicas e sem permissão especial):
 *  - `ActivityManager.MemoryInfo` → RAM total/livre do aparelho.
 *  - `Debug.MemoryInfo` → heap Java + heap nativo do **nosso** processo.
 *  - `BatteryManager.EXTRA_TEMPERATURE` → temperatura da bateria (décimos de °C).
 *  - `PowerManager.currentThermalStatus` (API 29+) → severidade térmica do sistema.
 *  - `/sys/class/thermal/thermal_zone*/temp` → **quando** acessível (nem sempre é).
 */
class AndroidPerformanceDataSource(private val context: Context) : PerformanceDataSource {

    private val activityManager =
        context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
    private val powerManager =
        context.getSystemService(Context.POWER_SERVICE) as? PowerManager

    override fun readMemory(): MemorySnapshot {
        val memoryInfo = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(memoryInfo)

        val runtime = Runtime.getRuntime()
        val heapUsedMb = ((runtime.totalMemory() - runtime.freeMemory()) / MB).toInt()
        val heapMaxMb = (runtime.maxMemory() / MB).toInt()

        val nativeHeapMb = runCatching {
            val debugInfo = Debug.MemoryInfo()
            Debug.getMemoryInfo(debugInfo)
            (debugInfo.totalPss * 1024L / MB).toInt()
        }.getOrDefault(0)

        return MemorySnapshot(
            javaHeapUsedMb = heapUsedMb,
            javaHeapMaxMb = heapMaxMb,
            nativeHeapMb = nativeHeapMb,
            deviceAvailableMb = (memoryInfo.availMem / MB).toInt(),
            deviceTotalMb = (memoryInfo.totalMem / MB).toInt()
        )
    }

    override fun readThermal(): ThermalSnapshot {
        val batteryC = readBatteryTemperatureCelsius()
        val zoneMaxC = readMaxThermalZoneCelsius()
        val status = currentThermalStatus()
        if (batteryC == null && zoneMaxC == null && status == null) {
            return ThermalSnapshot.UNAVAILABLE
        }
        val statusValue = status ?: 0
        return ThermalSnapshot(
            batteryTemperatureC = batteryC,
            thermalZoneMaxC = zoneMaxC,
            thermalStatusLabel = ThermalStatusTranslator.labelFor(statusValue),
            throttlingSeverityPercent = ThermalStatusTranslator.severityPercentFor(statusValue)
        )
    }

    private fun readBatteryTemperatureCelsius(): Float? {
        // EXTRA_TEMPERATURE só existe no Intent sticky ACTION_BATTERY_CHANGED.
        val tenths = runCatching {
            val intent = context.registerReceiver(
                null,
                IntentFilter(Intent.ACTION_BATTERY_CHANGED)
            )
            intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
        }.getOrNull()
        if (tenths == null || tenths == Int.MIN_VALUE) return null
        val celsius = tenths / 10f
        // Sanidade: 0–90 °C é o intervalo plausível para uma bateria de celular.
        return celsius.takeIf { it in 0f..90f }
    }

    private fun readMaxThermalZoneCelsius(): Float? {
        val thermalDir = File("/sys/class/thermal")
        val zones = thermalDir.listFiles { file -> file.name.startsWith("thermal_zone") }
            ?: return null
        var maxCelsius: Float? = null
        for (zone in zones) {
            val raw = runCatching { File(zone, "temp").readText().trim().toLongOrNull() }
                .getOrNull() ?: continue
            // Alguns aparelhos entregam em milésimos, outros em décimos de grau.
            val celsius = when {
                raw > 100_000L -> raw / 1000f
                raw > 1_000L -> raw / 10f
                else -> raw.toFloat()
            }
            if (celsius !in 5f..120f) continue
            if (maxCelsius == null || celsius > maxCelsius) maxCelsius = celsius
        }
        return maxCelsius
    }

    @Suppress("DEPRECATION")
    private fun currentThermalStatus(): Int? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        return runCatching { powerManager?.currentThermalStatus }.getOrNull()
    }

    companion object {
        private const val MB = 1024L * 1024L
    }
}
