package com.solarclient.launcher.core.runtime

/**
 * Componentes nativos do motor de jogo, com origem oficial e licença declarada.
 *
 * **Política do projeto:** nenhum destes binários é armazenado no Git. O Solar Client
 * baixa a release oficial de cada autor em tempo de execução, verifica SHA-256 e guarda
 * em `filesDir/runtime/native/`. O app também mantém as licenças originais no diretório
 * de runtime e as exibe na tela "Sobre & Licenças".
 *
 * `sha256 = ""` significa **"hash ainda não fixado nesta etapa"** — e o instalador é
 * obrigado a tratar isso como falha explícita (`requiresPinnedHash`), em vez de baixar
 * um binário sem verificação. Preencher com o digest da release oficial é o checklist
 * da Etapa 4B.
 */
data class NativeComponent(
    val id: String,
    val displayName: String,
    val version: String,
    val downloadUrl: String,
    val sha256: String,
    val licenseLabel: String,
    val sourceUrl: String,
    /** Nome do arquivo dentro de `jniLibs`/runtime (`lib*` ou `.aar`). */
    val artifactFileName: String,
    val sizeBytes: Long = 0L,
    val requiredForStageB: Boolean = true,
    val notesPt: String = ""
) {
    val requiresPinnedHash: Boolean
        get() = sha256.length == 64
}

/**
 * Catálogo usado pelo instalador de runtime e pela tela de licenças.
 */
object NativeRuntimeCatalog {

    /** LWJGL 3.3.3 é o binding usado pelo Minecraft 1.21.11 (até 26.0). */
    val LWJGL_333 = NativeComponent(
        id = "lwjgl_3_3_3",
        displayName = "LWJGL 3.3.3 (nativo Android arm64)",
        version = "3.3.3",
        downloadUrl = "", // Etapa 4B: URL da release pinada do Amethyst/Zalith.
        sha256 = "",
        licenseLabel = "BSD-3-Clause",
        sourceUrl = "https://github.com/LWJGL/lwjgl3",
        artifactFileName = "lwjgl-3.3.3-natives-arm64.tar.xz",
        notesPt = "Núcleo gráfico, OpenAL, STB, Freetype e TinyFD para arm64-v8a."
    )

    val MOBILE_GLUES = NativeComponent(
        id = "mobileglues",
        displayName = "MobileGlues",
        version = "2.0.1.1",
        downloadUrl = "",
        sha256 = "",
        licenseLabel = "LGPL-2.1",
        sourceUrl = "https://github.com/MobileGL-Dev/MobileGlues",
        artifactFileName = "libmobileglues.so",
        notesPt = "Tradutor OpenGL → OpenGL ES 3.2. Renderizador principal da 1.21.11."
    )

    val NG_GL4ES = NativeComponent(
        id = "ng_gl4es",
        displayName = "NG-GL4ES",
        version = "latest",
        downloadUrl = "",
        sha256 = "",
        licenseLabel = "MIT",
        sourceUrl = "https://github.com/AngelAuraMC/NG-GL4ES",
        artifactFileName = "libng_gl4es.so",
        notesPt = "Alternativa leve para versões antigas (1.8.9 / 1.12.2)."
    )

    val OPENAL_SOFT = NativeComponent(
        id = "openal_soft",
        displayName = "OpenAL Soft",
        version = "latest",
        downloadUrl = "",
        sha256 = "",
        licenseLabel = "GPL-2.0-or-later (dupla com LGPL-2.0-or-later)",
        sourceUrl = "https://github.com/kcat/openal-soft",
        artifactFileName = "libopenal.so",
        notesPt = "Áudio 3D do jogo via OpenSL/AAudio (Oboe)."
    )

    val JNA_DISPATCH = NativeComponent(
        id = "jna_dispatch",
        displayName = "JNA libjnidispatch",
        version = "5.13.0",
        downloadUrl = "",
        sha256 = "",
        licenseLabel = "LGPL-2.1 / Apache-2.0 (dupla)",
        sourceUrl = "https://github.com/java-native-access/jna",
        artifactFileName = "libjnidispatch.so",
        notesPt = "Necessário para bibliotecas Java que chamam código nativo."
    )

    val CACIOCAVALLO = NativeComponent(
        id = "caciocavallo",
        displayName = "CacioCavallo 17",
        version = "1.19.1-SNAPSHOT",
        downloadUrl = "",
        sha256 = "",
        licenseLabel = "GPL-2.0-with-Classpath-exception",
        sourceUrl = "https://github.com/Caciocavallo/caciocavallo17",
        artifactFileName = "cacio-shared-1.19.1-SNAPSHOT.jar",
        notesPt = "AWT headless para mods que abrem janelas."
    )

    val MIOLIBPATCHER = NativeComponent(
        id = "miolibpatcher",
        displayName = "MioLibPatcher",
        version = "latest",
        downloadUrl = "",
        sha256 = "",
        licenseLabel = "GPL-3.0",
        sourceUrl = "https://github.com/AngelAuraMC/MioLibPatcher",
        artifactFileName = "MioLibPatcher.jar",
        notesPt = "Agente que corrige crashes conhecidos do Minecraft no Android."
    )

    val all: List<NativeComponent> = listOf(
        LWJGL_333, MOBILE_GLUES, NG_GL4ES, OPENAL_SOFT, JNA_DISPATCH, CACIOCAVALLO, MIOLIBPATCHER
    )

    /**
     * Estado honesto do motor para a UI: quantos componentes têm hash fixado.
     * Enquanto isso não for 100 %, a Etapa 4B não pode afirmar "motor pronto".
     */
    fun readinessSummary(): String {
        val pinned = all.count { it.requiresPinnedHash }
        return "$pinned de ${all.size} componentes nativos com SHA-256 fixado " +
            "(os demais são baixados na Etapa 4B com verificação da release oficial)."
    }
}
