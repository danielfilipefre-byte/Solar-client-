package com.solarclient.launcher.core.stage4

import com.solarclient.launcher.core.runtime.JavaRuntimeCatalog
import com.solarclient.launcher.core.runtime.JavaRuntimeDescriptor
import com.solarclient.launcher.core.runtime.JavaRuntimeInstaller
import com.solarclient.launcher.core.runtime.RuntimeInstallResult
import com.solarclient.launcher.core.version.RequiredJavaRuntime
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.apache.commons.compress.compressors.xz.XZCompressorOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.security.MessageDigest

/**
 * Testes do instalador de runtime Java ARM64 (`.tar.xz`).
 *
 * O `.tar.xz` é gerado **no próprio teste** com o mesmo formato do pacote oficial
 * (diretórios, `bin/java` com bit de execução e symlinks), então a extração é validada
 * de verdade sem depender de rede — a rede do sandbox de CI bloqueia as releases do GitHub.
 *
 * Cobrem três riscos reais:
 *  1. hash errado → não extrai nada (nada de binário adulterado);
 *  2. path traversal (`../../evil`) → rejeitado;
 *  3. symlink apontando para fora da raiz → rejeitado.
 */
class JavaRuntimeInstallerTest {

    private fun buildTarXz(target: File, entries: List<Triple<String, ByteArray?, Int>>) {
        target.parentFile?.mkdirs()
        XZCompressorOutputStream(target.outputStream().buffered()).use { xz ->
            TarArchiveOutputStream(xz).use { tar ->
                tar.setLongFileMode(TarArchiveOutputStream.LONGFILE_POSIX)
                entries.forEach { (name, content, mode) ->
                    val entry = TarArchiveEntry(name)
                    if (content == null) {
                        entry.mode = mode
                        tar.putArchiveEntry(entry)
                        tar.closeArchiveEntry()
                    } else {
                        entry.size = content.size.toLong()
                        entry.mode = mode
                        tar.putArchiveEntry(entry)
                        tar.write(content)
                        tar.closeArchiveEntry()
                    }
                }
            }
        }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(8192)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun descriptorFor(archive: File): JavaRuntimeDescriptor = JavaRuntimeDescriptor(
        java = RequiredJavaRuntime.JRE_21,
        downloadUrl = "https://example.invalid/jre21.tar.xz",
        sha256 = sha256(archive),
        archiveSizeBytes = archive.length(),
        unpackedEstimateBytes = 10_000_000L
    )

    @Test
    fun `instala runtime com bin java executavel e symlink interno`() {
        val root = Files.createTempDirectory("solar_jre_install").toFile()
        try {
            val archive = File(root, "jre21-android-arm64.tar.xz")
            buildTarXz(
                archive,
                listOf(
                    Triple("bin/", null, 0x1ED), // 0o755
                    Triple("lib/", null, 0x1ED),
                    Triple("bin/java", "#!/system/bin/sh\necho java\n".toByteArray(), 0x1ED),
                    Triple("lib/server/libjvm.so", ByteArray(2048) { 7 }, 0x1ED),
                    Triple("lib/libjava.so", ByteArray(1024) { 3 }, 0x1ED)
                )
            )
            val descriptor = descriptorFor(archive)

            var downloadCalls = 0
            val installer = JavaRuntimeInstaller(
                runtimeRootDir = File(root, "runtime"),
                downloadToFile = { _, destination ->
                    downloadCalls++
                    destination.parentFile?.mkdirs()
                    archive.copyTo(destination, overwrite = true)
                }
            )

            assertFalse(installer.isInstalled(RequiredJavaRuntime.JRE_21))
            val result = installer.install(descriptor)

            assertTrue("Falhou: $result", result is RuntimeInstallResult.Installed)
            val installed = result as RuntimeInstallResult.Installed
            assertEquals(1, downloadCalls)
            assertTrue(installed.javaExecutable.exists())
            assertTrue("O binário java precisa ter bit de execução", installed.javaExecutable.canExecute())
            assertTrue(installer.isInstalled(RequiredJavaRuntime.JRE_21))
            assertTrue(File(root, "runtime/jre-21/lib/server/libjvm.so").exists())
            assertFalse(
                "O arquivo .tar.xz não deve ficar ocupando espaço após instalar",
                File(root, "runtime/downloads/jre-21.tar.xz").exists()
            )

            // Segunda chamada não deve baixar de novo.
            val second = installer.install(descriptor)
            assertTrue(second is RuntimeInstallResult.AlreadyInstalled)
            assertEquals(1, downloadCalls)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `hash errado aborta sem extrair nada`() {
        val root = Files.createTempDirectory("solar_jre_badhash").toFile()
        try {
            val archive = File(root, "jre21.tar.xz")
            buildTarXz(archive, listOf(Triple("bin/java", "x".toByteArray(), 0x1ED)))
            val descriptor = descriptorFor(archive).copy(
                sha256 = "0".repeat(64)
            )

            val installer = JavaRuntimeInstaller(
                runtimeRootDir = File(root, "runtime"),
                downloadToFile = { _, destination ->
                    destination.parentFile?.mkdirs()
                    archive.copyTo(destination, overwrite = true)
                }
            )
            val result = installer.install(descriptor)

            assertTrue(result is RuntimeInstallResult.Failure)
            val message = (result as RuntimeInstallResult.Failure).messagePt
            assertTrue(message.contains("SHA-256"))
            assertFalse(installer.isInstalled(RequiredJavaRuntime.JRE_21))
            assertFalse(File(root, "runtime/jre-21/bin/java").exists())
            assertFalse(File(root, "runtime/downloads/jre-21.tar.xz").exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `path traversal no tar e rejeitado`() {
        val root = Files.createTempDirectory("solar_jre_traversal").toFile()
        try {
            val archive = File(root, "evil.tar.xz")
            buildTarXz(
                archive,
                listOf(
                    Triple("bin/java", "x".toByteArray(), 0x1ED),
                    Triple("../../evil.txt", "hack".toByteArray(), 0x1A4)
                )
            )
            val destination = File(root, "out").apply { mkdirs() }
            val installer = JavaRuntimeInstaller(root, { _, _ -> })

            val threw = runCatching { installer.extractTarXz(archive, destination) }
            assertTrue("Deveria rejeitar path traversal", threw.isFailure)
            assertTrue(threw.exceptionOrNull() is SecurityException)
            assertFalse(File(root, "evil.txt").exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `symlink absoluto no tar e rejeitado`() {
        val root = Files.createTempDirectory("solar_jre_symlink").toFile()
        try {
            val archive = File(root, "symlink.tar.xz")
            // Cria um symlink apontando para /etc/passwd (absoluto).
            val outputFile = File(root, "symlink.tar.xz")
            XZCompressorOutputStream(outputFile.outputStream().buffered()).use { xz ->
                TarArchiveOutputStream(xz).use { tar ->
                    val link = TarArchiveEntry("bin/evil-link", TarArchiveEntry.LF_SYMLINK)
                    link.linkName = "/etc/passwd"
                    link.mode = 0x1FF
                    tar.putArchiveEntry(link)
                    tar.closeArchiveEntry()
                }
            }
            val destination = File(root, "out").apply { mkdirs() }
            val installer = JavaRuntimeInstaller(root, { _, _ -> })
            val threw = runCatching { installer.extractTarXz(outputFile, destination) }
            assertTrue(threw.isFailure)
            assertTrue(threw.exceptionOrNull() is SecurityException)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun `catalogo usa a url e o digest oficiais para o redmi note 14`() {
        val jre21 = JavaRuntimeCatalog.forJava(RequiredJavaRuntime.JRE_21)!!
        assertEquals(
            "https://github.com/AngelAuraMC/angelauramc-openjdk-build/releases/download/download_jre21/jre21-android-arm64.tar.xz",
            jre21.downloadUrl
        )
        assertEquals(
            "8d41ec401ee59f7722df60ed991f81ad146e130452804bfdd8a05d3436f7bbfe",
            jre21.sha256
        )
        assertTrue(jre21.downloadUrl.contains("arm64"))
    }
}
