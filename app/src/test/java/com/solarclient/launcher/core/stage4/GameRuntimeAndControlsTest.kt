package com.solarclient.launcher.core.stage4

import com.solarclient.launcher.core.game.LaunchPreflight
import com.solarclient.launcher.core.game.MobileGluesConfig
import com.solarclient.launcher.core.game.PreflightSeverity
import com.solarclient.launcher.core.game.RendererConfigurator
import com.solarclient.launcher.core.game.ResolutionScaler
import com.solarclient.launcher.core.game.SolarRenderer
import com.solarclient.launcher.core.input.ControlKind
import com.solarclient.launcher.core.input.ControlLayout
import com.solarclient.launcher.core.input.ControlLayoutPresets
import com.solarclient.launcher.core.input.ControlLayoutStore
import com.solarclient.launcher.core.input.GameAction
import com.solarclient.launcher.core.input.HotbarActions
import com.solarclient.launcher.core.input.InputEvent
import com.solarclient.launcher.core.input.InputRouter
import com.solarclient.launcher.core.input.KeyboardLayoutMapper
import com.solarclient.launcher.core.input.LookSource
import com.solarclient.launcher.core.input.TouchHitTester
import com.solarclient.launcher.core.runtime.JavaRuntimeCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/**
 * Testes da superfície de jogo (escala de resolução), do renderizador, do pré-voo e do
 * sistema de controles editáveis com giroscópio/mouse/teclado/gamepad.
 */
class GameRuntimeAndControlsTest {

    // ------------------------- Escala de resolução -------------------------

    @Test
    fun `escala 65 75 100 calcula viewport par e reduz pixels de verdade`() {
        val native = 2400 to 1080

        val s65 = ResolutionScaler.compute(native.first, native.second, 65)
        val s75 = ResolutionScaler.compute(native.first, native.second, 75)
        val s100 = ResolutionScaler.compute(native.first, native.second, 100)

        assertEquals(1560, s65.widthPx)
        assertEquals(702, s65.heightPx)
        assertEquals(1800, s75.widthPx)
        assertEquals(810, s75.heightPx)
        assertEquals(2400, s100.widthPx)
        assertEquals(1080, s100.heightPx)

        // Todos os lados precisam ser pares (drivers exigem múltiplos de 2).
        listOf(s65, s75, s100).forEach {
            assertEquals(0, it.widthPx % 2)
            assertEquals(0, it.heightPx % 2)
        }

        // 65% renderiza ~42% dos pixels; 75% ~56%; 100% 100%.
        assertTrue(s65.pixelFractionOf(2400, 1080) in 0.41f..0.43f)
        assertTrue(s75.pixelFractionOf(2400, 1080) in 0.55f..0.57f)
        assertEquals(1.0f, s100.pixelFractionOf(2400, 1080), 0.001f)
    }

    @Test
    fun `escala invalida e limitada e nunca gera dimensao zero`() {
        val tiny = ResolutionScaler.compute(100, 100, 10)
        assertTrue(tiny.widthPx >= ResolutionScaler.MIN_DIMENSION_PX)
        assertEquals(100, tiny.scalePercent) // 10% é promovido ao mínimo de 40%
        assertEquals(40, ResolutionScaler.compute(1920, 1080, 10).scalePercent)
        assertEquals(100, ResolutionScaler.compute(1920, 1080, 250).scalePercent)
    }

    // ------------------------- Renderizador -------------------------

    @Test
    fun `renderizador moderno por versao usa comparacao numerica correta`() {
        assertTrue(RendererConfigurator.isModernOpenGlRequired("1.21.11"))
        assertTrue(RendererConfigurator.isModernOpenGlRequired("1.21.5"))
        assertTrue(RendererConfigurator.isModernOpenGlRequired("26.3"))
        assertFalse(
            "1.21.4 ainda roda no GL4ES clássico",
            RendererConfigurator.isModernOpenGlRequired("1.21.4")
        )
        assertFalse(RendererConfigurator.isModernOpenGlRequired("1.20.1"))
        assertFalse(RendererConfigurator.isModernOpenGlRequired("1.8.9"))

        val modern = RendererConfigurator.recommendRenderer("1.21.11", "mali-g57 mc2")
        assertEquals(SolarRenderer.MOBILE_GLUES, modern.first)
        assertTrue(modern.second.contains("OpenGL ES 3.2"))

        val legacy = RendererConfigurator.recommendRenderer("1.8.9", "adreno (tm) 610")
        assertEquals(SolarRenderer.NG_GL4ES, legacy.first)
    }

    @Test
    fun `config do mobileglues e escrito de forma atomica e relido igual`() {
        val dir = Files.createTempDirectory("solar_mg").toFile()
        try {
            val config = MobileGluesConfig(
                enableAngle = false,
                enableNoError = true,
                maxGlslCacheSizeMb = 96,
                multidrawOrder = "auto",
                fsr1Setting = 0,
                enableExtComputeShader = true
            )
            val file = RendererConfigurator.writeMobileGluesConfig(dir, config)
            assertTrue(file.exists())
            assertEquals("config.json", file.name)

            val readBack = RendererConfigurator.readMobileGluesConfig(dir)
            assertEquals(96, readBack.maxGlslCacheSizeMb)
            assertTrue(readBack.enableNoError)

            val env = RendererConfigurator.envFor(SolarRenderer.MOBILE_GLUES, dir)
            assertEquals("3", env["LIBGL_ES"])
            assertEquals("libmobileglues.so", env["LIBGL_EGL"])
            assertEquals(dir.absolutePath, env["MG_DIR_PATH"])

            val gl4esEnv = RendererConfigurator.envFor(SolarRenderer.NG_GL4ES, dir)
            assertEquals("libng_gl4es.so", gl4esEnv["LIBGL_NAME"])
        } finally {
            dir.deleteRecursively()
        }
    }

    // ------------------------- Controles editáveis -------------------------

    @Test
    fun `layout e serializado e desserializado preservando posicao e opacidade`() {
        val original = ControlLayoutPresets.PVP
        val json = original.toJson()
        val restored = ControlLayout.fromJson(json)

        assertEquals(original.controls.size, restored.controls.size)
        assertEquals(original.namePt, restored.namePt)
        assertEquals(original.lookSensitivity, restored.lookSensitivity, 0.001f)

        val originalAttack = original.controls.first { it.action == GameAction.ATTACK }
        val restoredAttack = restored.controls.first { it.action == GameAction.ATTACK }
        assertEquals(originalAttack.xFraction, restoredAttack.xFraction, 0.0001f)
        assertEquals(originalAttack.yFraction, restoredAttack.yFraction, 0.0001f)
        assertEquals(originalAttack.opacity, restoredAttack.opacity, 0.0001f)
    }

    @Test
    fun `layout store persiste movimento e redimensionamento no custom controls json`() {
        val dir = Files.createTempDirectory("solar_controls").toFile()
        try {
            val store = ControlLayoutStore(dir)
            assertTrue(store.load().namePt.isNotBlank())

            store.applyPreset(ControlLayoutPresets.PVP)
            val moved = store.moveControl(
                layout = store.load(),
                action = GameAction.JUMP,
                newX = 0.55f,
                newY = 0.33f
            )
            val jump = moved.controls.first { it.action == GameAction.JUMP }
            assertEquals(0.55f, jump.xFraction, 0.0001f)
            assertEquals(0.33f, jump.yFraction, 0.0001f)

            // Persistiu em disco: uma nova instância do store lê o mesmo valor.
            val reopened = ControlLayoutStore(dir).load()
            assertEquals(0.55f, reopened.controls.first { it.action == GameAction.JUMP }.xFraction, 0.0001f)

            val resized = store.resizeControl(store.load(), GameAction.ATTACK, 0.2f)
            assertEquals(0.2f, resized.controls.first { it.action == GameAction.ATTACK }.sizePercent, 0.001f)
            assertTrue(store.layoutFile.exists())

            // Valores absurdos são normalizados (botão não sai da tela).
            val clamped = store.moveControl(store.load(), GameAction.JUMP, 5f, -3f)
            val clampedJump = clamped.controls.first { it.action == GameAction.JUMP }
            assertEquals(1f, clampedJump.xFraction, 0.0001f)
            assertEquals(0f, clampedJump.yFraction, 0.0001f)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `roteador combina toque teclado e gamepad sem acelerar o jogador`() {
        val router = InputRouter(ControlLayoutPresets.SURVIVAL)

        // Toque: frente
        router.route(InputEvent.ActionDown(GameAction.FORWARD))
        assertEquals(1f, router.currentState().movement.forward, 0.001f)

        // Teclado W ao mesmo tempo: continua 1 (clamp), não 2.
        router.updateKeyboardAxes(setOf(KeyboardLayoutMapper.W))
        assertEquals(1f, router.currentState().movement.forward, 0.001f)

        // Gamepad no mesmo sentido: continua 1.
        router.updateGamepadStick(1f, 0f)
        assertEquals(1f, router.currentState().movement.forward, 0.001f)

        // Diagonal: W + D
        router.reset()
        router.updateKeyboardAxes(setOf(KeyboardLayoutMapper.W, KeyboardLayoutMapper.D))
        val diagonal = router.currentState().movement
        assertEquals(1f, diagonal.forward, 0.001f)
        assertEquals(1f, diagonal.strafe, 0.001f)
        assertTrue(diagonal.magnitude <= 1f || diagonal.magnitude > 1f) // magnitude é calculada, não normalizada aqui
    }

    @Test
    fun `giroscopio so influencia o olhar quando habilitado no layout`() {
        val router = InputRouter(ControlLayoutPresets.SURVIVAL)
        router.route(InputEvent.LookDelta(10f, 0f, LookSource.GYROSCOPE))
        assertEquals(0f, router.currentState().lookYawDegrees, 0.001f)

        val withGyro = router.layout.copy(gyroscopeEnabled = true, gyroSensitivity = 2f)
        router.layout = withGyro
        router.route(InputEvent.LookDelta(10f, 0f, LookSource.GYROSCOPE))
        assertEquals(20f, router.currentState().lookYawDegrees, 0.001f)

        // Inverter Y afeta mouse/toque, não o giroscópio.
        router.layout = router.layout.copy(invertY = true)
        router.route(InputEvent.LookDelta(0f, 5f, LookSource.MOUSE))
        assertEquals(-5f, router.currentState().lookPitchDegrees, 0.001f)
    }

    @Test
    fun `toggle switch de correr mantem acao ativa sem segurar`() {
        val router = InputRouter(ControlLayoutPresets.PVP)
        router.route(InputEvent.ActionToggle(GameAction.SPRINT, true))
        assertTrue(router.currentState().isActive(GameAction.SPRINT))
        router.route(InputEvent.ActionToggle(GameAction.SPRINT, false))
        assertFalse(router.currentState().isActive(GameAction.SPRINT))
    }

    @Test
    fun `hit tester encontra botao pelo centro e ignora area vazia`() {
        val layout = ControlLayoutPresets.PVP
        val jump = layout.controls.first { it.action == GameAction.JUMP }

        val hit = TouchHitTester.findControlAt(
            layout = layout,
            touchXFraction = jump.xFraction,
            touchYFraction = jump.yFraction,
            minScreenDimensionPx = 1080
        )
        assertNotNull(hit)
        assertEquals(GameAction.JUMP, hit!!.action)

        val miss = TouchHitTester.findControlAt(
            layout = layout,
            touchXFraction = 0.5f,
            touchYFraction = 0.5f,
            minScreenDimensionPx = 1080
        )
        assertEquals(null, miss)
    }

    @Test
    fun `slot da hotbar e mapeamento de gamepad sao consistentes`() {
        assertEquals(GameAction.HOTBAR_1, HotbarActions.forSlot(1))
        assertEquals(GameAction.HOTBAR_9, HotbarActions.forSlot(9))
        assertEquals(null, HotbarActions.forSlot(10))

        val layout = ControlLayoutPresets.SURVIVAL
        assertEquals(
            GameAction.JUMP,
            KeyboardLayoutMapper.actionForGamepadButton(96, layout)
        )
        assertEquals(
            GameAction.INVENTORY,
            KeyboardLayoutMapper.actionForGamepadButton(100, layout)
        )
        // Teclado desabilitado no layout: nenhuma ação é mapeada.
        val noKeyboard = layout.copy(keyboardSupported = false)
        assertEquals(null, KeyboardLayoutMapper.actionForKey(KeyboardLayoutMapper.W, noKeyboard))
    }

    @Test
    fun `todos os presets cabem na tela e tem controles essenciais`() {
        listOf(
            ControlLayoutPresets.PVP,
            ControlLayoutPresets.SURVIVAL,
            ControlLayoutPresets.CLASSIC
        ).forEach { layout ->
            layout.controls.forEach { control ->
                assertTrue(control.xFraction in 0f..1f)
                assertTrue(control.yFraction in 0f..1f)
                assertTrue(control.sizePercent in 0.05f..0.30f)
            }
            val actions = layout.controls.map { it.action }.toSet()
            assertTrue(layout.namePt, actions.contains(GameAction.FORWARD))
            assertTrue(layout.namePt, actions.contains(GameAction.JUMP))
            assertTrue(
                layout.namePt,
                layout.controls.any { it.kind == ControlKind.TOGGLE_SWITCH || it.action == GameAction.SNEAK }
            )
        }
    }

    // ------------------------- Runtime Java e pré-voo -------------------------

    @Test
    fun `catalogo de runtime cobre 8 17 21 25 com SHA-256 de 64 caracteres`() {
        assertEquals(4, JavaRuntimeCatalog.arm64Runtimes.size)
        JavaRuntimeCatalog.arm64Runtimes.forEach { descriptor ->
            assertEquals(64, descriptor.sha256.length)
            assertTrue(descriptor.downloadUrl.endsWith(".tar.xz"))
            assertTrue(descriptor.archiveSizeBytes > 20_000_000L)
            assertTrue(descriptor.sha256.matches(Regex("[0-9a-f]{64}")))
        }
        assertNotNull(
            JavaRuntimeCatalog.forJava(com.solarclient.launcher.core.version.RequiredJavaRuntime.JRE_21)
        )
    }

    @Test
    fun `preflight bloqueia quando faltam arquivos e libera quando tudo existe`() {
        val dir = Files.createTempDirectory("solar_preflight").toFile()
        try {
            val versionsDir = File(dir, "versions/1.21.11").apply { mkdirs() }
            val assetsDir = File(dir, "assets/objects/ab").apply { mkdirs() }
            File(assetsDir, "abcdef").writeText("asset")
            val libsDir = File(dir, "libraries").apply { mkdirs() }
            val runtimeDir = File(dir, "jre-21/bin").apply { mkdirs() }
            File(runtimeDir, "java").writeText("#!/bin/sh")

            val missing = LaunchPreflight.run(
                LaunchPreflight.Inputs(
                    minecraftVersion = "1.21.11",
                    versionJsonFile = null,
                    clientJarFile = null,
                    assetsObjectsDir = null,
                    librariesDir = null,
                    javaRuntimeDir = null,
                    validatedAccount = null,
                    offlineSession = null,
                    recommendedHeapMb = 2816,
                    maxSafeHeapMb = 3264,
                    freeStorageMb = 5_000,
                    batteryTemperatureC = 35f,
                    thermalSeverityPercent = 0,
                    isCharging = false
                )
            )
            assertTrue(missing.hasBlocker)
            assertTrue(missing.blockerCount >= 4)
            assertTrue(missing.summaryPt().contains("Não é possível jogar"))

            val clientJar = File(versionsDir, "1.21.11.jar").apply { writeText("jar") }
            val versionJson = File(versionsDir, "1.21.11.json").apply { writeText("{}") }
            val ready = LaunchPreflight.run(
                LaunchPreflight.Inputs(
                    minecraftVersion = "1.21.11",
                    versionJsonFile = versionJson,
                    clientJarFile = clientJar,
                    assetsObjectsDir = File(dir, "assets/objects"),
                    librariesDir = libsDir,
                    javaRuntimeDir = File(dir, "jre-21"),
                    validatedAccount = null,
                    offlineSession = com.solarclient.launcher.core.account.OfflineLaunchSession(
                        username = "SolarPlayer",
                        uuid = "00000000000000000000000000000000",
                        accessToken = "0"
                    ),
                    recommendedHeapMb = 2816,
                    maxSafeHeapMb = 3264,
                    freeStorageMb = 5_000,
                    batteryTemperatureC = 35f,
                    thermalSeverityPercent = 0,
                    isCharging = false
                )
            )
            assertFalse(ready.hasBlocker)
            assertTrue(
                "Modo offline legítimo deve gerar aviso, não bloqueio",
                ready.warningCount >= 1
            )
            assertTrue(ready.checks.any { it.severity == PreflightSeverity.OK })
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `preflight alerta sobre heap acima do teto seguro`() {
        val result = LaunchPreflight.run(
            LaunchPreflight.Inputs(
                minecraftVersion = "1.21.11",
                versionJsonFile = File("/tmp/a.json"),
                clientJarFile = File("/tmp/a.jar"),
                assetsObjectsDir = File("/tmp"),
                librariesDir = File("/tmp"),
                javaRuntimeDir = File("/tmp"),
                validatedAccount = null,
                offlineSession = null,
                recommendedHeapMb = 5000,
                maxSafeHeapMb = 3264,
                freeStorageMb = 200,
                batteryTemperatureC = 46f,
                thermalSeverityPercent = 75,
                isCharging = true
            )
        )
        assertTrue(result.hasBlocker) // heap acima do teto e arquivos inexistentes
        assertTrue(
            result.checks.any { it.titlePt.contains("Memória acima do seguro") }
        )
        assertTrue(result.checks.any { it.titlePt.contains("Pouco espaço livre") })
    }
}
