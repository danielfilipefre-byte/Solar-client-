package com.solarclient.launcher.core.io

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

/**
 * Escrita de arquivo **atômica** e utilitários de snapshot de integridade.
 *
 * Por que isso existe (correção de auditoria da Etapa 4A):
 *  - `File.writeText()` trunca o arquivo antes de escrever. Se o app for morto
 *    (bateria, ANR, LMK, force stop) no meio, sobra um JSON truncado e a instância
 *    inteira "desaparece" do launcher, ou o `options.txt` fica ilegível e o
 *    Minecraft reseta todas as preferências do jogador.
 *  - Solução clássica: escrever em `<arquivo>.tmp`, `fsync`, e só então
 *    renomear. `rename(2)` dentro do mesmo sistema de arquivos é atômico:
 *    ou o arquivo antigo inteiro existe, ou o novo inteiro existe.
 */
object AtomicFiles {

    const val TMP_SUFFIX = ".tmp"

    /**
     * Escreve [content] em [targetFile] de forma atômica.
     * Cria o diretório pai se necessário. Em caso de erro, remove o `.tmp`.
     */
    fun writeBytes(targetFile: File, content: ByteArray) {
        val parent = targetFile.parentFile
        if (parent != null && !parent.exists()) parent.mkdirs()

        val tempFile = File(parent, targetFile.name + TMP_SUFFIX)
        try {
            FileOutputStream(tempFile).use { out ->
                out.write(content)
                out.flush()
                out.fd.sync()
            }
            if (!tryAtomicMove(tempFile, targetFile)) {
                throw IOException("Não foi possível finalizar a gravação de ${targetFile.name}")
            }
        } catch (t: Throwable) {
            tempFile.delete()
            throw t
        }
    }

    /** Escreve texto UTF-8 de forma atômica. */
    fun writeText(targetFile: File, content: String) {
        writeBytes(targetFile, content.toByteArray(Charsets.UTF_8))
    }

    /** Lê texto UTF-8 com fallback seguro: retorna `null` se não existir ou estiver ilegível. */
    fun readTextOrNull(targetFile: File): String? {
        if (!targetFile.exists() || !targetFile.isFile) return null
        return runCatching { targetFile.readText(Charsets.UTF_8) }.getOrNull()
    }

    /** Copia um stream para o destino de forma atômica (usado por extração e downloads). */
    fun copyAtomically(targetFile: File, source: InputStream) {
        val parent = targetFile.parentFile
        if (parent != null && !parent.exists()) parent.mkdirs()
        val tempFile = File(parent, targetFile.name + TMP_SUFFIX)
        try {
            FileOutputStream(tempFile).use { out ->
                source.copyTo(out, bufferSize = 64 * 1024)
                out.flush()
                out.fd.sync()
            }
            if (!tryAtomicMove(tempFile, targetFile)) {
                throw IOException("Não foi possível finalizar a cópia de ${targetFile.name}")
            }
        } catch (t: Throwable) {
            tempFile.delete()
            throw t
        }
    }

    /** Remove `.tmp` órfãos deixados por uma execução anterior interrompida. */
    fun cleanOrphanTempFiles(directory: File): Int {
        if (!directory.isDirectory) return 0
        var removed = 0
        directory.listFiles()?.forEach { child ->
            if (child.isFile && child.name.endsWith(TMP_SUFFIX)) {
                if (child.delete()) removed++
            } else if (child.isDirectory) {
                removed += cleanOrphanTempFiles(child)
            }
        }
        return removed
    }

    private fun tryAtomicMove(from: File, to: File): Boolean {
        return try {
            Files.move(
                from.toPath(),
                to.toPath(),
                StandardCopyOption.REPLACE_EXISTING,
                StandardCopyOption.ATOMIC_MOVE
            )
            true
        } catch (_: AtomicMoveNotSupportedException) {
            // Alguns sistemas de arquivos (ex.: FUSE/SD externo) não suportam ATOMIC_MOVE.
            runCatching {
                Files.move(from.toPath(), to.toPath(), StandardCopyOption.REPLACE_EXISTING)
                true
            }.getOrDefault(false)
        } catch (_: Throwable) {
            false
        }
    }
}

/**
 * Snapshot de integridade barato: tamanho + SHA-1 calculado em streaming.
 *
 * Usado para decidir se um arquivo já está instalado **sem baixar de novo**.
 * A comparação inclui o tamanho para responder "mudou?" em O(1) na maioria dos
 * casos (só calcula SHA-1 quando o tamanho já coincide).
 */
data class FileFingerprint(val sizeBytes: Long, val sha1Hex: String) {

    companion object {

        fun of(file: File): FileFingerprint? {
            if (!file.exists() || !file.isFile) return null
            val digest = MessageDigest.getInstance("SHA-1")
            file.inputStream().use { input ->
                val buffer = ByteArray(32 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    digest.update(buffer, 0, read)
                }
            }
            return FileFingerprint(file.length(), digest.digest().toHex())
        }

        /** `true` se [file] já tem exatamente o tamanho e o SHA-1 esperados. */
        fun matches(file: File, expectedSha1: String, expectedSize: Long? = null): Boolean {
            if (!file.exists() || !file.isFile) return false
            if (expectedSize != null && expectedSize > 0 && file.length() != expectedSize) return false
            val actual = of(file) ?: return false
            return actual.sha1Hex.equals(expectedSha1.trim(), ignoreCase = true)
        }
    }
}

internal fun ByteArray.toHex(): String {
    val hexChars = "0123456789abcdef"
    val out = CharArray(size * 2)
    for (i in indices) {
        val v = this[i].toInt() and 0xFF
        out[i * 2] = hexChars[v ushr 4]
        out[i * 2 + 1] = hexChars[v and 0x0F]
    }
    return String(out)
}
