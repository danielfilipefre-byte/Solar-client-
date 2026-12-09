package com.solarclient.launcher.core.download

import org.json.JSONObject
import java.io.File

/**
 * Um objeto do índice de assets do Mojang (`assets/indexes/<id>.json`).
 *
 * Cada objeto é identificado pelo SHA-1 do próprio conteúdo e mora em
 * `assets/objects/<2 primeiros hex>/<sha1 completo>`. É esse o layout que o
 * Minecraft espera em tempo de execução — nada de "assets/virtual" para 1.21.11.
 */
data class MojangAssetObject(
    val sha1: String,
    val sizeBytes: Long,
    val logicalPath: String
) {
    val relativePath: String
        get() = "${sha1.substring(0, 2)}/$sha1"
}

data class MojangAssetIndex(
    val objects: List<MojangAssetObject>,
    val totalSizeBytes: Long
) {
    val count: Int
        get() = objects.size
}

/**
 * Parser e planejador do índice de assets (sons, ícones, fontes, idiomas).
 *
 * **Achado de auditoria da Etapa 3:** o downloader baixava o `client.jar` e as
 * bibliotecas, mas **não** baixava `assets/objects`. Sem esses arquivos o jogo
 * abre, porém fica sem som, sem ícones de itens e sem fonte → cena de "jogo
 * quebrado". Esta classe fecha esse buraco.
 */
object MojangAssetIndexParser {

    const val RESOURCES_CDN_BASE = "https://resources.download.minecraft.net"

    fun parse(jsonText: String): MojangAssetIndex {
        val root = JSONObject(jsonText)
        val objectsJson = root.optJSONObject("objects") ?: JSONObject()
        val objects = ArrayList<MojangAssetObject>(objectsJson.length())
        var totalSize = 0L

        val keys = objectsJson.keys()
        val seen = HashSet<String>(objectsJson.length())
        while (keys.hasNext()) {
            val logicalPath = keys.next()
            val entry = objectsJson.optJSONObject(logicalPath) ?: continue
            val hash = entry.optString("hash", "").lowercase()
            val size = entry.optLong("size", 0L)
            if (hash.length != 40 || !seen.add(hash)) continue
            objects.add(MojangAssetObject(sha1 = hash, sizeBytes = size, logicalPath = logicalPath))
            totalSize += size
        }

        return MojangAssetIndex(
            objects = objects.sortedBy { it.relativePath },
            totalSizeBytes = totalSize
        )
    }

    /**
     * Converte o índice em tarefas de download paralelas.
     * Arquivos já presentes com SHA-1 correto são ignorados pelo motor (cache).
     */
    fun planDownloads(
        index: MojangAssetIndex,
        assetsObjectsDir: File
    ): List<DownloadJob> = index.objects.map { obj ->
        DownloadJob(
            url = "$RESOURCES_CDN_BASE/${obj.relativePath}",
            targetFile = File(assetsObjectsDir, obj.relativePath),
            expectedSha1 = obj.sha1,
            expectedSizeBytes = obj.sizeBytes,
            label = "assets/${obj.relativePath}"
        )
    }
}
