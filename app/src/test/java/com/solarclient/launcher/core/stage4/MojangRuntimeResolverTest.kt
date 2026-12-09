package com.solarclient.launcher.core.stage4

import com.solarclient.launcher.core.download.FabricMavenResolver
import com.solarclient.launcher.core.download.MojangAssetIndexParser
import com.solarclient.launcher.core.download.MojangLibraryResolver
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

/**
 * Testes das regras que decidem **o que entra no classpath** do Minecraft no Android.
 *
 * Estes testes cobrem os três bloqueadores encontrados na auditoria da Etapa 3:
 *  1. bibliotecas LWJGL de desktop indo para o Android;
 *  2. ausência de assets (sons/ícones);
 *  3. bibliotecas do Fabric nunca baixadas.
 */
class MojangRuntimeResolverTest {

    @Test
    fun `filtra LWJGL desktop e mantem bibliotecas Java puras`() {
        val libraries = """
            [
              {"name": "com.mojang:brigadier:1.3.10", "downloads": {"artifact": {
                  "path": "com/mojang/brigadier/1.3.10/brigadier-1.3.10.jar",
                  "url": "https://libraries.minecraft.net/com/mojang/brigadier/1.3.10/brigadier-1.3.10.jar",
                  "sha1": "1111111111111111111111111111111111111111", "size": 100
              }}},
              {"name": "org.lwjgl:lwjgl:3.3.3", "downloads": {"artifact": {
                  "path": "org/lwjgl/lwjgl/3.3.3/lwjgl-3.3.3.jar",
                  "url": "https://libraries.minecraft.net/org/lwjgl/lwjgl/3.3.3/lwjgl-3.3.3.jar",
                  "sha1": "2222222222222222222222222222222222222222", "size": 200
              }}},
              {"name": "org.lwjgl:lwjgl:3.3.3:natives-windows", "rules": [{"action": "allow", "os": {"name": "windows"}}]},
              {"name": "net.java.jinput:jinput-platform:2.0.5", "downloads": {"artifact": {
                  "path": "net/java/jinput/jinput-platform/2.0.5/jinput-platform-2.0.5.jar",
                  "url": "https://libraries.minecraft.net/jinput.jar",
                  "sha1": "3333333333333333333333333333333333333333", "size": 300
              }}}
            ]
        """.trimIndent()

        val resolution = MojangLibraryResolver.resolve(org.json.JSONArray(libraries))

        val keptPaths = resolution.keep.map { it.relativePath }
        assertTrue(keptPaths.any { it.contains("brigadier") })
        assertFalse(
            "Nenhuma lib org.lwjgl pode entrar no classpath Android",
            keptPaths.any { it.contains("org/lwjgl") }
        )
        assertFalse(keptPaths.any { it.contains("jinput") })

        val droppedNames = resolution.drop.map { it.mavenName }
        assertTrue(droppedNames.any { it.contains("org.lwjgl:lwjgl:3.3.3") })
        assertTrue(droppedNames.any { it.contains("jinput-platform") })
    }

    @Test
    fun `substitui jna oshi e asm antigos por versoes que funcionam no Android`() {
        val libraries = """
            [
              {"name": "net.java.dev.jna:jna:4.4.0", "downloads": {"artifact": {
                  "path": "net/java/dev/jna/jna/4.4.0/jna-4.4.0.jar", "url": "https://x/jna-4.4.0.jar",
                  "sha1": "4444444444444444444444444444444444444444", "size": 10}}},
              {"name": "com.github.oshi:oshi-core:6.2.0", "downloads": {"artifact": {
                  "path": "com/github/oshi/oshi-core/6.2.0/oshi-core-6.2.0.jar", "url": "https://x/oshi.jar",
                  "sha1": "5555555555555555555555555555555555555555", "size": 20}}},
              {"name": "org.ow2.asm:asm-all:4.1", "downloads": {"artifact": {
                  "path": "org/ow2/asm/asm-all/4.1/asm-all-4.1.jar", "url": "https://x/asm.jar",
                  "sha1": "6666666666666666666666666666666666666666", "size": 30}}}
            ]
        """.trimIndent()

        val resolution = MojangLibraryResolver.resolve(org.json.JSONArray(libraries))
        val kept = resolution.keep.associateBy { it.mavenName }

        assertTrue("jna 5.13.0 deve entrar", kept.containsKey("net.java.dev.jna:jna:5.13.0"))
        assertTrue(kept.containsKey("com.github.oshi:oshi-core:6.3.0"))
        assertTrue(kept.containsKey("org.ow2.asm:asm-all:5.0.4"))
        assertFalse(kept.containsKey("net.java.dev.jna:jna:4.4.0"))
        assertFalse(kept.containsKey("com.github.oshi:oshi-core:6.2.0"))
        assertEquals(3, resolution.replacementsApplied.size)

        // Cada substituição carrega SHA-1 oficial de 40 caracteres.
        kept.values.forEach { assertEquals(40, it.sha1.length) }
    }

    @Test
    fun `jna 5_13 ou mais novo nao e substituido e regras de OS sao respeitadas`() {
        val libraries = """
            [
              {"name": "net.java.dev.jna:jna:5.13.0", "downloads": {"artifact": {
                  "path": "net/java/dev/jna/jna/5.13.0/jna-5.13.0.jar", "url": "https://x/jna.jar",
                  "sha1": "1200e7ebeedbe0d10062093f32925a912020e747", "size": 1879325}}},
              {"name": "com.example:mac-only:1.0", "rules": [{"action": "allow", "os": {"name": "osx"}}]},
              {"name": "com.example:all-os:1.0", "rules": [{"action": "allow"}, {"action": "disallow", "os": {"name": "osx"}}],
               "downloads": {"artifact": {"path": "com/example/all-os-1.0.jar", "url": "https://x/a.jar",
                  "sha1": "7777777777777777777777777777777777777777", "size": 1}}}
            ]
        """.trimIndent()

        val resolution = MojangLibraryResolver.resolve(org.json.JSONArray(libraries))
        val names = resolution.keep.map { it.mavenName }

        assertTrue(names.contains("net.java.dev.jna:jna:5.13.0"))
        assertFalse(
            "Regra os.name=osx não pode valer para Android",
            names.any { it.contains("mac-only") }
        )
        assertTrue(names.any { it.contains("all-os") })
    }

    @Test
    fun `indice de assets gera URLs do resources download minecraft net com SHA-1`() {
        val assetIndexJson = """
            {
              "objects": {
                "minecraft/sounds/ambient/cave/cave1.ogg": {"hash": "abcdef0123456789abcdef0123456789abcdef01", "size": 1234},
                "minecraft/textures/gui/icons.png": {"hash": "0123456789abcdef0123456789abcdef01234567", "size": 99},
                "minecraft/lang/pt_br.json": {"hash": "0123456789abcdef0123456789abcdef01234567", "size": 99}
              }
            }
        """.trimIndent()

        val index = MojangAssetIndexParser.parse(assetIndexJson)
        // Dois objetos têm o MESMO hash -> só um download (deduplicação por SHA-1).
        assertEquals(2, index.count)
        assertEquals(1234L + 99L, index.totalSizeBytes)

        val dir = Files.createTempDirectory("solar_assets").toFile()
        try {
            val jobs = MojangAssetIndexParser.planDownloads(index, dir)
            assertEquals(2, jobs.size)
            jobs.forEach { job ->
                assertTrue(job.url.startsWith("https://resources.download.minecraft.net/"))
                assertEquals(40, job.expectedSha1.length)
                assertTrue(job.targetFile.absolutePath.contains("${java.io.File.separator}objects"))
            }
            val cave = jobs.first { it.url.contains("ab/abcdef") }
            assertEquals("assets/ab/abcdef0123456789abcdef0123456789abcdef01", cave.label)
            assertEquals(1234L, cave.expectedSizeBytes)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `Fabric Maven resolve coordenadas e escolhe o repositorio correto`() {
        val profileJson = """
            {
              "id": "fabric-loader-0.16.10-1.21.11",
              "libraries": [
                {"name": "net.fabricmc:fabric-loader:0.16.10", "url": "https://maven.fabricmc.net/"},
                {"name": "net.fabricmc:intermediary:1.21.11", "url": "https://maven.fabricmc.net/"},
                {"name": "net.fabricmc:sponge-mixin:0.15.4+mixin.0.8.7", "url": "https://maven.fabricmc.net/"},
                {"name": "org.ow2.asm:asm:9.7"},
                {"name": "com.mojang:brigadier:1.3.10"}
              ]
            }
        """.trimIndent()

        val artifacts = FabricMavenResolver.parseProfileLibraries(profileJson)
        assertEquals(5, artifacts.size)

        val loader = artifacts.first { it.artifact == "fabric-loader" }
        assertEquals("0.16.10", loader.version)
        assertEquals(
            "net/fabricmc/fabric-loader/0.16.10/fabric-loader-0.16.10.jar",
            loader.relativePath
        )
        assertEquals(
            "https://maven.fabricmc.net/net/fabricmc/fabric-loader/0.16.10/fabric-loader-0.16.10.jar",
            loader.downloadUrl
        )

        val asm = artifacts.first { it.artifact == "asm" }
        assertEquals("https://repo1.maven.org/maven2", asm.repository)

        val brigadier = artifacts.first { it.artifact == "brigadier" }
        assertEquals("https://libraries.minecraft.net", brigadier.repository)
    }

    @Test
    fun `coordenada Maven invalida e rejeitada sem lancar excecao`() {
        assertNull(FabricMavenResolver.parseMavenCoordinate("sem-coordenada"))
        assertNull(FabricMavenResolver.parseMavenCoordinate("grupo:artefato"))
        val withClassifier = FabricMavenResolver.parseMavenCoordinate(
            "org.lwjgl:lwjgl:3.3.3:natives-linux"
        )
        assertNotNull(withClassifier)
        assertEquals("natives-linux", withClassifier!!.classifier)
        assertEquals("lwjgl-3.3.3-natives-linux.jar", withClassifier.fileName)
    }
}
