package com.solarclient.launcher.core.game

import com.solarclient.launcher.core.io.AtomicFiles
import org.json.JSONObject
import java.io.File

/** Renderizadores suportados pelo motor do Solar Client. */
enum class SolarRenderer(
    val id: String,
    val displayName: String,
    val libraryFileName: String,
    val licenseLabel: String
) {
    MOBILE_GLUES(
        id = "mobileglues",
        displayName = "MobileGlues (OpenGL → OpenGL ES 3.2)",
        libraryFileName = "libmobileglues.so",
        licenseLabel = "LGPL-2.1"
    ),
    NG_GL4ES(
        id = "ng_gl4es",
        displayName = "NG-GL4ES (OpenGL 2.1 → GLES)",
        libraryFileName = "libng_gl4es.so",
        licenseLabel = "MIT"
    ),
    HOLY_GL4ES(
        id = "holy_gl4es",
        displayName = "Holy GL4ES (legado 1.8.9 / 1.5.2)",
        libraryFileName = "libgl4es_114.so",
        licenseLabel = "MIT"
    )
}

/** Parâmetros do `config.json` do MobileGlues (nomes reais usados pela comunidade). */
data class MobileGluesConfig(
    val enableAngle: Boolean = false,
    val enableNoError: Boolean = true,
    val maxGlslCacheSizeMb: Int = 64,
    val multidrawOrder: String = "auto",
    val fsr1Setting: Int = 0,
    val enableExtComputeShader: Boolean = true
) {
    fun toJson(): String = JSONObject().apply {
        put("enableANGLE", enableAngle)
        put("enableNoError", enableNoError)
        put("maxGlslCacheSize", maxGlslCacheSizeMb)
        put("multidrawOrder", multidrawOrder)
        put("fsr1Setting", fsr1Setting)
        put("enableExtComputeShader", enableExtComputeShader)
    }.toString(2)
}

/**
 * Configurador do renderizador: escreve o `config.json` do MobileGlues e devolve as
 * variáveis de ambiente que o `libpojavexec.so` precisa para carregar o `.so` certo.
 *
 * Referência técnica (ZalithLauncher2): o MobileGlues é ativado por
 *   `LIBGL_ES=3`
 *   `LIBGL_EGL=libmobileglues.so`
 *   `MG_DIR_PATH=<dir do config.json>`
 * e o GL4ES clássico por `LIBGL_NAME=libgl4es_114.so`.
 *
 * Compatibilidade por versão (fato, não suposição):
 *  - GL4ES clássico funciona até Minecraft **1.21.4**.
 *  - Minecraft **1.21.5–1.21.11+** e a linha **26.x** exigem MobileGlues (ou NG-GL4ES).
 */
object RendererConfigurator {

    /** `1.<minor>[.<patch>]` — usado para decidir o renderizador por comparação real. */
    private val VERSION_PATTERN = Regex("^1[.]([0-9]+)(?:[.]([0-9]+))?")


    const val MG_CONFIG_FILE_NAME = "config.json"

    fun envFor(
        renderer: SolarRenderer,
        mgDir: File
    ): Map<String, String> = when (renderer) {
        SolarRenderer.MOBILE_GLUES -> linkedMapOf(
            "LIBGL_ES" to "3",
            "LIBGL_EGL" to "libmobileglues.so",
            "MG_DIR_PATH" to mgDir.absolutePath,
            // O BufferQueue do Android segura o FPS em 60 se o swap interval não for 0.
            "POJAV_RENDERER" to "opengles3_mobileglues"
        )

        SolarRenderer.NG_GL4ES -> linkedMapOf(
            "LIBGL_ES" to "2",
            "LIBGL_NAME" to "libng_gl4es.so",
            "POJAV_RENDERER" to "opengles2_gl4es"
        )

        SolarRenderer.HOLY_GL4ES -> linkedMapOf(
            "LIBGL_ES" to "2",
            "LIBGL_NAME" to "libgl4es_114.so",
            "POJAV_RENDERER" to "opengles2_gl4es"
        )
    }

    /** Escreve o `config.json` do MobileGlues de forma atômica. */
    fun writeMobileGluesConfig(mgDir: File, config: MobileGluesConfig): File {
        mgDir.mkdirs()
        val target = File(mgDir, MG_CONFIG_FILE_NAME)
        AtomicFiles.writeText(target, config.toJson())
        return target
    }

    /** Lê de volta (para exibir na UI e para não perder ajustes do usuário). */
    fun readMobileGluesConfig(mgDir: File): MobileGluesConfig {
        val raw = AtomicFiles.readTextOrNull(File(mgDir, MG_CONFIG_FILE_NAME))
            ?: return MobileGluesConfig()
        return runCatching {
            val json = JSONObject(raw)
            MobileGluesConfig(
                enableAngle = json.optBoolean("enableANGLE", false),
                enableNoError = json.optBoolean("enableNoError", true),
                maxGlslCacheSizeMb = json.optInt("maxGlslCacheSize", 64),
                multidrawOrder = json.optString("multidrawOrder", "auto"),
                fsr1Setting = json.optInt("fsr1Setting", 0),
                enableExtComputeShader = json.optBoolean("enableExtComputeShader", true)
            )
        }.getOrDefault(MobileGluesConfig())
    }

    /**
     * Recomendação honesta por versão + GPU.
     * Retorna também o motivo em português para o jogador entender a escolha.
     */
    /**
     * `true` para versões que exigem MobileGlues/NG-GL4ES (OpenGL 3.2+) e **não** rodam
     * no GL4ES clássico (que para em 1.21.4):
     *  - linha 26.x / 27.x
     *  - 1.21.5 até 1.21.11 (usa comparação numérica, não `startsWith` — 1.21.1 casaria
     *    também com 1.21.10/1.21.11 e 1.21.5 com 1.21.50)
     */
    fun isModernOpenGlRequired(version: String): Boolean {
        val clean = version.trim()
        if (clean.startsWith("26.") || clean.startsWith("27.")) return true
        val match = VERSION_PATTERN.find(clean) ?: return false
        val minor = match.groupValues[1].toIntOrNull() ?: return false
        val patch = match.groupValues.getOrNull(2)?.toIntOrNull() ?: 0
        return minor == 21 && patch >= 5
    }

    fun recommendRenderer(
        minecraftVersion: String,
        gpuRendererLowerCase: String
    ): Pair<SolarRenderer, String> {
        val version = minecraftVersion.trim()
        val modernVersion = isModernOpenGlRequired(version)

        val isMaliOrAdreno = gpuRendererLowerCase.contains("mali") ||
            gpuRendererLowerCase.contains("adreno") ||
            gpuRendererLowerCase.contains("powervr") ||
            gpuRendererLowerCase.contains("immortalis")

        return when {
            modernVersion || version == "1.21.11" -> SolarRenderer.MOBILE_GLUES to
                "Minecraft $version usa LWJGL 3.3.3 e shaders modernos: o MobileGlues " +
                "traduz OpenGL 3.2/4.x para OpenGL ES 3.2 do aparelho."

            version.startsWith("1.16") || version.startsWith("1.17") ||
                version.startsWith("1.18") || version.startsWith("1.19") ||
                version.startsWith("1.20") -> SolarRenderer.MOBILE_GLUES to
                "MobileGlues também é o mais estável nesta faixa e habilita Sodium/Iris."

            isMaliOrAdreno -> SolarRenderer.NG_GL4ES to
                "Versão antiga: NG-GL4ES é mais leve e evita shaders modernos desnecessários."

            else -> SolarRenderer.NG_GL4ES to
                "Versão antiga com GPU não reconhecida: NG-GL4ES é a opção mais compatível."
        }
    }
}
