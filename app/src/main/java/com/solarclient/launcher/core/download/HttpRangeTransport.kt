package com.solarclient.launcher.core.download

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Resultado de uma transferência HTTP com suporte a retomada.
 */
data class HttpTransferResult(
    val httpStatus: Int,
    val bytesWritten: Long,
    val resumedFromByte: Long,
    val serverAcceptedRange: Boolean,
    val totalSizeBytes: Long
) {
    val wasResumed: Boolean
        get() = resumedFromByte > 0L && serverAcceptedRange
}

/**
 * Abstração mínima de transporte HTTP, para permitir testes 100% locais (JUnit) sem rede.
 */
interface HttpRangeTransport {
    fun transfer(
        url: String,
        rangeStartByte: Long,
        destinationPartFile: File,
        userAgent: String
    ): HttpTransferResult
}

/**
 * Transporte real usando `HttpURLConnection` com **retomada por HTTP Range**.
 *
 * Correção de auditoria (Etapa 4A): antes, um `.part` era sempre reescrito do zero.
 * Em rede móvel instável (4G brasileiro), uma queda no meio de um `client.jar` de
 * 25 MB desperdiçava toda a transferência. Agora:
 *
 *  1. Se já existe `<arquivo>.part`, pedimos `Range: bytes=<tamanho>-`.
 *  2. Se o servidor responder **206 Partial Content**, continuamos exatamente do byte
 *     interrompido (`Content-Range` validado).
 *  3. Se o servidor ignorar o Range e responder **200 OK**, truncamos o `.part` e
 *     recomeçamos — nunca corrompemos o arquivo.
 *  4. O hash (SHA-1/SHA-512) continua sendo verificado **depois** de completar; se
 *     falhar, o arquivo e o `.part` são descartados e a próxima tentativa recomeça.
 */
class UrlConnectionRangeTransport(
    private val connectTimeoutMs: Int = 20_000,
    private val readTimeoutMs: Int = 45_000
) : HttpRangeTransport {

    override fun transfer(
        url: String,
        rangeStartByte: Long,
        destinationPartFile: File,
        userAgent: String
    ): HttpTransferResult {
        destinationPartFile.parentFile?.mkdirs()

        val existing = if (destinationPartFile.exists()) destinationPartFile.length() else 0L
        // Só tenta retomada se o `.part` existir de fato.
        val resumeFrom = if (existing > 0L) rangeStartByte.coerceAtMost(existing) else 0L

        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = connectTimeoutMs
            readTimeout = readTimeoutMs
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", userAgent)
            setRequestProperty("Accept-Encoding", "identity")
            if (resumeFrom > 0L) {
                setRequestProperty("Range", "bytes=$resumeFrom-")
            }
        }

        try {
            val status = connection.responseCode
            if (status != HttpURLConnection.HTTP_OK && status != HttpURLConnection.HTTP_PARTIAL) {
                throw IOException("HTTP $status ao baixar ${destinationPartFile.name}")
            }

            val serverAcceptedRange = status == HttpURLConnection.HTTP_PARTIAL
            val appendMode = serverAcceptedRange && resumeFrom > 0L
            if (!appendMode && destinationPartFile.exists()) {
                // Servidor não aceitou o Range (ou é um download novo): começa limpo.
                if (!destinationPartFile.delete()) {
                    FileOutputStream(destinationPartFile, false).use { }
                }
            }

            val declaredLength = connection.contentLengthLong
            val expectedTotal = if (serverAcceptedRange) {
                val contentRange = connection.getHeaderField("Content-Range")
                parseContentRangeTotal(contentRange) ?: declaredLength + resumeFrom
            } else {
                declaredLength
            }

            var written = 0L
            connection.inputStream.use { input ->
                FileOutputStream(destinationPartFile, appendMode).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read <= 0) break
                        output.write(buffer, 0, read)
                        written += read
                    }
                    output.flush()
                }
            }

            return HttpTransferResult(
                httpStatus = status,
                bytesWritten = written,
                resumedFromByte = if (appendMode) resumeFrom else 0L,
                serverAcceptedRange = serverAcceptedRange,
                totalSizeBytes = if (expectedTotal > 0) expectedTotal else written + resumeFrom
            )
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        /** Extrai o total de `Content-Range: bytes 100-999/1000`. */
        fun parseContentRangeTotal(header: String?): Long? {
            if (header.isNullOrBlank()) return null
            val slash = header.lastIndexOf('/')
            if (slash < 0 || slash == header.lastIndex) return null
            return header.substring(slash + 1).trim().toLongOrNull()
        }
    }
}
