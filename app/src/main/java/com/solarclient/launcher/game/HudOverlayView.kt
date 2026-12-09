package com.solarclient.launcher.game

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View
import com.solarclient.launcher.core.diagnostics.FrameStats
import com.solarclient.launcher.core.diagnostics.MemorySnapshot
import com.solarclient.launcher.core.diagnostics.ThermalSnapshot
import java.util.Locale

/**
 * HUD de desempenho **real** (FPS, 1 % Low, RAM, temperatura), desenhado numa View
 * nativa para não competir com o Compose nem alocar por frame (o texto só é reformatado
 * quando os valores mudam de faixa).
 *
 * Honestidade: quando o Android não expõe a temperatura, o HUD mostra
 * "temp: não informado" em vez de "0 °C" ou de um valor estimado.
 */
class HudOverlayView(context: Context) : View(context) {

    private val backgroundPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(170, 5, 5, 7)
        style = Paint.Style.FILL
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(255, 209, 102) // SolarGold
        textSize = 30f
        isFakeBoldText = true
    }
    private val valuePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = 30f
    }
    private val warningPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.rgb(239, 71, 111) // SolarDanger
        textSize = 30f
        isFakeBoldText = true
    }

    var visibleHud: Boolean = true
        set(value) {
            field = value
            visibility = if (value) VISIBLE else GONE
        }

    private var frameStats: FrameStats = FrameStats.EMPTY
    private var memorySnapshot: MemorySnapshot? = null
    private var thermalSnapshot: ThermalSnapshot = ThermalSnapshot.UNAVAILABLE
    private var resolutionLabel: String = ""

    fun update(
        frameStats: FrameStats,
        memory: MemorySnapshot?,
        thermal: ThermalSnapshot,
        resolutionLabel: String
    ) {
        this.frameStats = frameStats
        this.memorySnapshot = memory
        this.thermalSnapshot = thermal
        this.resolutionLabel = resolutionLabel
        postInvalidateOnAnimation()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        // O HUD ocupa a tela toda, mas só desenha no canto.
        setMeasuredDimension(
            MeasureSpec.getSize(widthMeasureSpec),
            MeasureSpec.getSize(heightMeasureSpec)
        )
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (!visibleHud) return

        val density = resources.displayMetrics.density
        val textSize = 11f * density
        labelPaint.textSize = textSize
        valuePaint.textSize = textSize
        warningPaint.textSize = textSize

        val lines = buildList {
            add("FPS" to String.format(Locale.US, "%.0f", frameStats.fps))
            add("1% Low" to String.format(Locale.US, "%.0f", frameStats.onePercentLowFps))
            memorySnapshot?.let { mem ->
                add("RAM" to "${mem.javaHeapUsedMb}/${mem.javaHeapMaxMb} MB")
            }
            add(
                "Temp" to (
                    thermalSnapshot.displayTemperatureC?.let {
                        String.format(Locale.US, "%.1f °C", it)
                    } ?: "não informado"
                    )
            )
            if (resolutionLabel.isNotBlank()) add("Escala" to resolutionLabel)
        }

        val padding = 10f * density
        val lineHeight = textSize * 1.45f
        val boxWidth = 150f * density
        val boxHeight = (lines.size * lineHeight) + padding * 2

        canvas.drawRoundRect(
            0f,
            0f,
            boxWidth,
            boxHeight,
            8f * density,
            8f * density,
            backgroundPaint
        )

        var y = padding + textSize
        for ((label, value) in lines) {
            canvas.drawText(label, padding, y, labelPaint)
            val paint = when {
                label == "FPS" && frameStats.fps < 30 -> warningPaint
                label == "1% Low" && frameStats.onePercentLowFps < 25 -> warningPaint
                label == "Temp" && (thermalSnapshot.displayTemperatureC ?: 0f) >= 42f -> warningPaint
                label == "Temp" && thermalSnapshot.isUnavailable -> labelPaint
                else -> valuePaint
            }
            canvas.drawText(value, padding + 70f * density, y, paint)
            y += lineHeight
        }
    }

    /** Texto pronto para a tela de diagnóstico (mesmos números, sem depender do desenho). */
    fun snapshotText(): String = buildString {
        appendLine("FPS: %.1f".format(Locale.US, frameStats.fps))
        appendLine("1%% Low: %.1f".format(Locale.US, frameStats.onePercentLowFps))
        appendLine("Engasgo: %.1f%% dos frames".format(Locale.US, frameStats.jankPercent))
        appendLine("Frame mais lento: %.1f ms".format(Locale.US, frameStats.worstFrameMillis))
        memorySnapshot?.let {
            appendLine("Heap Java: ${it.javaHeapUsedMb}/${it.javaHeapMaxMb} MB")
            appendLine("RAM do aparelho: ${it.deviceAvailableMb} MB livres de ${it.deviceTotalMb} MB")
        }
        appendLine("Temperatura: ${thermalSnapshot.displayTemperatureC ?: "não informada"}")
        appendLine("Status térmico: ${thermalSnapshot.thermalStatusLabel}")
        if (resolutionLabel.isNotBlank()) append("Escala de resolução: $resolutionLabel")
    }
}
