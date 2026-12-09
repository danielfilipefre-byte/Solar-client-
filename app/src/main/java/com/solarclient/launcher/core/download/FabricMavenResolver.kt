package com.solarclient.launcher.core.download

import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Artefato Maven do Fabric/Quilt que precisa existir no classpath. */
data class MavenArtifact(
    val group: String,
    val artifact: String,
    val version: String,
    val classifier: String? = null,
    val repository: String
) {
    val fileName: String
        get() = buildString {
            append(artifact).append('-').append(version)
            if (!classifier.isNullOrBlank()) append('-').append(classifier)
            append(".jar")
        }

    val relativePath: String
        get() = "${group.replace('.', '/')}/$artifact/$version/$fileName"

    val downloadUrl: String
        get() = "${repository.trimEnd('/')}/$relativePath"
}

/**
 * Resolve as bibliotecas próprias do Fabric Loader.
 *
 * **Achado de auditoria da Etapa 3:** o perfil JSON do Fabric era gravado, mas suas
 * bibliotecas (`net.fabricmc:fabric-loader`, `intermediary`, `sponge-mixin`, `asm`,
 * `tiny-mappings-parser`, ...) **nunca eram baixadas**. O perfil existia e o jogo
 * quebrava em `ClassNotFoundException` no primeiro launch.
 *
 * Este resolvedor lê o `profile/json` oficial do Fabric Meta e devolve a lista de
 * artefatos a baixar, com o repositório Maven correto por grupo — sem inventar hash.
 */
object FabricMavenResolver {

    const val MAVEN_FABRIC = "https://maven.fabricmc.net"
    const val MAVEN_MOJANG = "https://libraries.minecraft.net"
    const val MAVEN_CENTRAL = "https://repo1.maven.org/maven2"

    /**
     * Parseia a lista `libraries` de um profile JSON do Fabric.
     *
     * Formato oficial:
     * ```json
     * { "name": "net.fabricmc:fabric-loader:0.16.10", "url": "https://maven.fabricmc.net/" }
     * ```
     */
    fun parseProfileLibraries(profileJsonText: String): List<MavenArtifact> {
        val root = JSONObject(profileJsonText)
        val libs = root.optJSONArray("libraries") ?: JSONArray()
        val result = ArrayList<MavenArtifact>(libs.length())

        for (i in 0 until libs.length()) {
            val lib = libs.optJSONObject(i) ?: continue
            val name = lib.optString("name", "")
            val parsed = parseMavenCoordinate(name) ?: continue
            val repository = lib.optString("url", "").ifBlank { repositoryFor(parsed.group) }
            result.add(parsed.copy(repository = repository))
        }
        return result.distinctBy { it.relativePath }
    }

    /** Interpreta `group:artifact:version[:classifier]`. */
    fun parseMavenCoordinate(coordinate: String): MavenArtifact? {
        val parts = coordinate.split(':')
        if (parts.size < 3) return null
        val group = parts[0].trim()
        val artifact = parts[1].trim()
        val version = parts[2].trim()
        val classifier = parts.getOrNull(3)?.trim()?.takeIf { it.isNotBlank() }
        if (group.isBlank() || artifact.isBlank() || version.isBlank()) return null
        return MavenArtifact(
            group = group,
            artifact = artifact,
            version = version,
            classifier = classifier,
            repository = repositoryFor(group)
        )
    }

    /** Escolhe o repositório oficial de cada grupo (evita 404 do Maven Central). */
    fun repositoryFor(group: String): String = when {
        group.startsWith("net.fabricmc") -> MAVEN_FABRIC
        group.startsWith("org.quiltmc") -> MAVEN_FABRIC
        group.startsWith("com.mojang") -> MAVEN_MOJANG
        group.startsWith("org.lwjgl") -> MAVEN_MOJANG
        // Maven Central cobre ASM, Mixin, tiny-mappings-parser, JetBrains annotations, etc.
        else -> MAVEN_CENTRAL
    }

    /**
     * Gera as tarefas de download. O Fabric Maven publica `.sha1` ao lado de cada jar,
     * então o hash é obtido em tempo de execução (nunca presumido).
     */
    fun planDownloads(
        artifacts: List<MavenArtifact>,
        librariesRootDir: File,
        sha1Lookup: (url: String) -> String?
    ): List<DownloadJob> = artifacts.map { art ->
        val target = File(librariesRootDir, art.relativePath)
        val sha1 = runCatching { sha1Lookup("${art.downloadUrl}.sha1") }.getOrNull().orEmpty()
        DownloadJob(
            url = art.downloadUrl,
            targetFile = target,
            expectedSha1 = sha1.trim().take(40),
            label = "fabric/${art.fileName}"
        )
    }
}
