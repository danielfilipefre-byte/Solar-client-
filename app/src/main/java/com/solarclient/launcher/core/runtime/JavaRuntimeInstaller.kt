package com.solarclient.launcher.core.runtime

import com.solarclient.launcher.core.version.RequiredJavaRuntime
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.xz.XZCompressorInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

/**
 * Descritor de um runtime Java oficial para Android.
 *
 * Todos os downloads vêm do projeto **AngelAuraMC OpenJDK builds** (GPL-2.0-with-Classpath-exception),
 * que é a fonte usada por Amethyst/Pojav/Zalith. Nada é embutido no APK nem no Git:
 * o `.tar.xz` (~27–38 MB) é baixado na primeira execução e verificado por SHA-256.
 */
data class JavaRuntimeDescriptor(
    val java: RequiredJavaRuntime,
    val downloadUrl: String,
    val sha256: String,
    val archiveSizeBytes: Long,
    val unpackedEstimateBytes: Long,
    /** Caminho relativo do executável `java` dentro da raiz extraída. */
    val javaExecutableRelativePath: String = "bin/java"
)

object JavaRuntimeCatalog {

    private const val BASE =
        "https://github.com/AngelAuraMC/angelauramc-openjdk-build/releases/download"

    /**
     * Digests oficiais conferidos na Etapa 4 (metadados das releases `download_jreX`).
     * Os tamanhos são os do asset `.tar.xz` para `arm64` (Android).
     */
    val arm64Runtimes: List<JavaRuntimeDescriptor> = listOf(
        JavaRuntimeDescriptor(
            java = RequiredJavaRuntime.JRE_8,
            downloadUrl = "$BASE/download_jre8/jre8-android-arm64.tar.xz",
            sha256 = "9a59124d9791957d55c68be664ab76831f336cf2e1e1cd4414220c6fdbf0e06d",
            archiveSizeBytes = 28_026_736L,
            unpackedEstimateBytes = 95L * 1024 * 1024
        ),
        JavaRuntimeDescriptor(
            java = RequiredJavaRuntime.JRE_17,
            downloadUrl = "$BASE/download_jre17/jre17-android-arm64.tar.xz",
            sha256 = "e162c860fe05ee4a4e4af7606437419879f6c748386a7b09fa77d10db6a64091",
            archiveSizeBytes = 26_900_804L,
            unpackedEstimateBytes = 92L * 1024 * 1024
        ),
        JavaRuntimeDescriptor(
            java = RequiredJavaRuntime.JRE_21,
            downloadUrl = "$BASE/download_jre21/jre21-android-arm64.tar.xz",
            sha256 = "8d41ec401ee59f7722df60ed991f81ad146e130452804bfdd8a05d3436f7bbfe",
            archiveSizeBytes = 28_675_516L,
            unpackedEstimateBytes = 98L * 1024 * 1024
        ),
        JavaRuntimeDescriptor(
            java = RequiredJavaRuntime.JRE_25,
            downloadUrl = "$BASE/download_jre25/jre25-android-arm64.tar.xz",
            sha256 = "d3eb7afe2240c26728a1bb440502c5f18ac3883e932d202dd7f0c9bcbbce4c37",
            archiveSizeBytes = 38_031_580L,
            unpackedEstimateBytes = 128L * 1024 * 1024
        )
    )

    fun forJava(java: RequiredJavaRuntime): JavaRuntimeDescriptor? =
        arm64Runtimes.firstOrNull { it.java == java }
}

sealed class RuntimeInstallResult {
    data class AlreadyInstalled(val javaExecutable: File) : RuntimeInstallResult()
    data class Installed(
        val javaExecutable: File,
        val extractedEntries: Int,
        val symlinksCreated: Int,
        val elapsedMillis: Long
    ) : RuntimeInstallResult()

    data class Failure(val messagePt: String) : RuntimeInstallResult()
}

/**
 * Instala um runtime Java ARM64 a partir de `.tar.xz`.
 *
 * Por que não dá para "só descompactar": o Android **não** tem o binário `tar`, e o
 * `ZipInputStream` não lê `xz`. Por isso usamos `commons-compress` + `org.tukaani:xz`
 * (Apache-2.0 / Public Domain), que funcionam em Kotlin/Java puro.
 *
 * Cuidados de segurança implementados:
 *  - **SHA-256 obrigatório antes de extrair**: um `.tar.xz` adulterado nunca é aberto.
 *  - **Path traversal guard**: entradas com `..` ou caminho absoluto são rejeitadas
 *    (`TarArchiveEntry.isDirectory` + canonical path dentro da raiz).
 *  - **Symlinks**: recriados via `Files.createSymbolicLink` apontando para dentro da raiz
 *    (nunca para fora) — o JRE do Android depende de `bin/java -> ../lib/...`.
 *  - **Bits de execução**: `chmod 755` no executável e nas libs `.so`, senão a JVM não sobe.
 *  - **Extração em diretório temporário + rename final**: se cair no meio, não sobra
 *    runtime "meio instalado" que o app acredita estar pronto.
 */
class JavaRuntimeInstaller(
    private val runtimeRootDir: File,
    private val downloadToFile: (url: String, destination: File) -> Unit
) {

    companion object {
        const val RUNTIME_MARKER_FILE = ".solar_runtime_ok"
        private const val MAX_ENTRIES = 20_000
        private const val MAX_TOTAL_BYTES = 400L * 1024 * 1024
    }

    fun runtimeDirectoryFor(java: RequiredJavaRuntime): File =
        File(runtimeRootDir, "jre-${java.majorVersion}")

    fun isInstalled(java: RequiredJavaRuntime): Boolean {
        val dir = runtimeDirectoryFor(java)
        return File(dir, RUNTIME_MARKER_FILE).exists() && resolveJavaExecutable(dir).exists()
    }

    fun install(descriptor: JavaRuntimeDescriptor): RuntimeInstallResult {
        if (isInstalled(descriptor.java)) {
            return RuntimeInstallResult.AlreadyInstalled(
                resolveJavaExecutable(runtimeDirectoryFor(descriptor.java))
            )
        }

        val startedAt = System.nanoTime()
        val finalDir = runtimeDirectoryFor(descriptor.java)
        val stagingDir = File(runtimeRootDir, "jre-${descriptor.java.majorVersion}-staging")
        val archiveFile = File(runtimeRootDir, "downloads/jre-${descriptor.java.majorVersion}.tar.xz")

        return try {
            runtimeRootDir.mkdirs()
            archiveFile.parentFile?.mkdirs()

            // 1) Download (o chamador já usa retomada HTTP Range).
            downloadToFile(descriptor.downloadUrl, archiveFile)

            // 2) Verificação SHA-256 obrigatória ANTES de abrir o arquivo.
            val actual = sha256Hex(archiveFile)
            if (!actual.equals(descriptor.sha256, ignoreCase = true)) {
                archiveFile.delete()
                return RuntimeInstallResult.Failure(
                    "O arquivo do Java ${descriptor.java.majorVersion} chegou corrompido " +
                        "(SHA-256 diferente do oficial). Tente baixar novamente com Wi-Fi."
                )
            }

            // 3) Extração segura em diretório de staging.
            if (stagingDir.exists()) stagingDir.deleteRecursively()
            stagingDir.mkdirs()
            val stats = extractTarXz(archiveFile, stagingDir)

            // 4) Marca de sucesso e promoção atômica.
            File(stagingDir, RUNTIME_MARKER_FILE).writeText(
                buildString {
                    appendLine("java=${descriptor.java.majorVersion}")
                    appendLine("sha256=${descriptor.sha256}")
                    appendLine("entries=${stats.entries}")
                    appendLine("installedAtEpochSec=${System.currentTimeMillis() / 1000}")
                }
            )

            if (finalDir.exists()) finalDir.deleteRecursively()
            if (!stagingDir.renameTo(finalDir)) {
                stagingDir.copyRecursively(finalDir, overwrite = true)
                stagingDir.deleteRecursively()
            }

            val javaExe = resolveJavaExecutable(finalDir)
            if (!javaExe.exists()) {
                return RuntimeInstallResult.Failure(
                    "O Java ${descriptor.java.majorVersion} foi extraído, mas o executável " +
                        "`bin/java` não foi encontrado no pacote oficial."
                )
            }
            makeExecutable(javaExe)
            archiveFile.delete()

            RuntimeInstallResult.Installed(
                javaExecutable = javaExe,
                extractedEntries = stats.entries,
                symlinksCreated = stats.symlinks,
                elapsedMillis = (System.nanoTime() - startedAt) / 1_000_000
            )
        } catch (t: Throwable) {
            stagingDir.deleteRecursively()
            RuntimeInstallResult.Failure(
                "Falha ao instalar o Java ${descriptor.java.majorVersion}: " +
                    (t.message ?: "erro desconhecido") + ". Verifique o espaço livre no aparelho."
            )
        }
    }

    fun resolveJavaExecutable(runtimeDir: File): File =
        File(runtimeDir, "bin/java").takeIf { it.exists() } ?: File(runtimeDir, "jre/bin/java")

    internal data class ExtractionStats(val entries: Int, val symlinks: Int)

    internal fun extractTarXz(archive: File, destination: File): ExtractionStats {
        var entries = 0
        var symlinks = 0
        var totalBytes = 0L
        val rootCanonical = destination.canonicalFile

        XZCompressorInputStream(archive.inputStream().buffered(64 * 1024)).use { xz ->
            TarArchiveInputStream(xz).use { tar ->
                while (true) {
                    val entry: TarArchiveEntry = tar.nextEntry ?: break
                    entries++
                    if (entries > MAX_ENTRIES) throw IOException("Arquivo com entradas demais.")

                    val target = File(destination, entry.name)
                    val canonicalTarget = target.canonicalFile
                    // Guarda contra path traversal (`../../etc/passwd`).
                    if (!canonicalTarget.path.startsWith(rootCanonical.path)) {
                        throw SecurityException("Entrada suspeita no pacote: ${entry.name}")
                    }

                    when {
                        entry.isSymbolicLink -> {
                            val linkTarget = entry.linkName
                            // Só aceita links relativos e que resolvam DENTRO da raiz.
                            if (linkTarget.startsWith("/")) {
                                throw SecurityException("Symlink absoluto recusado: $linkTarget")
                            }
                            val resolvedLink = File(target.parentFile, linkTarget).canonicalFile
                            if (!resolvedLink.path.startsWith(rootCanonical.path)) {
                                throw SecurityException("Symlink para fora da raiz: $linkTarget")
                            }
                            target.parentFile?.mkdirs()
                            if (target.exists()) target.delete()
                            Files.createSymbolicLink(target.toPath(), File(linkTarget).toPath())
                            symlinks++
                        }

                        entry.isDirectory -> target.mkdirs()

                        entry.isFile -> {
                            target.parentFile?.mkdirs()
                            val copied = tar.copyTo(target.outputStream(), bufferSize = 64 * 1024)
                            totalBytes += copied
                            if (totalBytes > MAX_TOTAL_BYTES) {
                                throw IOException("Pacote maior que o limite de segurança.")
                            }
                            applyEntryPermissions(target, entry.mode)
                        }

                        else -> Unit // dispositivos/fifos não interessam
                    }
                }
            }
        }
        return ExtractionStats(entries = entries, symlinks = symlinks)
    }

    /** Aplica a permissão do tar preservando o bit de dono (`0o100` = executável). */
    private fun applyEntryPermissions(file: File, mode: Int) {
        val ownerExecutable = (mode and 0x40) != 0     // 0o100
        val anyExecutable = (mode and 0x1) != 0        // 0o001
        val isLibrary = file.name.endsWith(".so") || file.path.contains("/lib/")
        val shouldExecute = ownerExecutable || anyExecutable || file.name == "java" || isLibrary

        file.setReadable(true, false)
        file.setWritable(false, false)
        file.setExecutable(shouldExecute, false)
    }

    private fun makeExecutable(file: File) {
        file.setExecutable(true, false)
        file.setReadable(true, false)
    }

    private fun sha256Hex(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input: InputStream ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                digest.update(buffer, 0, read)
            }
        }
        val bytes = digest.digest()
        val hex = CharArray(bytes.size * 2)
        val alphabet = "0123456789abcdef"
        for (i in bytes.indices) {
            val v = bytes[i].toInt() and 0xFF
            hex[i * 2] = alphabet[v ushr 4]
            hex[i * 2 + 1] = alphabet[v and 0x0F]
        }
        return String(hex)
    }
}

/** Utilidade para mover arquivos com fallback (usada por testes e instalação). */
internal fun File.moveTo(destination: File): Boolean {
    destination.parentFile?.mkdirs()
    return runCatching {
        Files.move(
            toPath(),
            destination.toPath(),
            StandardCopyOption.REPLACE_EXISTING
        )
        true
    }.getOrElse {
        copyRecursively(destination, overwrite = true) && deleteRecursively()
    }
}
