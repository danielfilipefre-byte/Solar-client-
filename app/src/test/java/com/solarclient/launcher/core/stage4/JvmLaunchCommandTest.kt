package com.solarclient.launcher.core.stage4

import com.solarclient.launcher.core.game.JvmLaunchCommandBuilder
import com.solarclient.launcher.core.game.SolarRenderer
import com.solarclient.launcher.core.instance.InstanceReadyStatus
import com.solarclient.launcher.core.instance.ModLoaderType
import com.solarclient.launcher.core.instance.SolarInstance
import com.solarclient.launcher.core.profile.SafeMemoryCalculator
import com.solarclient.launcher.core.profile.SolarPerformanceProfile
import com.solarclient.launcher.core.security.ValidatedMinecraftAccount
import com.solarclient.launcher.core.version.RequiredJavaRuntime
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/**
 * Testes do construtor da linha de comando da JVM.
 *
 * O objetivo é garantir que o comando gerado está **estruturalmente correto** (classe
 * principal, classpath, argumentos do jogo, flags de heap) e que o token de acesso
 * **nunca** aparece em texto de log.
 */
class JvmLaunchCommandTest {

    private fun createInstance(profile: SolarPerformanceProfile = SolarPerformanceProfile.BALANCED) =
        SolarInstance(
            id = "teste-1.21.11",
            displayName = "Teste 1.21.11",
            minecraftVersion = "1.21.11",
            loaderType = ModLoaderType.FABRIC,
            fabricLoaderVersion = "0.16.10",
            includeSolarBoostPack = true,
            performanceProfile = profile,
            status = InstanceReadyStatus.READY_FOR_STAGE4_ENGINE,
            installedModCount = 5
        )

    @Test
    fun `comando contem classe principal classpath argumentos e flags de heap seguras`() {
        val root = Files.createTempDirectory("solar_jvm").toFile()
        try {
            val gameDir = File(root, "instances/teste/.minecraft").apply { mkdirs() }
            val versionsDir = File(root, "shared_cache/versions/1.21.11").apply { mkdirs() }
            File(versionsDir, "1.21.11.jar").writeText("client-jar")
            val libraries = File(root, "shared_cache/libraries").apply { mkdirs() }
            File(libraries, "brigadier-1.3.10.jar").writeText("lib")
            File(libraries, "fabric-loader-0.16.10.jar").writeText("lib")
            val assets = File(root, "shared_cache/assets").apply { mkdirs() }
            val natives = File(root, "runtime/natives").apply { mkdirs() }
            val javaExe = File(root, "runtime/jre-21/bin/java").apply {
                parentFile?.mkdirs()
                writeText("#!/bin/sh")
            }

            val budget = SafeMemoryCalculator.calculate(
                totalRamMb = 7680,
                availableRamMb = 4200,
                profile = SolarPerformanceProfile.BALANCED
            )
            val versionJson = JSONObject(
                """
                {
                  "mainClass": "net.minecraft.client.main.Main",
                  "assetIndex": {"id": "19", "sha1": "abc"}
                }
                """.trimIndent()
            )
            val account = ValidatedMinecraftAccount(
                minecraftUsername = "SolarPlayerBR",
                minecraftUuid = "069a79f4-44e9-4726-a5be-fca90e38aaf5",
                minecraftAccessToken = "TOKEN_SUPER_SECRETO_123",
                microsoftRefreshToken = "refresh-secreto",
                tokenExpiresAtEpochSec = 9_999_999L,
                validatedAtEpochSec = 1L,
                ownsJavaEditionConfirmed = true
            )

            val command = JvmLaunchCommandBuilder.build(
                versionJson = versionJson,
                instance = createInstance(),
                gameDirectory = gameDir,
                assetsDirectory = assets,
                librariesDirectory = libraries,
                nativesDirectory = natives,
                javaExecutable = javaExe,
                requiredJava = RequiredJavaRuntime.JRE_21,
                budget = budget,
                account = account,
                offlineUsername = null,
                offlineUuid = null,
                renderer = SolarRenderer.MOBILE_GLUES,
                rendererEnvironment = mapOf(
                    "LIBGL_ES" to "3",
                    "LIBGL_EGL" to "libmobileglues.so",
                    "MG_DIR_PATH" to File(root, "runtime/mg").absolutePath
                )
            )

            assertEquals("net.minecraft.client.main.Main", command.mainClass)
            assertTrue(command.looksLaunchable())
            assertTrue(command.classpath.any { it.endsWith("1.21.11.jar") })
            assertTrue(command.classpath.any { it.contains("fabric-loader") })
            assertEquals(3, command.classpath.size)

            val args = command.toArgArray()
            assertEquals(javaExe.absolutePath, args.first())
            assertTrue(args.contains("-Xmx${budget.recommendedHeapMb}M"))
            assertTrue(args.contains("-cp"))
            assertTrue(args.contains("net.minecraft.client.main.Main"))
            assertTrue(args.contains("--username"))
            assertTrue(args.contains("SolarPlayerBR"))
            assertTrue(args.contains("msa"))
            assertTrue(args.contains("Solar Client"))
            assertEquals("3", command.environment["LIBGL_ES"])

            // O token existe no array (o jogo precisa dele)...
            assertTrue(args.contains("TOKEN_SUPER_SECRETO_123"))
            // ...mas NUNCA no texto de log.
            val redacted = command.toRedactedString()
            assertFalse(redacted.contains("TOKEN_SUPER_SECRETO_123"))
            assertTrue(redacted.contains("<token-removido>"))
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `perfil de desempenho maximo usa flags mais agressivas e heap dentro do teto`() {
        val budgetMax = SafeMemoryCalculator.calculate(
            totalRamMb = 7680,
            availableRamMb = 4200,
            profile = SolarPerformanceProfile.MAX_PERFORMANCE
        )
        val flags = JvmLaunchCommandBuilder.performanceJvmFlags(budgetMax, isHighRefresh = true)

        assertTrue(flags.any { it == "-XX:+UseG1GC" })
        assertTrue(flags.any { it.startsWith("-Xmx") })
        assertTrue(flags.any { it == "-XX:MaxMetaspaceSize=384M" })
        assertTrue(flags.any { it == "-XX:+ExplicitGCInvokesConcurrent" })
        assertTrue(flags.any { it == "-Dorg.lwjgl.util.NoChecks=true" })
        assertTrue(
            "Heap precisa ficar abaixo do teto seguro calculado para o aparelho",
            budgetMax.recommendedHeapMb <= budgetMax.maxSafeHeapMb
        )
    }

    @Test
    fun `sessao offline legitima usa uuid do dono e token zero`() {
        val root = Files.createTempDirectory("solar_jvm_offline").toFile()
        try {
            val gameDir = File(root, "instances/o/.minecraft").apply { mkdirs() }
            val javaExe = File(root, "runtime/jre-21/bin/java").apply {
                parentFile?.mkdirs(); writeText("x")
            }
            val budget = SafeMemoryCalculator.calculate(7680, 4200, SolarPerformanceProfile.BALANCED)

            val command = JvmLaunchCommandBuilder.build(
                versionJson = JSONObject("""{"mainClass":"net.minecraft.client.main.Main"}"""),
                instance = createInstance(),
                gameDirectory = gameDir,
                assetsDirectory = File(root, "assets"),
                librariesDirectory = File(root, "libs").apply { mkdirs() },
                nativesDirectory = File(root, "natives"),
                javaExecutable = javaExe,
                requiredJava = RequiredJavaRuntime.JRE_21,
                budget = budget,
                account = null,
                offlineUsername = "SolarPlayerBR",
                offlineUuid = "069a79f4-44e9-4726-a5be-fca90e38aaf5",
                renderer = SolarRenderer.MOBILE_GLUES,
                rendererEnvironment = emptyMap()
            )

            val args = command.toArgArray().toList()
            assertTrue(args.contains("SolarPlayerBR"))
            assertTrue(args.contains("legacy"))
            // UUID sem hífens, como o Minecraft espera.
            assertTrue(args.contains("069a79f444e94726a5befca90e38aaf5"))
            assertTrue(args.contains("0"))
        } finally {
            root.deleteRecursively()
        }
    }
}
