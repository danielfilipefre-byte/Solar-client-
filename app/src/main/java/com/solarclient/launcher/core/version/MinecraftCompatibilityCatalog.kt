package com.solarclient.launcher.core.version

/**
 * Catálogo estrutural de compatibilidade multi-versão do Solar Client.
 *
 * Prioridade máxima do projeto: Minecraft 1.21.11 (último release da família 1.21 antes do esquema 26.x),
 * mantendo suporte arquitetural a todas as gerações do Minecraft: Java Edition (de clássicas 1.8.9/1.12.2
 * até a geração atual 26.x) através de seleção automática do OpenJDK (8 / 17 / 21 / 25) e do renderizador.
 *
 * Nota de honestidade (Etapa 2): o download real do manifesto Mojang/Fabric entra na Etapa 3 e o
 * motor de execução nativo JNI/OpenJDK entra na Etapa 4.
 */
enum class RequiredJavaRuntime(val majorVersion: Int, val displayLabel: String) {
    JRE_8(8, "OpenJDK 8 (ARM64)"),
    JRE_17(17, "OpenJDK 17 LTS (ARM64)"),
    JRE_21(21, "OpenJDK 21 LTS (ARM64)"),
    JRE_25(25, "OpenJDK 25 (ARM64)")
}

enum class RecommendedMobileRenderer(val displayLabel: String, val reasonPt: String) {
    MOBILE_GLUES(
        displayLabel = "MobileGlues 2.0 (OpenGL 4.x -> GLES 3.2)",
        reasonPt = "Melhor desempenho com Sodium na Adreno 610 usando OpenGL ES 3.2 nativo."
    ),
    HOLY_GL4ES_OR_KRYPTON(
        displayLabel = "GL4ES / Krypton Wrapper (OpenGL 2.1 -> GLES)",
        reasonPt = "Máxima compatibilidade e leveza para versões clássicas (1.7.10, 1.8.9, 1.12.2)."
    )
}

data class MinecraftVersionPreset(
    val versionId: String,
    val familyLabel: String,
    val isPrimaryTarget: Boolean,
    val supportsFabricBoostPack: Boolean,
    val requiredJava: RequiredJavaRuntime,
    val recommendedRenderer: RecommendedMobileRenderer,
    val forceOpenGlBackendOption: Boolean,
    val notesPt: String
)

object MinecraftCompatibilityCatalog {

    const val PRIMARY_PRIORITY_VERSION = "1.21.11"

    val featuredVersions: List<MinecraftVersionPreset> = listOf(
        MinecraftVersionPreset(
            versionId = "1.21.11",
            familyLabel = "1.21.x (Prioridade Máxima)",
            isPrimaryTarget = true,
            supportsFabricBoostPack = true,
            requiredJava = RequiredJavaRuntime.JRE_21,
            recommendedRenderer = RecommendedMobileRenderer.MOBILE_GLUES,
            forceOpenGlBackendOption = false,
            notesPt = "Foco principal de otimização para o Redmi Note 14 4G (8 GB): Fabric + Sodium + Lithium + FerriteCore + ImmediatelyFast + EntityCulling."
        ),
        MinecraftVersionPreset(
            versionId = "26.3",
            familyLabel = "26.x (Geração Atual 2026)",
            isPrimaryTarget = false,
            supportsFabricBoostPack = true,
            requiredJava = RequiredJavaRuntime.JRE_25,
            recommendedRenderer = RecommendedMobileRenderer.MOBILE_GLUES,
            forceOpenGlBackendOption = true,
            notesPt = "Requer Java 25 e força preferredGraphicsBackend:opengl para evitar perda de FPS no Vulkan 1.1 da Adreno 610."
        ),
        MinecraftVersionPreset(
            versionId = "1.21.4",
            familyLabel = "1.21.x Estável",
            isPrimaryTarget = false,
            supportsFabricBoostPack = true,
            requiredJava = RequiredJavaRuntime.JRE_21,
            recommendedRenderer = RecommendedMobileRenderer.MOBILE_GLUES,
            forceOpenGlBackendOption = false,
            notesPt = "Totalmente compatível com o Solar Boost Pack e servidores modernos."
        ),
        MinecraftVersionPreset(
            versionId = "1.20.1",
            familyLabel = "1.20.x (Mods Clássicos Modernos)",
            isPrimaryTarget = false,
            supportsFabricBoostPack = true,
            requiredJava = RequiredJavaRuntime.JRE_17,
            recommendedRenderer = RecommendedMobileRenderer.MOBILE_GLUES,
            forceOpenGlBackendOption = false,
            notesPt = "Usa OpenJDK 17 LTS automaticamente para máxima compatibilidade de mods."
        ),
        MinecraftVersionPreset(
            versionId = "1.16.5",
            familyLabel = "1.16.x (Speedrun / Survival)",
            isPrimaryTarget = false,
            supportsFabricBoostPack = true,
            requiredJava = RequiredJavaRuntime.JRE_17,
            recommendedRenderer = RecommendedMobileRenderer.MOBILE_GLUES,
            forceOpenGlBackendOption = false,
            notesPt = "Roda leve com baixa exigência de RAM e alto FPS."
        ),
        MinecraftVersionPreset(
            versionId = "1.12.2",
            familyLabel = "1.12.x Legado",
            isPrimaryTarget = false,
            supportsFabricBoostPack = false,
            requiredJava = RequiredJavaRuntime.JRE_8,
            recommendedRenderer = RecommendedMobileRenderer.HOLY_GL4ES_OR_KRYPTON,
            forceOpenGlBackendOption = false,
            notesPt = "Seleciona automaticamente OpenJDK 8 + renderizador GL4ES/Krypton para OpenGL antigo."
        ),
        MinecraftVersionPreset(
            versionId = "1.8.9",
            familyLabel = "1.8.x (PvP Clássico)",
            isPrimaryTarget = false,
            supportsFabricBoostPack = false,
            requiredJava = RequiredJavaRuntime.JRE_8,
            recommendedRenderer = RecommendedMobileRenderer.HOLY_GL4ES_OR_KRYPTON,
            forceOpenGlBackendOption = false,
            notesPt = "Foco competitivo clássico em servidores 1.8 usando OpenJDK 8 + GL4ES."
        )
    )

    /**
     * Resolve automaticamente qual OpenJDK e renderizador qualquer versão do manifesto oficial Mojang exige
     * (garantindo compatibilidade universal quando o catálogo completo da Mojang for baixado na Etapa 3).
     */
    fun resolveRuntimeForAnyVersion(versionId: String): Pair<RequiredJavaRuntime, RecommendedMobileRenderer> {
        val clean = versionId.trim().lowercase()
        return when {
            clean.startsWith("26.") || clean.startsWith("27.") ->
                RequiredJavaRuntime.JRE_25 to RecommendedMobileRenderer.MOBILE_GLUES
            clean.startsWith("1.20.5") || clean.startsWith("1.20.6") || clean.startsWith("1.21") ->
                RequiredJavaRuntime.JRE_21 to RecommendedMobileRenderer.MOBILE_GLUES
            clean.startsWith("1.17") || clean.startsWith("1.18") || clean.startsWith("1.19") || clean.startsWith("1.20") ->
                RequiredJavaRuntime.JRE_17 to RecommendedMobileRenderer.MOBILE_GLUES
            else ->
                RequiredJavaRuntime.JRE_8 to RecommendedMobileRenderer.HOLY_GL4ES_OR_KRYPTON
        }
    }
}
