package com.solarclient.launcher.core.stage4

import com.solarclient.launcher.core.io.AtomicFiles
import com.solarclient.launcher.core.io.FileFingerprint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/**
 * Testes das correções de auditoria da Etapa 4A.
 *
 * Cada teste corresponde a um achado real listado em `docs/BACKLOG.md`:
 *  - escritas não atômicas (instance.json / options.txt)
 *  - .tmp órfãos após crash
 *  - detecção de arquivo inválido por hash + tamanho
 */
class Stage4AuditFixesTest {

    private fun tempDir(): File = Files.createTempDirectory("solar_stage4_audit").toFile()

    @Test
    fun `AtomicFiles escreve o conteudo completo e nunca deixa arquivo pela metade`() {
        val dir = tempDir()
        try {
            val target = File(dir, "instance.json")
            target.writeText("{\"versao\":\"antiga\"}", Charsets.UTF_8)

            AtomicFiles.writeText(target, "{\"versao\":\"nova\",\"ok\":true}")

            assertEquals("{\"versao\":\"nova\",\"ok\":true}", target.readText(Charsets.UTF_8))
            assertFalse(
                "O arquivo temporário não pode sobreviver a uma escrita bem-sucedida",
                File(dir, "instance.json${AtomicFiles.TMP_SUFFIX}").exists()
            )
            assertEquals(0, AtomicFiles.cleanOrphanTempFiles(dir))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `AtomicFiles remove tmp orfao de execucao interrompida sem tocar no arquivo bom`() {
        val dir = tempDir()
        try {
            val good = File(dir, "options.txt")
            good.writeText("renderDistance:8\n", Charsets.UTF_8)
            val orphan = File(dir, "options.txt${AtomicFiles.TMP_SUFFIX}")
            orphan.writeText("renderDistance:1", Charsets.UTF_8)

            // Simula a abertura do app depois de um crash no meio de uma escrita.
            val removed = AtomicFiles.cleanOrphanTempFiles(dir)

            assertEquals(1, removed)
            assertFalse(orphan.exists())
            assertEquals("renderDistance:8\n", good.readText(Charsets.UTF_8))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `readTextOrNull nunca lanca excecao para arquivo ausente`() {
        val dir = tempDir()
        try {
            assertNull(AtomicFiles.readTextOrNull(File(dir, "nao-existe.json")))
            val broken = File(dir, "vazio.txt")
            broken.writeText("", Charsets.UTF_8)
            assertEquals("", AtomicFiles.readTextOrNull(broken))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `FileFingerprint detecta arquivo intacto e arquivo adulterado`() {
        val dir = tempDir()
        try {
            val payload = "Minecraft 1.21.11 — client.jar oficial".toByteArray(Charsets.UTF_8)
            val file = File(dir, "client.jar")
            file.writeBytes(payload)

            val fingerprint = FileFingerprint.of(file)
            assertNotNull(fingerprint)
            assertEquals(payload.size.toLong(), fingerprint!!.sizeBytes)
            assertTrue(
                FileFingerprint.matches(file, fingerprint.sha1Hex, payload.size.toLong())
            )

            // Tamanho diferente: rejeitado sem nem calcular hash.
            assertFalse(
                FileFingerprint.matches(file, fingerprint.sha1Hex, payload.size.toLong() + 1)
            )

            // Conteúdo adulterado (mesmo tamanho): rejeitado pelo hash.
            file.writeBytes(payload.reversedArray())
            assertEquals(payload.size.toLong(), file.length())
            assertFalse(
                FileFingerprint.matches(file, fingerprint.sha1Hex, payload.size.toLong())
            )
        } finally {
            dir.deleteRecursively()
        }
    }
}
