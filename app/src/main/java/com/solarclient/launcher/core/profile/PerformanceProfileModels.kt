package com.solarclient.launcher.core.profile

import kotlin.math.roundToInt

/**
 * Os três perfis oficiais de otimização do Solar Client.
 */
enum class SolarPerformanceProfile(
    val id: String,
    val titlePt: String,
    val badgePt: String,
    val summaryPt: String,
    val resolutionScalePercent: Int,
    val renderDistanceChunks: Int,
    val simulationDistanceChunks: Int,
    val targetFpsCap: Int,
    val maxGcPauseMillis: Int,
    val particlesSettingPt: String,
    val graphicsPresetPt: String
) {
    MAX_PERFORMANCE(
        id = "max_performance",
        titlePt = "Desempenho Máximo",
        badgePt = "FOCO EM FPS & PVP",
        summaryPt = "Máximo FPS e resposta de toque, menor aquecimento e consumo reduzido de GPU na Adreno 610.",
        resolutionScalePercent = 65,
        renderDistanceChunks = 6,
        simulationDistanceChunks = 5,
        targetFpsCap = 120,
        maxGcPauseMillis = 25,
        particlesSettingPt = "Mínimas",
        graphicsPresetPt = "Rápido (Fast) + Sem sombras de entidades"
    ),
    BALANCED(
        id = "balanced",
        titlePt = "Equilibrado",
        badgePt = "RECOMENDADO SOLAR",
        summaryPt = "Equilíbrio ideal para o Redmi Note 14 4G (8 GB): imagem nítida em 75%, 60 FPS constantes e controle térmico.",
        resolutionScalePercent = 75,
        renderDistanceChunks = 8,
        simulationDistanceChunks = 6,
        targetFpsCap = 60,
        maxGcPauseMillis = 30,
        particlesSettingPt = "Reduzidas",
        graphicsPresetPt = "Rápido + Iluminação suave equilibrada"
    ),
    QUALITY(
        id = "quality",
        titlePt = "Qualidade",
        badgePt = "VISUAL NATIVO FHD+",
        summaryPt = "Resolução 100% nativa (2400x1080) e maior distância de visão para construção, capturas de tela e exploração.",
        resolutionScalePercent = 100,
        renderDistanceChunks = 12,
        simulationDistanceChunks = 8,
        targetFpsCap = 60,
        maxGcPauseMillis = 35,
        particlesSettingPt = "Todas",
        graphicsPresetPt = "Bonito (Fancy) + Nuvens e folhas detalhadas"
    )
}

data class MemoryBudgetResult(
    val totalDeviceRamMb: Int,
    val availableDeviceRamMb: Int,
    val recommendedHeapMb: Int,
    val minSafeHeapMb: Int,
    val maxSafeHeapMb: Int,
    val estimatedNativeAndGlOverheadMb: Int,
    val estimatedAndroidOsReserveMb: Int,
    val jvmFlagsPreview: List<String>,
    val explanationPt: String
)

/**
 * Calculadora pura e testável de orçamento de memória segura para Android.
 *
 * Por que isso é crítico?
 * No Android, o processo do Minecraft consome:
 *   Heap Java (-Xmx) + Metaspace/CodeCache + Buffers nativos LWJGL + Texturas/Shaders OpenGL ES.
 * Se alocarmos quase toda a RAM apenas no -Xmx, o Low Memory Killer (LMK) do Android/HyperOS
 * encerra o jogo abruptamente sem gerar crash report Java.
 */
object SafeMemoryCalculator {

    fun calculate(
        totalRamMb: Int,
        availableRamMb: Int,
        profile: SolarPerformanceProfile,
        isLowRamDevice: Boolean = false
    ): MemoryBudgetResult {
        val sanitizedTotal = totalRamMb.coerceAtLeast(2048)

        // Reserva estimada para o Android / HyperOS respirar sem acionar o LMK
        val osReserveMb = when {
            sanitizedTotal <= 4200 -> 1700
            sanitizedTotal <= 6600 -> 2400 // Aparelhos de 6 GB
            sanitizedTotal <= 8800 -> 2900 // Aparelhos de 8 GB (ex.: Redmi Note 14 4G 8GB)
            else -> 3400
        }

        // Memória fora da Heap Java (driver OpenGL ES / MobileGlues / LWJGL / OpenAL / Metaspace)
        val nativeOverheadMb = when (profile) {
            SolarPerformanceProfile.MAX_PERFORMANCE -> 800
            SolarPerformanceProfile.BALANCED -> 950
            SolarPerformanceProfile.QUALITY -> 1150
        }

        // Teto seguro físico para a Heap Java sem sufocar o sistema
        val rawSafeCeiling = sanitizedTotal - osReserveMb - nativeOverheadMb
        val maxSafeHeapMb = alignTo64Mb(
            rawSafeCeiling.coerceIn(
                minimumValue = 1024,
                maximumValue = if (isLowRamDevice) 1792 else 4608
            )
        )

        val minSafeHeapMb = when {
            sanitizedTotal <= 4200 -> 1024
            sanitizedTotal <= 6600 -> 1408
            else -> 1664
        }.coerceAtMost(maxSafeHeapMb)

        // Alvo base calibrado por faixa de RAM (com foco explícito em 6 GB e 8 GB)
        val baseTargetMb = when {
            // Faixa 4 GB
            sanitizedTotal <= 4500 -> when (profile) {
                SolarPerformanceProfile.MAX_PERFORMANCE -> 1152
                SolarPerformanceProfile.BALANCED -> 1280
                SolarPerformanceProfile.QUALITY -> 1408
            }
            // Faixa 6 GB (ex.: ~5400-6300 MB visíveis ao kernel)
            sanitizedTotal <= 6600 -> when (profile) {
                SolarPerformanceProfile.MAX_PERFORMANCE -> 1856
                SolarPerformanceProfile.BALANCED -> 2048
                SolarPerformanceProfile.QUALITY -> 2304
            }
            // Faixa 8 GB (ex.: Redmi Note 14 4G 8GB -> ~7200-8192 MB visíveis ao kernel)
            sanitizedTotal <= 8800 -> when (profile) {
                SolarPerformanceProfile.MAX_PERFORMANCE -> 2432
                SolarPerformanceProfile.BALANCED -> 2816
                SolarPerformanceProfile.QUALITY -> 3264
            }
            // Faixa 12 GB+
            else -> when (profile) {
                SolarPerformanceProfile.MAX_PERFORMANCE -> 3072
                SolarPerformanceProfile.BALANCED -> 3584
                SolarPerformanceProfile.QUALITY -> 4096
            }
        }

        // Se a RAM livre atual estiver muito apertada por apps em segundo plano, ajusta de forma prudente
        val dynamicAvailableCap = if (availableRamMb > 0) {
            alignTo64Mb((availableRamMb * 0.82).roundToInt().coerceAtLeast(minSafeHeapMb))
        } else {
            maxSafeHeapMb
        }

        val recommendedHeapMb = alignTo64Mb(
            baseTargetMb
                .coerceAtMost(maxSafeHeapMb)
                .coerceAtMost(maxOf(minSafeHeapMb, dynamicAvailableCap))
                .coerceAtLeast(minSafeHeapMb)
        )

        val jvmFlags = listOf(
            "-Xms${minOf(recommendedHeapMb, 1024)}M",
            "-Xmx${recommendedHeapMb}M",
            "-XX:+UnlockExperimentalVMOptions",
            "-XX:+UseG1GC",
            "-XX:MaxGCPauseMillis=${profile.maxGcPauseMillis}",
            "-XX:G1NewSizePercent=20",
            "-XX:G1ReservePercent=15",
            "-XX:G1HeapRegionSize=16M",
            "-XX:+DisableExplicitGC"
        )

        val explanation = buildString {
            append("De ${sanitizedTotal} MB totais do aparelho, reservamos ~${osReserveMb} MB para o Android/HyperOS ")
            append("e ~${nativeOverheadMb} MB para gráficos OpenGL ES/buffers nativos. ")
            append("Heap Java segura definida em ${recommendedHeapMb} MB (faixa segura: ${minSafeHeapMb}–${maxSafeHeapMb} MB) ")
            append("para evitar fechamentos súbitos e travadinhas de Garbage Collector.")
        }

        return MemoryBudgetResult(
            totalDeviceRamMb = sanitizedTotal,
            availableDeviceRamMb = availableRamMb,
            recommendedHeapMb = recommendedHeapMb,
            minSafeHeapMb = minSafeHeapMb,
            maxSafeHeapMb = maxSafeHeapMb,
            estimatedNativeAndGlOverheadMb = nativeOverheadMb,
            estimatedAndroidOsReserveMb = osReserveMb,
            jvmFlagsPreview = jvmFlags,
            explanationPt = explanation
        )
    }

    private fun alignTo64Mb(valueMb: Int): Int {
        return ((valueMb + 32) / 64) * 64
    }
}
