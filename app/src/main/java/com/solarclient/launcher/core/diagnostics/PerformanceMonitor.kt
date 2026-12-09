package com.solarclient.launcher.core.diagnostics

import kotlin.math.max
import kotlin.math.min

/**
 * Estatísticas de frame derivadas de timestamps reais.
 *
 * `fps` é a média da janela; **`onePercentLow`** é a média do 1 % pior dos frame times —
 * o número que denuncia engasgo. Um jogo pode ter 60 FPS de média e 18 FPS de 1 % Low,
 * e é essa diferença que o jogador sente como "travando".
 */
data class FrameStats(
    val sampleCount: Int,
    val fps: Float,
    val onePercentLowFps: Float,
    val worstFrameMillis: Float,
    val averageFrameMillis: Float,
    val jankPercent: Float,
    val windowSeconds: Float
) {
    companion object {
        val EMPTY = FrameStats(0, 0f, 0f, 0f, 0f, 0f, 0f)
    }
}

/**
 * Monitor de desempenho **real** (FPS, 1 % Low, engasgo) — zero valor inventado.
 *
 * Uso:
 *  - Na superfície do jogo, `recordFrame(timestampNanos)` a cada `eglSwapBuffers`.
 *  - Na Etapa 4B, o mesmo método é chamado pelo hook de swap (o jogo alimenta o HUD).
 *  - A UI lê `snapshot()` a cada ~500 ms.
 *
 * O buffer é circular e sem alocação por frame (importante: alocar em cada frame gera
 * GC e piora justamente o 1 % Low que estamos medindo).
 */
class PerformanceMonitor(
    private val capacity: Int = 600
) {
    private val frameTimesNanos = LongArray(capacity)
    private var writeIndex = 0
    private var filled = 0
    private var lastFrameNanos = 0L

    /** Limiar de "engasgo": acima disso o frame é considerado travado na UI. */
    var jankThresholdMillis: Float = 33.4f

    val sampleCount: Int
        get() = filled

    fun reset() {
        writeIndex = 0
        filled = 0
        lastFrameNanos = 0L
    }

    /**
     * Registra um frame. Se [timestampNanos] for 0, usa `System.nanoTime()`.
     * O primeiro frame apenas inicializa a referência (não gera delta).
     */
    @Synchronized
    fun recordFrame(timestampNanos: Long = 0L) {
        val now = if (timestampNanos > 0L) timestampNanos else System.nanoTime()
        if (lastFrameNanos == 0L) {
            lastFrameNanos = now
            return
        }
        val delta = now - lastFrameNanos
        lastFrameNanos = now
        if (delta <= 0L) return

        frameTimesNanos[writeIndex] = delta
        writeIndex = (writeIndex + 1) % capacity
        if (filled < capacity) filled++
    }

    @Synchronized
    fun snapshot(): FrameStats {
        if (filled == 0) return FrameStats.EMPTY

        // Copia apenas os válidos (sem ordenar o buffer original).
        val deltas = LongArray(filled)
        var total = 0L
        for (i in 0 until filled) {
            val v = frameTimesNanos[i]
            deltas[i] = v
            total += v
        }
        deltas.sort()

        val averageNanos = total.toDouble() / filled
        val windowSeconds = total / 1_000_000_000.0
        val fps = if (averageNanos > 0) (1_000_000_000.0 / averageNanos).toFloat() else 0f

        // 1 % Low: média dos frame times do 1 % pior (os maiores), convertida em FPS.
        val worstCount = max(1, (filled * 0.01).toInt())
        var worstSum = 0L
        for (i in (filled - worstCount) until filled) worstSum += deltas[i]
        val worstAverageNanos = worstSum.toDouble() / worstCount
        val onePercentLow = if (worstAverageNanos > 0) {
            (1_000_000_000.0 / worstAverageNanos).toFloat()
        } else {
            0f
        }

        val jank = deltas.count { it / 1_000_000.0 > jankThresholdMillis }
        val jankPercent = (jank * 100f) / filled

        return FrameStats(
            sampleCount = filled,
            fps = fps,
            onePercentLowFps = min(onePercentLow, fps),
            worstFrameMillis = (deltas[filled - 1] / 1_000_000.0).toFloat(),
            averageFrameMillis = (averageNanos / 1_000_000.0).toFloat(),
            jankPercent = jankPercent,
            windowSeconds = windowSeconds.toFloat()
        )
    }
}

/** Leitura instantânea de memória do processo do jogo/app. */
data class MemorySnapshot(
    val javaHeapUsedMb: Int,
    val javaHeapMaxMb: Int,
    val nativeHeapMb: Int,
    val deviceAvailableMb: Int,
    val deviceTotalMb: Int
) {
    val javaHeapPercent: Float
        get() = if (javaHeapMaxMb <= 0) 0f else (javaHeapUsedMb.toFloat() / javaHeapMaxMb) * 100f
}

/** Leitura de temperatura, com honestidade quando o Android não expõe o sensor. */
data class ThermalSnapshot(
    val batteryTemperatureC: Float?,
    val thermalZoneMaxC: Float?,
    val thermalStatusLabel: String,
    val throttlingSeverityPercent: Int
) {
    /** Melhor estimativa disponível; `null` se nada foi exposto pelo sistema. */
    val displayTemperatureC: Float?
        get() = when {
            thermalZoneMaxC != null && batteryTemperatureC != null ->
                max(thermalZoneMaxC, batteryTemperatureC)
            thermalZoneMaxC != null -> thermalZoneMaxC
            else -> batteryTemperatureC
        }

    val isUnavailable: Boolean
        get() = displayTemperatureC == null

    companion object {
        val UNAVAILABLE = ThermalSnapshot(
            batteryTemperatureC = null,
            thermalZoneMaxC = null,
            thermalStatusLabel = "Não informado pelo Android",
            throttlingSeverityPercent = 0
        )
    }
}

/**
 * Fonte de dados que precisam do Android (ActivityManager/BatteryManager/sysfs).
 * A lógica de cálculo fica em Kotlin puro para poder ser testada no CI.
 */
interface PerformanceDataSource {
    fun readMemory(): MemorySnapshot
    fun readThermal(): ThermalSnapshot
}

/** Traduz o status térmico numérico do Android (`PowerManager.THERMAL_STATUS_*`) em texto. */
object ThermalStatusTranslator {

    fun labelFor(status: Int): String = when (status) {
        0 -> "Normal (sem limitação)"
        1 -> "Leve (começando a esquentar)"
        2 -> "Moderado (desempenho reduzido)"
        3 -> "Severo (jogo pode cair de FPS)"
        4 -> "Crítico (sistema limitando ao máximo)"
        5 -> "Apagamento iminente (resfriando)"
        6 -> "Desligamento por temperatura"
        else -> "Não informado pelo Android"
    }

    fun severityPercentFor(status: Int): Int = when (status) {
        0 -> 0
        1 -> 20
        2 -> 45
        3 -> 70
        4 -> 90
        5 -> 97
        6 -> 100
        else -> 0
    }
}
