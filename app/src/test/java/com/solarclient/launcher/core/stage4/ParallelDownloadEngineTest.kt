package com.solarclient.launcher.core.stage4

import com.solarclient.launcher.core.download.DownloadJob
import com.solarclient.launcher.core.download.HttpRangeTransport
import com.solarclient.launcher.core.download.HttpTransferResult
import com.solarclient.launcher.core.download.ParallelDownloadEngine
import com.solarclient.launcher.core.download.UrlConnectionRangeTransport
import com.solarclient.launcher.core.security.HashVerifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.util.Collections
import java.util.concurrent.atomic.AtomicInteger

/**
 * Testes do motor de download paralelo com verificação de hash.
 *
 * Não tocam a rede: usam um [HttpRangeTransport] falso, o que permite medir o número
 * real de transferências, o reaproveitamento de cache e a rejeição de arquivos com
 * hash errado.
 */
class ParallelDownloadEngineTest {

    /** Transporte falso: "baixa" o conteúdo registrado para o arquivo `.part`. */
    private class FakeTransport(
        private val contents: Map<String, ByteArray>,
        private val failUrls: Set<String> = emptySet()
    ) : HttpRangeTransport {

        val requests = Collections.synchronizedList(mutableListOf<String>())
        val concurrent = AtomicInteger(0)
        val peakConcurrency = AtomicInteger(0)

        override fun transfer(
            url: String,
            rangeStartByte: Long,
            destinationPartFile: File,
            userAgent: String
        ): HttpTransferResult {
            requests.add(url)
            val now = concurrent.incrementAndGet()
            peakConcurrency.updateAndGet { previous -> maxOf(previous, now) }
            try {
                if (url in failUrls) throw java.io.IOException("falha simulada de rede")
                val bytes = contents[url] ?: throw java.io.IOException("URL desconhecida: $url")
                destinationPartFile.parentFile?.mkdirs()
                FileOutputStream(destinationPartFile, false).use { it.write(bytes) }
                return HttpTransferResult(
                    httpStatus = 200,
                    bytesWritten = bytes.size.toLong(),
                    resumedFromByte = 0L,
                    serverAcceptedRange = false,
                    totalSizeBytes = bytes.size.toLong()
                )
            } finally {
                concurrent.decrementAndGet()
            }
        }
    }

    @Test
    fun `baixa em paralelo, reaproveita cache e valida SHA-1 de cada arquivo`() {
        val dir = Files.createTempDirectory("solar_parallel_dl").toFile()
        try {
            val payloads = (1..40).associate { index ->
                val bytes = "arquivo-$index-conteudo-oficial".toByteArray()
                "https://cdn.example/objects/$index" to bytes
            }
            val transport = FakeTransport(payloads)
            val engine = ParallelDownloadEngine(transport = transport, parallelism = 6)

            val jobs = payloads.map { (url, bytes) ->
                DownloadJob(
                    url = url,
                    targetFile = File(dir, "objects/${bytes.size}/$url".substringAfterLast('/')),
                    expectedSha1 = HashVerifier.sha1Hex(bytes),
                    expectedSizeBytes = bytes.size.toLong(),
                    label = url.substringAfterLast('/')
                )
            }

            val first = engine.downloadAll(jobs)
            assertEquals(40, first.totalJobs)
            assertEquals(40, first.downloaded)
            assertEquals(0, first.failed)
            assertEquals(0, first.alreadyValid)
            assertTrue(
                "O motor precisa abrir mais de uma conexão ao mesmo tempo (paralelismo real)",
                first.peakParallelism > 1
            )
            assertTrue(first.elapsedMillis >= 0)
            jobs.forEach { job ->
                assertTrue("Arquivo ${job.label} deveria existir", job.targetFile.exists())
                assertTrue(
                    "Arquivo ${job.label} deveria ter SHA-1 válido",
                    HashVerifier.verifySha1(job.targetFile, job.expectedSha1)
                )
            }
            assertEquals(
                "Nenhum .part pode sobrar depois de um download bem-sucedido",
                0,
                dir.walkTopDown().count { it.isFile && it.name.endsWith(".part") }
            )

            // Segunda execução: tudo em cache, zero requisições novas.
            val requestsAfterFirstRun = transport.requests.size
            val second = engine.downloadAll(jobs)
            assertEquals(40, second.alreadyValid)
            assertEquals(0, second.downloaded)
            assertEquals(
                "Cache íntegro não deve gerar tráfego de rede",
                requestsAfterFirstRun,
                transport.requests.size
            )
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `arquivo com hash errado e apagado e reportado como falha`() {
        val dir = Files.createTempDirectory("solar_bad_hash").toFile()
        try {
            val goodBytes = "conteudo oficial".toByteArray()
            val otherBytes = "conteudo de outro servidor".toByteArray()
            val url = "https://cdn.example/client.jar"
            val transport = FakeTransport(mapOf(url to otherBytes))
            val engine = ParallelDownloadEngine(transport = transport, parallelism = 2)

            val job = DownloadJob(
                url = url,
                targetFile = File(dir, "client.jar"),
                expectedSha1 = HashVerifier.sha1Hex(goodBytes),
                label = "client.jar"
            )

            val summary = engine.downloadAll(listOf(job))

            assertEquals(1, summary.failed)
            assertFalse(summary.allSucceeded)
            assertFalse(
                "Arquivo com hash inválido NÃO pode permanecer no disco",
                job.targetFile.exists()
            )
            assertTrue(summary.failures.first().contains("SHA-1"))
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `falha de rede nao derruba o lote inteiro`() {
        val dir = Files.createTempDirectory("solar_partial_fail").toFile()
        try {
            val okBytes = "ok".toByteArray()
            val brokenUrl = "https://cdn.example/quebrado"
            val okUrl = "https://cdn.example/ok"
            val transport = FakeTransport(
                contents = mapOf(okUrl to okBytes),
                failUrls = setOf(brokenUrl)
            )
            val engine = ParallelDownloadEngine(transport = transport, parallelism = 3)

            val summary = engine.downloadAll(
                listOf(
                    DownloadJob(brokenUrl, File(dir, "quebrado"), HashVerifier.sha1Hex(okBytes)),
                    DownloadJob(okUrl, File(dir, "ok"), HashVerifier.sha1Hex(okBytes))
                )
            )

            assertEquals(1, summary.downloaded)
            assertEquals(1, summary.failed)
            assertTrue(File(dir, "ok").exists())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun `Content-Range e interpretado corretamente para retomada`() {
        assertEquals(
            1_234_567L,
            UrlConnectionRangeTransport.parseContentRangeTotal("bytes 100-999/1234567")
        )
        assertEquals(
            2_000L,
            UrlConnectionRangeTransport.parseContentRangeTotal("bytes 1999-1999/2000")
        )
        assertEquals(
            null,
            UrlConnectionRangeTransport.parseContentRangeTotal("bytes 0-99/*")
        )
        assertEquals(null, UrlConnectionRangeTransport.parseContentRangeTotal(null))
    }

    @Test
    fun `arquivo sem hash publicado e aceito apenas quando permitido explicitamente`() {
        val dir = Files.createTempDirectory("solar_nohash").toFile()
        try {
            val bytes = "sem-hash-publicado".toByteArray()
            val url = "https://maven.example/artefato.jar"
            val transport = FakeTransport(mapOf(url to bytes))

            val strict = ParallelDownloadEngine(
                transport = transport,
                parallelism = 1,
                allowUnverifiedWhenNoHash = false
            )
            val strictSummary = strict.downloadAll(
                listOf(DownloadJob(url, File(dir, "strict.jar"), label = "strict"))
            )
            assertEquals(1, strictSummary.skippedBecauseNoHash)
            assertFalse(File(dir, "strict.jar").exists())

            val tolerant = ParallelDownloadEngine(
                transport = transport,
                parallelism = 1,
                allowUnverifiedWhenNoHash = true
            )
            val tolerantSummary = tolerant.downloadAll(
                listOf(DownloadJob(url, File(dir, "tolerant.jar"), label = "tolerant"))
            )
            assertEquals(1, tolerantSummary.downloaded)
            assertTrue(File(dir, "tolerant.jar").exists())
        } finally {
            dir.deleteRecursively()
        }
    }
}
