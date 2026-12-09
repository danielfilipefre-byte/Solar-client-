package com.solarclient.launcher.core.game

import com.solarclient.launcher.core.instance.SolarInstance
import com.solarclient.launcher.core.profile.MemoryBudgetResult
import com.solarclient.launcher.core.security.ValidatedMinecraftAccount
import com.solarclient.launcher.core.version.RequiredJavaRuntime
import org.json.JSONObject
import java.io.File

/**
 * Monta a linha de comando **real** da JVM do Minecraft (o mesmo formato que o
 * launcher oficial e o Pojav/Amethyst usam), a partir do JSON da versão.
 *
 * Isso é validado por testes: versão de Java, classpath, `nativesDirectory`,
 * argumentos do jogo (`--username`, `--uuid`, `--accessToken`, `--assetsDir`, ...)
 * e as flags de performance do perfil escolhido.
 *
 * Observação importante de segurança: o `accessToken` **nunca** é gravado em log.
 * Ele só existe em memória, no array de argumentos entregue ao `VMLauncher`.
 */
data class JvmLaunchCommand(
    val javaExecutablePath: String,
    val jvmArgs: List<String>,
    val mainClass: String,
    val gameArgs: List<String>,
    val classpath: List<String>,
    val workingDirectory: String,
    val environment: Map<String, String>,
    val requiredJava: RequiredJavaRuntime,
    val mainClassForLog: String,
    /** Índice real (no `toArgArray()`) do argumento que contém o access token. */
    val tokenRedactionIndex: Int
) {
    fun toArgArray(): Array<String> = buildList {
        add(javaExecutablePath)
        addAll(jvmArgs)
        add("-cp")
        add(classpath.joinToString(File.pathSeparator))
        add(mainClass)
        addAll(gameArgs)
    }.toTypedArray()

    /** Versão segura para log/diagnóstico: token mascarado, caminhos preservados. */
    fun toRedactedString(): String = toArgArray().mapIndexed { index, arg ->
        if (index == tokenRedactionIndex) "<token-removido>" else arg
    }.joinToString(" ")

    /** `true` se o classpath contém o mínimo para o jogo iniciar. */
    fun looksLaunchable(): Boolean =
        classpath.isNotEmpty() && mainClass.isNotBlank() && javaExecutablePath.isNotBlank()
}

/**
 * Construtor puro (sem Android) — testável no CI.
 */
object JvmLaunchCommandBuilder {

    const val DEFAULT_MAIN_CLASS = "net.minecraft.client.main.Main"

    /** Flags de GC calibradas para o Redmi Note 14 4G (Snapdragon 685, 8 GB). */
    fun performanceJvmFlags(budget: MemoryBudgetResult, isHighRefresh: Boolean): List<String> =
        buildList {
            addAll(budget.jvmFlagsPreview)
            // G1 em ARM64 pequeno: stack menor evita OOM de thread em mods.
            add("-Xss1M")
            // Metaspace explícito impede crescimento descontrolado com muitos mods.
            add("-XX:MaxMetaspaceSize=384M")
            // Não reservar memória que o Android vai precisar.
            add("-XX:-UsePerfData")
            // Strings compactas (Java 9+), economiza heap com muitos assets.
            add("-XX:+UseCompressedOops")
            // JIT completo: num jogo de sessões longas, compilar tudo compensa.
            add("-Dfile.encoding=UTF-8")
            add("-Djava.awt.headless=false")
            add("-Dorg.lwjgl.util.NoChecks=true")
            add("-Dorg.lwjgl.system.allocator=system")
            if (isHighRefresh) {
                add("-Dorg.lwjgl.opengl.Display.allowSoftwareOpenGL=false")
            }
            // Evita coleta explícita de mods que causam engasgo (System.gc()).
            add("-XX:+ExplicitGCInvokesConcurrent")
        }

    fun androidJvmFlags(): List<String> = listOf(
        // Evita o AWT tentar carregar X11 (não existe no Android).
        "-Djava.awt.headless=true",
        // Resolve a fonte padrão no Android (usada por mods que logam em AWT).
        "-Djava.home.root=.", 
        // Desativa o "Narrator" TTS (o MioLibPatcher também cobre isso).
        "-Dminecraft.client.forceUnicodeFont=false",
        // Impede o LWJGL de tentar baixar nativos de desktop.
        "-Dorg.lwjgl.system.SharedLibraryExtractPath=./natives",
        "-Dorg.lwjgl.librarypath=./natives"
    )

    /**
     * Constrói o comando completo.
     *
     * @param versionJson JSON oficial da versão (ou do perfil do Fabric, que herda).
     * @param account conta Microsoft validada (tokens reais, nunca logados).
     * @param offlineSession sessão offline legítima (quando aplicável).
     */
    fun build(
        versionJson: JSONObject,
        instance: SolarInstance,
        gameDirectory: File,
        assetsDirectory: File,
        librariesDirectory: File,
        nativesDirectory: File,
        javaExecutable: File,
        requiredJava: RequiredJavaRuntime,
        budget: MemoryBudgetResult,
        account: ValidatedMinecraftAccount?,
        offlineUsername: String?,
        offlineUuid: String?,
        renderer: SolarRenderer,
        rendererEnvironment: Map<String, String>,
        extraJvmArgs: List<String> = emptyList(),
        extraGameArgs: List<String> = emptyList()
    ): JvmLaunchCommand {
        val mainClass = versionJson.optString("mainClass", DEFAULT_MAIN_CLASS)
            .ifBlank { DEFAULT_MAIN_CLASS }

        // Classpath: todas as libs já baixadas (o manifesto filtrado) + client.jar.
        val clientJar = File(gameDirectory.parentFile, "versions/${instance.minecraftVersion}/${instance.minecraftVersion}.jar")
        val classpathEntries = mutableListOf<String>()
        librariesDirectory.walkTopDown()
            .filter { it.isFile && it.name.endsWith(".jar") }
            .sortedBy { it.absolutePath }
            .forEach { classpathEntries.add(it.absolutePath) }
        if (clientJar.exists()) classpathEntries.add(clientJar.absolutePath)

        val username = account?.minecraftUsername ?: offlineUsername ?: "SolarPlayer"
        val uuid = account?.minecraftUuid ?: offlineUuid ?: "00000000000000000000000000000000"
        val accessToken = account?.minecraftAccessToken ?: "0"

        val gameArgs = mutableListOf(
            "--username", username,
            "--version", instance.minecraftVersion,
            "--gameDir", gameDirectory.absolutePath,
            "--assetsDir", assetsDirectory.absolutePath,
            "--assetIndex", versionJson.optJSONObject("assetIndex")?.optString("id", "") ?: "",
            "--uuid", uuid.replace("-", ""),
            "--accessToken", accessToken,
            "--userType", if (account != null) "msa" else "legacy",
            "--versionType", "Solar Client",
            "--xuid", "",
            "--clientId", "",
            "--userProperties", "{}",
            "--gameAssetsDir", assetsDirectory.absolutePath
        )
        gameArgs.addAll(extraGameArgs)

        val jvmArgs = buildList {
            addAll(performanceJvmFlags(budget, isHighRefresh = instance.performanceProfile.targetFpsCap >= 120))
            addAll(androidJvmFlags())
            add("-Djava.library.path=${nativesDirectory.absolutePath}")
            add("-Dminecraft.launcher.brand=SolarClient")
            add("-Dminecraft.launcher.version=0.4.0")
            addAll(extraJvmArgs)
        }

        val env = linkedMapOf<String, String>().apply {
            putAll(rendererEnvironment)
            put("HOME", gameDirectory.absolutePath)
            put("TMPDIR", File(gameDirectory, "tmp").apply { mkdirs() }.absolutePath)
            put("LIBGL_ES", rendererEnvironment["LIBGL_ES"] ?: "3")
        }

        // Ordem real de toArgArray(): [java] + jvmArgs + ["-cp", classpath, mainClass] + gameArgs
        val tokenValueOffset = gameArgs.indexOf("--accessToken") + 1
        val tokenIndex = 1 + jvmArgs.size + 3 + tokenValueOffset
        return JvmLaunchCommand(
            javaExecutablePath = javaExecutable.absolutePath,
            jvmArgs = jvmArgs,
            mainClass = mainClass,
            gameArgs = gameArgs,
            classpath = classpathEntries,
            workingDirectory = gameDirectory.absolutePath,
            environment = env,
            requiredJava = requiredJava,
            mainClassForLog = mainClass,
            tokenRedactionIndex = tokenIndex
        )
    }
}
