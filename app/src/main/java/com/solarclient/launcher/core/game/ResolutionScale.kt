package com.solarclient.launcher.core.game

import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Escala de resolução do jogo (65 % / 75 % / 100 %).
 *
 * Por que isso é o ajuste mais importante em GPU fraca (Adreno 610 / Mali-G57 MC2):
 * o custo de *fill rate* cresce com o número de pixels. Em 65 % da resolução,
 * renderizamos ~42 % dos pixels (0,65² ≈ 0,4225) e o compositor do Android faz o
 * upscale — o mundo fica levemente mais suave, mas o FPS sobe de forma quase
 * proporcional quando o gargalo é a GPU.
 *
 * O cálculo é feito aqui (Kotlin puro) para ser **testável** e para nunca gerar
 * dimensões ímpares/zero, que quebram o EGL.
 */
data class ScaledViewport(
    val widthPx: Int,
    val heightPx: Int,
    val scalePercent: Int,
    val renderScale: Float
) {
    val totalPixels: Long
        get() = widthPx.toLong() * heightPx.toLong()

    /** Fração de pixels em relação à resolução nativa (1.0 = 100 %). */
    fun pixelFractionOf(nativeWidth: Int, nativeHeight: Int): Float {
        val nativePixels = max(1L, nativeWidth.toLong() * nativeHeight.toLong())
        return totalPixels.toFloat() / nativePixels.toFloat()
    }
}

object ResolutionScaler {

    /** Limite inferior de segurança: abaixo disso a UI do Minecraft fica ilegível. */
    const val MIN_DIMENSION_PX = 320

    /**
     * Calcula o viewport renderizado a partir da resolução nativa e da escala.
     * [scalePercent] é forçado ao intervalo 40–100.
     */
    fun compute(
        nativeWidthPx: Int,
        nativeHeightPx: Int,
        scalePercent: Int
    ): ScaledViewport {
        val safeScale = scalePercent.coerceIn(40, 100)
        val factor = safeScale / 100f
        val width = max(MIN_DIMENSION_PX, (nativeWidthPx * factor).roundToInt())
        val height = max(MIN_DIMENSION_PX, (nativeHeightPx * factor).roundToInt())
        // Dimensões pares evitam artefatos em drivers que exigem múltiplos de 2.
        val evenWidth = if (width % 2 == 0) width else width + 1
        val evenHeight = if (height % 2 == 0) height else height + 1
        return ScaledViewport(
            widthPx = evenWidth,
            heightPx = evenHeight,
            scalePercent = safeScale,
            renderScale = factor
        )
    }

    /**
     * Escolhe a escala adequada a uma taxa de quadros alvo e ao refresh da tela.
     * Ex.: tela de 120 Hz com alvo de 120 FPS → 65 %; alvo 60 FPS → 75 %.
     */
    fun recommendedScaleFor(profileScalePercent: Int, displayRefreshHz: Int): Int {
        return when {
            displayRefreshHz >= 120 && profileScalePercent < 75 -> 65
            displayRefreshHz >= 120 -> profileScalePercent.coerceIn(65, 100)
            else -> profileScalePercent.coerceIn(65, 100)
        }
    }
}
