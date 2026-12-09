package com.solarclient.launcher.core.diagnostics

import com.solarclient.launcher.core.io.AtomicFiles
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class LogEntry(
    val epochMillis: Long,
    val level: LogLevel,
    val tag: String,
    val message: String
) {
    fun format(): String {
        val stamp = TIME_FORMAT.format(Date(epochMillis))
        return "$stamp ${level.label} [$tag] $message"
    }

    companion object {
        private val TIME_FORMAT = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)
    }
}

enum class LogLevel(val label: String) {
    DEBUG("D"),
    INFO("I"),
    WARN("W"),
    ERROR("E")
}

/**
 * Centro de Logs do Solar Client: buffer em memória + arquivo rotativo + exportação sem PII.
 *
 * Regras de projeto:
 *  - **Zero dados pessoais**: tudo passa por [PiiRedactor] **na entrada** (não só na saída).
 *  - **Rotativo**: no máximo `maxLogFileBytes` por arquivo e `maxRotatedFiles` arquivos.
 *  - **Exportação segura**: gera um `.txt` com cabeçalho de ambiente (versão do app,
 *    modelo do aparelho, versão do Android, perfil ativo) mas **sem** nome de conta,
 *    e-mail, UUID ou token. Se o filtro final detectar algo suspeito, a exportação falha
 *    em vez de vazar.
 */
class DiagnosticsLogCenter(
    private val diagnosticsDir: File,
    private val maxInMemoryLines: Int = 2_000,
    private val maxLogFileBytes: Long = 2L * 1024 * 1024,
    private val maxRotatedFiles: Int = 3
) {

    private val lock = Any()
    private val buffer = ArrayDeque<LogEntry>(maxInMemoryLines)

    val logFile: File
        get() = File(diagnosticsDir, "solar-client.log").apply { parentFile?.mkdirs() }

    fun debug(tag: String, message: String) = log(LogLevel.DEBUG, tag, message)

    fun info(tag: String, message: String) = log(LogLevel.INFO, tag, message)

    fun warn(tag: String, message: String) = log(LogLevel.WARN, tag, message)

    fun error(tag: String, message: String) = log(LogLevel.ERROR, tag, message)

    fun log(level: LogLevel, tag: String, message: String) {
        val safeMessage = PiiRedactor.redact(message)
        val entry = LogEntry(System.currentTimeMillis(), level, tag, safeMessage)
        synchronized(lock) {
            if (buffer.size >= maxInMemoryLines) buffer.removeFirst()
            buffer.addLast(entry)
            appendToFile(entry)
        }
    }

    /** Cópia das últimas [limit] linhas (seguras) para a tela de diagnóstico. */
    fun recentLines(limit: Int = 300): List<LogEntry> = synchronized(lock) {
        buffer.toList().takeLast(limit.coerceAtLeast(1))
    }

    fun recentText(limit: Int = 300): String = recentLines(limit).joinToString("\n") { it.format() }

    fun clear() {
        synchronized(lock) {
            buffer.clear()
            logFile.delete()
            rotatedFiles().forEach { it.delete() }
        }
    }

    /**
     * Monta o conteúdo do arquivo de diagnóstico **já filtrado**.
     * [environmentLines] deve conter apenas dados técnicos (sem conta/e-mail/UUID).
     */
    fun buildDiagnosticReport(
        environmentLines: List<String>,
        extraLogText: String = "",
        includeMemoryInfo: String = ""
    ): String {
        val header = buildString {
            appendLine("===== SOLAR CLIENT — DIAGNÓSTICO =====")
            appendLine("Gerado em: ${DATE_FORMAT.format(Date())}")
            appendLine()
            appendLine("--- Ambiente ---")
            environmentLines.forEach { appendLine(PiiRedactor.redactLine(it)) }
            appendLine()
            appendLine("--- Uso de memória ---")
            appendLine(PiiRedactor.redact(includeMemoryInfo).ifBlank { "Não disponível" })
            appendLine()
            appendLine("--- Últimas linhas do log do launcher ---")
            append(recentText(limit = 500))
            if (extraLogText.isNotBlank()) {
                appendLine()
                appendLine("--- Log do jogo (filtrado) ---")
                append(PiiRedactor.redact(extraLogText.takeLast(200_000)))
            }
            appendLine()
            appendLine("===== FIM DO DIAGNÓSTICO =====")
        }

        // Última barreira de segurança: se algo escapou, falha em vez de exportar.
        require(!PiiRedactor.containsLikelySecret(header)) {
            "O diagnóstico foi bloqueado porque ainda continha dados sensíveis após o filtro."
        }
        return header
    }

    /**
     * Grava o relatório no diretório de diagnósticos e devolve o arquivo.
     * O arquivo é o único caminho exposto pelo `FileProvider`.
     */
    fun exportDiagnosticReport(
        environmentLines: List<String>,
        extraLogText: String = "",
        includeMemoryInfo: String = ""
    ): File {
        diagnosticsDir.mkdirs()
        val content = buildDiagnosticReport(environmentLines, extraLogText, includeMemoryInfo)
        val fileName = "solar-diagnostico-${FILE_STAMP.format(Date())}.txt"
        val target = File(diagnosticsDir, fileName)
        AtomicFiles.writeText(target, content)
        return target
    }

    fun interface FileAppender {
        fun append(file: File, line: String)
    }

    private var fileAppender: FileAppender = FileAppender { file, line ->
        file.appendText(line, Charsets.UTF_8)
    }

    /**
     * Permite trocar o mecanismo de escrita do arquivo (usado nos testes para checar
     * rotação sem depender de I/O real de 2 MB, e para permitir escrita assíncrona).
     */
    fun setFileAppender(appender: FileAppender) {
        synchronized(lock) { fileAppender = appender }
    }

    private fun appendToFile(entry: LogEntry) {
        runCatching {
            diagnosticsDir.mkdirs()
            val file = logFile
            if (file.exists() && file.length() >= maxLogFileBytes) rotate()
            fileAppender.append(file, entry.format() + "\n")
        }
    }

    private fun rotate() {
        val rotated = rotatedFiles()
        // solar-client.log.2 -> deleta; .0 -> .1; atual -> .0
        rotated.maxByOrNull { it.name }?.delete()
        for (i in (maxRotatedFiles - 2) downTo 0) {
            val source = File(diagnosticsDir, "solar-client.log.$i")
            if (source.exists()) {
                source.renameTo(File(diagnosticsDir, "solar-client.log.${i + 1}"))
            }
        }
        logFile.renameTo(File(diagnosticsDir, "solar-client.log.0"))
    }

    private fun rotatedFiles(): List<File> =
        (0 until maxRotatedFiles).map { File(diagnosticsDir, "solar-client.log.$it") }

    companion object {
        private val DATE_FORMAT = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale("pt", "BR"))
        private val FILE_STAMP = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US)
    }
}
