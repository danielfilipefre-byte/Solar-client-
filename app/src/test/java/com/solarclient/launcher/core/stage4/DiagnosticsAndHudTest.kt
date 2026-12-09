package com.solarclient.launcher.core.stage4

import com.solarclient.launcher.core.diagnostics.DiagnosticsLogCenter
import com.solarclient.launcher.core.diagnostics.LogLevel
import com.solarclient.launcher.core.diagnostics.PerformanceMonitor
import com.solarclient.launcher.core.diagnostics.PiiRedactor
import com.solarclient.launcher.core.diagnostics.PortugueseErrorTranslator
import com.solarclient.launcher.core.diagnostics.ThermalSnapshot
import com.solarclient.launcher.core.diagnostics.ThermalStatusTranslator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files

/**
 * Testes dos itens **obrigatórios** de diagnóstico da Etapa 4:
 *  - HUD com FPS e 1 % Low calculados corretamente;
 *  - filtro de PII (nenhum token/e-mail/UUID pode sair);
 *  - mensagens de erro em português com "o que aconteceu" e "o que fazer".
 */
class DiagnosticsAndHudTest {

    @Test
    fun `1 percent low usa a media dos piores frame times e nao o pior frame isolado`() {
        val monitor = PerformanceMonitor(capacity = 200)
        var timestamp = 0L
        monitor.recordFrame(timestamp)

        // 99 frames a 60 FPS (16.67 ms) e 1 frame travado de 100 ms.
        repeat(99) {
            timestamp += 16_666_667L
            monitor.recordFrame(timestamp)
        }
        timestamp += 100_000_000L
        monitor.recordFrame(timestamp)

        val stats = monitor.snapshot()
        assertEquals(100, stats.sampleCount)
        // Média puxada para ~17.5 ms -> entre 55 e 58 FPS.
        assertTrue("FPS médio inesperado: ${stats.fps}", stats.fps in 55f..58f)
        assertTrue("Frame mais lento deveria ser ~100 ms", stats.worstFrameMillis in 99f..101f)
        assertTrue(
            "1% Low (${stats.onePercentLowFps}) não pode ser maior que a média (${stats.fps})",
            stats.onePercentLowFps <= stats.fps
        )
        assertTrue(stats.jankPercent > 0f)
        assertTrue(stats.onePercentLowFps in 9f..11f)
    }

    @Test
    fun `monitor vazio devolve zeros em vez de NaN`() {
        val stats = PerformanceMonitor().snapshot()
        assertEquals(0, stats.sampleCount)
        assertEquals(0f, stats.fps, 0.001f)
        assertEquals(0f, stats.onePercentLowFps, 0.001f)
    }

    @Test
    fun `PII redactor remove tokens JWT bearer e-mails e UUIDs`() {
        val dirty = """
            accessToken=eyJhbGciOiJIUzI1NiJ9.eyJ4dWlkIjoiMjUzIn0.abc123-XYZ
            Refresh_Token: "M.R3_BAY.abcdef123456"
            Authorization: Bearer eyJ0eXAiOiJKV1QiLCJhbGciOiJSUzI1NiJ9.payload.sig
            Xbox: XBL3.0 x=1234567890;abcdefghij
            contato do jogador: fulano.silva@example.com
            Session ID is 069a79f4-44e9-4726-a5be-fca90e38aaf5
            uuid da conta 069a79f4-44e9-4726-a5be-fca90e38aaf5
            Client secret = "super-secreto-123"
        """.trimIndent()

        val clean = PiiRedactor.redact(dirty)

        assertFalse(clean.contains("eyJhbGciOiJIUzI1NiJ9"))
        assertFalse(clean.contains("M.R3_BAY"))
        assertFalse(clean.contains("abcdefghij"))
        assertFalse(clean.contains("fulano.silva@example.com"))
        assertFalse(clean.contains("069a79f4-44e9-4726-a5be-fca90e38aaf5"))
        assertFalse(clean.contains("super-secreto-123"))
        assertTrue(clean.contains(PiiRedactor.REDACTED))
        assertFalse(
            "Após a filtragem não pode restar segredo detectável",
            PiiRedactor.containsLikelySecret(clean)
        )
    }

    @Test
    fun `PII redactor preserva informacao tecnica util do log`() {
        val line = "[15:04:22] Java 21 arm64-v8a iniciado em 1200 ms (heap 2816 MB)"
        assertEquals(line, PiiRedactor.redactLine(line))
    }

    @Test
    fun `log center exporta diagnostico sem nenhum segredo e com cabecalho de ambiente`() {
        val dir = Files.createTempDirectory("solar_logs").toFile()
        try {
            val center = DiagnosticsLogCenter(dir)
            center.info("Auth", "accessToken=SECRET_TOKEN_123 salvo no cofre")
            center.error("Downloader", "falha ao baixar, jogador fulano@example.com")
            center.log(LogLevel.WARN, "Input", "Session ID is 069a79f4-44e9-4726-a5be-fca90e38aaf5")

            val report = center.buildDiagnosticReport(
                environmentLines = listOf(
                    "Aparelho: Xiaomi Redmi Note 14 4G",
                    "Android: 14 (SDK 34)",
                    "Perfil ativo: Equilibrado • Heap: 2816 MB"
                ),
                includeMemoryInfo = "Heap Java: 512/2816 MB"
            )

            assertTrue(report.contains("SOLAR CLIENT — DIAGNÓSTICO"))
            assertTrue(report.contains("Redmi Note 14 4G"))
            assertTrue(report.contains("Heap: 2816 MB"))
            assertFalse(report.contains("SECRET_TOKEN_123"))
            assertFalse(report.contains("fulano@example.com"))
            assertFalse(report.contains("069a79f4-44e9-4726-a5be-fca90e38aaf5"))
            assertFalse(PiiRedactor.containsLikelySecret(report))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `exportacao fisica grava arquivo txt somente leitura de diagnostico`() {
        val dir = Files.createTempDirectory("solar_logs_export").toFile()
        try {
            val center = DiagnosticsLogCenter(dir)
            center.info("Startup", "Solar Client iniciado")
            val file = center.exportDiagnosticReport(
                environmentLines = listOf("App: Solar 0.4.0-alpha"),
                includeMemoryInfo = "RAM: 1024 MB livres"
            )
            assertTrue(file.exists())
            assertTrue(file.name.startsWith("solar-diagnostico-"))
            assertTrue(file.name.endsWith(".txt"))
            assertTrue(file.readText(Charsets.UTF_8).contains("Solar Client iniciado"))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `tradutor converte erros tecnicos em portugues com o que fazer`() {
        val oom = PortugueseErrorTranslator.translate("java.lang.OutOfMemoryError: Java heap space")
        assertTrue(oom.titlePt.contains("sem memória"))
        assertTrue(oom.whatToDoPt.contains("Equilibrado"))
        assertEquals("SOLAR-MEM-001", oom.code)

        val gl = PortugueseErrorTranslator.translate("GL_INVALID_OPERATION from eglSwapBuffers")
        assertTrue(gl.titlePt.contains("driver gráfico"))

        val net = PortugueseErrorTranslator.translate("java.net.UnknownHostException: piston-meta.mojang.com")
        assertTrue(net.titlePt.contains("internet"))

        val native = PortugueseErrorTranslator.translate("dlopen failed: library \"liblwjgl.so\" not found")
        assertTrue(native.titlePt.contains("biblioteca nativa"))

        val unknown = PortugueseErrorTranslator.translate("algo completamente novo")
        assertEquals("SOLAR-UNKNOWN-999", unknown.code)
        assertTrue(PortugueseErrorTranslator.toUserMessage("OutOfMemory").contains("O que fazer:"))
    }

    @Test
    fun `temperatura nao inventada quando o Android esconde o sensor`() {
        val unavailable = ThermalSnapshot.UNAVAILABLE
        assertTrue(unavailable.isUnavailable)
        assertNull(unavailable.displayTemperatureC)
        assertTrue(unavailable.thermalStatusLabel.contains("Não informado"))

        val zoneOnly = ThermalSnapshot(
            batteryTemperatureC = 38.5f,
            thermalZoneMaxC = 45.2f,
            thermalStatusLabel = ThermalStatusTranslator.labelFor(2),
            throttlingSeverityPercent = ThermalStatusTranslator.severityPercentFor(2)
        )
        assertEquals(45.2f, zoneOnly.displayTemperatureC!!, 0.001f)
        assertTrue(zoneOnly.thermalStatusLabel.contains("Moderado"))
        assertEquals(45, zoneOnly.throttlingSeverityPercent)
    }
}
