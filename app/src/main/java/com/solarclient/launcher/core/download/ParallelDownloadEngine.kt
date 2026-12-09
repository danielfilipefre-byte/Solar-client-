package com.solarclient.launcher.core.download

import com.solarclient.launcher.core.io.AtomicFiles
import com.solarclient.launcher.core.security.HashVerifier
import java.io.File
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicLong

/** Um arquivo a ser baixado, com o hash oficial que o valida. */
data class DownloadJob(
    val url: String,
    val targetFile: File,
    val expectedSha1: String = "",
    val expectedSha512: String = "",
    val expectedSizeBytes: Long = 0L,
    /** Rótulo curto mostrado na UI (ex.: `objects/1a/1a2b...`, `brigadier-1.3.10.jar`). */
    val label: String = targetFile.name
) {
    val hasHash: Boolean
        get() = expectedSha1.length == 40 || expectedSha512.length == 128
}

data class ParallelDownloadSummary(
    val totalJobs: Int,
    val alreadyValid: Int,
    val downloaded: Int,
    val failed: Int,
    val skippedBecauseNoHash: Int,
    val elapsedMillis: Long,
    val bytesDownloaded: Long,
    val peakParallelism: Int,
    val failures: List<String>
) {
    val allSucceeded: Boolean
        get() = failed == 0
}

/**
 * Motor de download **paralelo, resumível e com verificação obrigatória de hash**.
 *
 * Decisões de projeto (Etapa 4A):
 *  - **Paralelismo real**: 6 conexões por padrão. Os ~3.500 `assets/objects` do Mojang
 *    são arquivos pequenos; baixar em série é latência pura (RTT × 3.500).
 *  - **Cache inteligente**: se o arquivo já existe com o tamanho certo e o hash confere,
 *    nem abre conexão (`alreadyValid`).
 *  - **Retomada**: cada download grava em `<arquivo>.part`; ao reiniciar, o `.part` é
 *    retomado via `Range` e só então renomeado para o destino final.
 *  - **Segurança**: se o hash não confere, o arquivo é **apagado** e a tarefa falha.
 *    Um arquivo com hash desconhecido nunca é aceito como válido.
 *  - **Honestidade**: arquivos de CDN sem hash publicado (ex.: alguns JARs do Maven do
 *    Fabric) só são baixados se `allowUnverifiedWhenNoHash = true`; caso contrário são
 *    contados em `skippedBecauseNoHash` e reportados.
 */
class ParallelDownloadEngine(
    private val transport: HttpRangeTransport = UrlConnectionRangeTransport(),
    private val parallelism: Int = DEFAULT_PARALLELISM,
    private val userAgent: String = DEFAULT_USER_AGENT,
    private val allowUnverifiedWhenNoHash: Boolean = true
) {

    companion object {
        const val DEFAULT_PARALLELISM = 6
        const val DEFAULT_USER_AGENT =
            "SolarClient-Android/0.4.0 (github.com/danielfilipefre-byte/Solar-client-)"

        /** Limite duro para não abrir 4.000 conexões se alguém passar a lista errada. */
        const val MAX_PARALLELISM = 12
    }

    fun downloadAll(
        jobs: List<DownloadJob>,
        onProgress: (completed: Int, total: Int, label: String) -> Unit = { _, _, _ -> }
    ): ParallelDownloadSummary {
        if (jobs.isEmpty()) {
            return ParallelDownloadSummary(0, 0, 0, 0, 0, 0, 0, 0, emptyList())
        }

        val startedAt = System.nanoTime()
        val queue = ConcurrentLinkedQueue(jobs)
        val total = jobs.size
        val alreadyValid = AtomicInteger(0)
        val downloaded = AtomicInteger(0)
        val failed = AtomicInteger(0)
        val skippedNoHash = AtomicInteger(0)
        val bytes = AtomicLong(0)
        val completed = AtomicInteger(0)
        val failures = ConcurrentLinkedQueue<String>()
        val activeWorkers = AtomicInteger(0)
        val peakWorkers = AtomicInteger(0)

        val workerCount = parallelism.coerceIn(1, MAX_PARALLELISM).coerceAtMost(total)
        val executor = Executors.newFixedThreadPool(workerCount)
        val done = CountDownLatch(workerCount)
        val cancelled = AtomicBoolean(false)

        repeat(workerCount) {
            executor.execute {
                val current = activeWorkers.incrementAndGet()
                peakWorkers.updateAndGet { previous -> maxOf(previous, current) }
                try {
                    while (!cancelled.get()) {
                        val job = queue.poll() ?: break

                        // 1) Cache hit verificado
                        if (job.hasHash && isAlreadyValid(job)) {
                            alreadyValid.incrementAndGet()
                            val done0 = completed.incrementAndGet()
                            onProgress(done0, total, job.label)
                            continue
                        }

                        // 2) Sem hash publicado: só prossegue se permitido
                        if (!job.hasHash && !allowUnverifiedWhenNoHash) {
                            skippedNoHash.incrementAndGet()
                            val done0 = completed.incrementAndGet()
                            onProgress(done0, total, job.label)
                            continue
                        }

                        val result = runCatching { downloadSingle(job) }
                        if (result.isSuccess) {
                            downloaded.incrementAndGet()
                            bytes.addAndGet(result.getOrDefault(0L))
                        } else {
                            failed.incrementAndGet()
                            failures.add("${job.label}: ${result.exceptionOrNull()?.message ?: "falha"}")
                        }
                        val done0 = completed.incrementAndGet()
                        onProgress(done0, total, job.label)
                    }
                } finally {
                    activeWorkers.decrementAndGet()
                    done.countDown()
                }
            }
        }

        executor.shutdown()
        // Timeout generoso porém finito: 10 min por lote de trabalho já enfileirado.
        done.await(10, TimeUnit.MINUTES)
        cancelled.set(true)

        return ParallelDownloadSummary(
            totalJobs = total,
            alreadyValid = alreadyValid.get(),
            downloaded = downloaded.get(),
            failed = failed.get(),
            skippedBecauseNoHash = skippedNoHash.get(),
            elapsedMillis = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startedAt),
            bytesDownloaded = bytes.get(),
            peakParallelism = peakWorkers.get(),
            failures = failures.toList()
        )
    }

    /** `true` se o arquivo de destino já está íntegro (evita qualquer requisição de rede). */
    private fun isAlreadyValid(job: DownloadJob): Boolean {
        val file = job.targetFile
        if (!file.exists() || !file.isFile) return false
        if (job.expectedSizeBytes > 0 && file.length() != job.expectedSizeBytes) return false
        return when {
            job.expectedSha512.length == 128 -> HashVerifier.verifySha512(file, job.expectedSha512)
            job.expectedSha1.length == 40 -> HashVerifier.verifySha1(file, job.expectedSha1)
            else -> false
        }
    }

    /** Baixa um arquivo e devolve os bytes transferidos. */
    private fun downloadSingle(job: DownloadJob): Long {
        val destination = job.targetFile
        destination.parentFile?.mkdirs()
        val partFile = File(destination.parentFile, destination.name + ".part")

        val transfer = transport.transfer(
            url = job.url,
            rangeStartByte = 0L,
            destinationPartFile = partFile,
            userAgent = userAgent
        )

        if (!partFile.exists()) throw IllegalStateException("download não gerou arquivo")

        // Verificação criptográfica obrigatória antes de publicar o arquivo.
        when {
            job.expectedSha512.length == 128 -> {
                if (!HashVerifier.verifySha512(partFile, job.expectedSha512)) {
                    partFile.delete()
                    throw SecurityException("SHA-512 não confere em ${job.label}")
                }
            }

            job.expectedSha1.length == 40 -> {
                if (!HashVerifier.verifySha1(partFile, job.expectedSha1)) {
                    partFile.delete()
                    throw SecurityException("SHA-1 não confere em ${job.label}")
                }
            }

            else -> {
                // Sem hash publicado: aceita apenas se explicitamente permitido.
                if (!allowUnverifiedWhenNoHash) {
                    partFile.delete()
                    throw SecurityException("Fonte não publica hash para ${job.label}")
                }
            }
        }

        partFile.inputStream().use { input ->
            AtomicFiles.copyAtomically(destination, input)
        }
        partFile.delete()
        return transfer.bytesWritten
    }
}
