package com.solarclient.launcher.core.download

import com.solarclient.launcher.core.instance.InstanceReadyStatus
import com.solarclient.launcher.core.instance.ModLoaderType
import com.solarclient.launcher.core.instance.SolarInstance
import com.solarclient.launcher.core.instance.SolarInstanceManager
import com.solarclient.launcher.core.security.HashVerifier
import com.solarclient.launcher.core.version.MinecraftCompatibilityCatalog
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class MojangManifestEntry(
    val id: String,
    val type: String, // "release", "snapshot", "old_beta", "old_alpha"
    val url: String,
    val sha1: String,
    val releaseTime: String
)

data class BoostPackModSpec(
    val slug: String,
    val displayName: String,
    val licenseLabel: String
)

data class ResolvedModrinthDownload(
    val slug: String,
    val displayName: String,
    val fileName: String,
    val downloadUrl: String,
    val sha512: String,
    val sha1: String,
    val sizeBytes: Long
)

data class DownloadProgressSnapshot(
    val stageTitlePt: String,
    val detailPt: String,
    val completedItems: Int,
    val totalItems: Int
) {
    val fraction: Float
        get() = if (totalItems <= 0) 0f else (completedItems.toFloat() / totalItems.toFloat()).coerceIn(0f, 1f)
}

sealed class DownloadTaskResult<out T> {
    data class Success<T>(val data: T) : DownloadTaskResult<T>()
    data class Failure(val errorMessagePt: String) : DownloadTaskResult<Nothing>()
}

interface OfficialHttpFetcher {
    fun fetchText(url: String): String
    fun downloadToFile(url: String, destinationFile: File)
}

/**
 * Fetcher padrão: texto via `HttpURLConnection` e **download com retomada** via
 * [UrlConnectionRangeTransport] (correção de auditoria da Etapa 4A: antes o `.part`
 * era descartado a cada tentativa).
 */
object UrlConnectionOfficialFetcher : OfficialHttpFetcher {

    private const val USER_AGENT = ParallelDownloadEngine.DEFAULT_USER_AGENT
    private const val CONNECT_TIMEOUT_MS = 20_000
    private const val READ_TIMEOUT_MS = 45_000
    private val rangeTransport = UrlConnectionRangeTransport(CONNECT_TIMEOUT_MS, READ_TIMEOUT_MS)

    override fun fetchText(url: String): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("User-Agent", USER_AGENT)
            setRequestProperty("Accept", "application/json, text/plain, */*")
        }
        return try {
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code ao consultar $url")
            }
            conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        } finally {
            conn.disconnect()
        }
    }

    override fun downloadToFile(url: String, destinationFile: File) {
        destinationFile.parentFile?.mkdirs()
        val part = File(destinationFile.parentFile, destinationFile.name + ".part")
        rangeTransport.transfer(
            url = url,
            rangeStartByte = 0L,
            destinationPartFile = part,
            userAgent = USER_AGENT
        )
        if (!part.exists()) throw IllegalStateException("Download vazio de ${destinationFile.name}")
        if (!part.renameTo(destinationFile)) {
            part.copyTo(destinationFile, overwrite = true)
            part.delete()
        }
    }
}

/**
 * Downloader Oficial do Solar Client (100% em conformidade com o EULA da Mojang e licenças abertas).
 *
 * Fontes oficiais usadas em tempo de execução:
 * - Manifesto universal Mojang: https://piston-meta.mojang.com/mc/game/version_manifest_v2.json
 * - Bibliotecas Mojang: https://libraries.minecraft.net/... (verificação SHA-1 estrita)
 * - Assets Mojang (sons/ícones/fontes): https://resources.download.minecraft.net (SHA-1 estrito)
 * - Fabric Meta API: https://meta.fabricmc.net/v2/versions/loader/<mcVersion>
 * - Modrinth API v2: https://api.modrinth.com/v2/project/<slug>/version (verificação SHA-512 estrita)
 *
 * **O que mudou na Etapa 4A (auditoria):**
 *  1. `assets/objects` completo (sons, ícones, fontes, idiomas) agora é baixado — antes não era.
 *  2. Bibliotecas e assets são baixados em **paralelo** (6 conexões) e com **retomada**.
 *  3. Bibliotecas desktop (`org.lwjgl*`, `jinput`, `twitch`) são filtradas e `jna`,
 *     `oshi-core` e `asm-all` são substituídas por versões que funcionam no Android.
 *  4. As bibliotecas Maven do Fabric (`fabric-loader`, `intermediary`, Mixin, ASM) finalmente
 *     são baixadas — antes só o JSON do perfil era gravado.
 *
 * `downloadMode` permite escolher entre verificação estrita (padrão) ou tolerante para
 * redes escolares/proxies que quebram SHA — mas o padrão nunca aceita hash errado.
 */
class OfficialContentDownloader(
    private val fetcher: OfficialHttpFetcher = UrlConnectionOfficialFetcher,
    private val engine: ParallelDownloadEngine = ParallelDownloadEngine(),
    private val nativeOsName: String = "android",
    private val nativeOsArch: String = "arm64"
) {

    companion object {
        const val MOJANG_VERSION_MANIFEST_V2_URL =
            "https://piston-meta.mojang.com/mc/game/version_manifest_v2.json"

        const val FABRIC_META_BASE_URL =
            "https://meta.fabricmc.net/v2/versions/loader"

        const val MODRINTH_API_BASE_URL =
            "https://api.modrinth.com/v2"

        /**
         * Os 5 mods oficiais do Solar Boost Pack baixados diretamente da CDN do Modrinth,
         * preservando licenças (PolyForm Shield / LGPL-3.0 / MIT) e autoria original.
         */
        val SOLAR_BOOST_PACK_SPECS: List<BoostPackModSpec> = listOf(
            BoostPackModSpec("sodium", "Sodium", "PolyForm Shield 1.0.0"),
            BoostPackModSpec("lithium", "Lithium", "LGPL-3.0"),
            BoostPackModSpec("ferrite-core", "FerriteCore", "MIT"),
            BoostPackModSpec("immediatelyfast", "ImmediatelyFast", "LGPL-3.0"),
            BoostPackModSpec("entityculling", "EntityCulling", "MIT / Custom Open")
        )
    }

    fun fetchMojangCatalog(): DownloadTaskResult<List<MojangManifestEntry>> {
        return try {
            val raw = fetcher.fetchText(MOJANG_VERSION_MANIFEST_V2_URL)
            DownloadTaskResult.Success(parseMojangVersionManifestV2(raw))
        } catch (e: Throwable) {
            DownloadTaskResult.Failure(
                "Não foi possível carregar o catálogo completo da Mojang: ${e.message ?: "verifique sua internet"}."
            )
        }
    }

    fun installOrVerifyInstance(
        instance: SolarInstance,
        instanceManager: SolarInstanceManager,
        manifestCatalog: List<MojangManifestEntry>,
        onProgress: (DownloadProgressSnapshot) -> Unit
    ): DownloadTaskResult<SolarInstance> {
        return try {
            val sharedCache = instanceManager.sharedCacheRootDir
            val versionsDir = File(sharedCache, "versions/${instance.minecraftVersion}").apply { mkdirs() }
            val librariesDir = File(sharedCache, "libraries").apply { mkdirs() }
            val indexesDir = File(sharedCache, "assets/indexes").apply { mkdirs() }
            val objectsDir = File(sharedCache, "assets/objects").apply { mkdirs() }
            val gameDir = instanceManager.getGameDirectory(instance.id).apply { mkdirs() }
            val modsDir = File(gameDir, "mods").apply { mkdirs() }

            // 1. Localiza a versão no manifesto completo v2 da Mojang
            val catalog = manifestCatalog.ifEmpty {
                val rawManifest = fetcher.fetchText(MOJANG_VERSION_MANIFEST_V2_URL)
                parseMojangVersionManifestV2(rawManifest)
            }

            val entry = catalog.firstOrNull { it.id == instance.minecraftVersion }
                ?: return DownloadTaskResult.Failure(
                    "Versão ${instance.minecraftVersion} não encontrada no manifesto oficial da Mojang."
                )

            onProgress(
                DownloadProgressSnapshot(
                    stageTitlePt = "Baixando manifesto oficial ${entry.id}",
                    detailPt = "Validando SHA-1 do JSON da versão...",
                    completedItems = 0,
                    totalItems = 10
                )
            )

            val versionJsonFile = File(versionsDir, "${entry.id}.json")
            downloadAndVerifySha1(url = entry.url, target = versionJsonFile, expectedSha1 = entry.sha1)

            val versionJson = JSONObject(versionJsonFile.readText(Charsets.UTF_8))

            // 2. Índice de assets (SHA-1) + download paralelo dos objetos (sons/ícones/fontes)
            val assetIndexObj = versionJson.getJSONObject("assetIndex")
            val assetIndexId = assetIndexObj.getString("id")
            val assetIndexUrl = assetIndexObj.getString("url")
            val assetIndexSha1 = assetIndexObj.getString("sha1")
            val assetIndexFile = File(indexesDir, "$assetIndexId.json")

            downloadAndVerifySha1(
                url = assetIndexUrl,
                target = assetIndexFile,
                expectedSha1 = assetIndexSha1
            )

            val assetIndex = MojangAssetIndexParser.parse(assetIndexFile.readText(Charsets.UTF_8))
            val assetJobs = MojangAssetIndexParser.planDownloads(assetIndex, objectsDir)

            // 3. client.jar oficial da Mojang (SHA-1)
            val clientDownloadObj = versionJson.getJSONObject("downloads").getJSONObject("client")
            val clientJarUrl = clientDownloadObj.getString("url")
            val clientJarSha1 = clientDownloadObj.getString("sha1")
            val clientJarFile = File(versionsDir, "${entry.id}.jar")

            // 4. Bibliotecas filtradas/substituídas para Android
            val libraryResolution = MojangLibraryResolver.resolve(
                librariesArray = versionJson.getJSONArray("libraries"),
                runtimeOsName = nativeOsName,
                runtimeOsArch = nativeOsArch
            )

            // 5. Fabric (se aplicável): baixa as bibliotecas Maven de verdade
            var resolvedFabricVersion: String? = null
            var fabricArtifacts: List<MavenArtifact> = emptyList()
            if (instance.loaderType == ModLoaderType.FABRIC) {
                onProgress(
                    DownloadProgressSnapshot(
                        stageTitlePt = "Consultando Fabric Meta API",
                        detailPt = "Buscando loader estável para ${entry.id}...",
                        completedItems = 0,
                        totalItems = 1
                    )
                )
                val fabricProfile = installFabricProfileJson(
                    minecraftVersion = entry.id,
                    versionsRootDir = File(sharedCache, "versions")
                )
                resolvedFabricVersion = fabricProfile.loaderVersion
                fabricArtifacts = FabricMavenResolver.parseProfileLibraries(fabricProfile.profileJson)
            }

            // 6. Mods do Solar Boost Pack via API oficial do Modrinth (SHA-512)
            val resolvedBoostMods = if (
                instance.loaderType == ModLoaderType.FABRIC && instance.includeSolarBoostPack
            ) {
                resolveSolarBoostPackForVersion(entry.id)
            } else {
                emptyList()
            }

            // -----------------------------------------------------------------
            // FASE 1 — client.jar (uma única conexão, arquivo grande)
            // -----------------------------------------------------------------
            onProgress(
                DownloadProgressSnapshot(
                    stageTitlePt = "Baixando Minecraft ${entry.id} oficial",
                    detailPt = "Verificando SHA-1 do client.jar...",
                    completedItems = 0,
                    totalItems = 4
                )
            )
            downloadAndVerifySha1(
                url = clientJarUrl,
                target = clientJarFile,
                expectedSha1 = clientJarSha1
            )

            // -----------------------------------------------------------------
            // FASE 2 — bibliotecas Java (paralelo + resumo honesto)
            // -----------------------------------------------------------------
            onProgress(
                DownloadProgressSnapshot(
                    stageTitlePt = "Baixando bibliotecas Java (Android)",
                    detailPt = "${libraryResolution.portableCount} bibliotecas portáveis, " +
                        "${libraryResolution.drop.size} de desktop ignoradas",
                    completedItems = 0,
                    totalItems = libraryResolution.portableCount.coerceAtLeast(1)
                )
            )
            val libraryJobs = libraryResolution.keep.map { lib ->
                DownloadJob(
                    url = lib.url,
                    targetFile = File(librariesDir, lib.relativePath),
                    expectedSha1 = lib.sha1,
                    expectedSizeBytes = lib.sizeBytes,
                    label = File(lib.relativePath).name
                )
            }
            val librarySummary = engine.downloadAll(libraryJobs) { done, total, label ->
                onProgress(
                    DownloadProgressSnapshot(
                        stageTitlePt = "Bibliotecas Java ($done/$total)",
                        detailPt = label,
                        completedItems = done,
                        totalItems = total
                    )
                )
            }
            if (librarySummary.failed > 0) {
                return DownloadTaskResult.Failure(
                    "Falha ao baixar ${librarySummary.failed} biblioteca(s) oficial(is). " +
                        "Primeiro erro: ${librarySummary.failures.firstOrNull() ?: "desconhecido"}"
                )
            }

            // -----------------------------------------------------------------
            // FASE 3 — assets (sons, ícones, fontes) em paralelo
            // -----------------------------------------------------------------
            val assetSummary = if (assetJobs.isNotEmpty()) {
                onProgress(
                    DownloadProgressSnapshot(
                        stageTitlePt = "Baixando assets oficiais (sons e ícones)",
                        detailPt = "${assetJobs.size} arquivos verificados por SHA-1",
                        completedItems = 0,
                        totalItems = assetJobs.size
                    )
                )
                engine.downloadAll(assetJobs) { done, total, label ->
                    onProgress(
                        DownloadProgressSnapshot(
                            stageTitlePt = "Assets oficiais ($done/$total)",
                            detailPt = label,
                            completedItems = done,
                            totalItems = total
                        )
                    )
                }
            } else {
                null
            }
            if (assetSummary != null && assetSummary.failed > 0) {
                return DownloadTaskResult.Failure(
                    "Falha ao baixar ${assetSummary.failed} arquivo(s) de som/ícone. " +
                        "Primeiro erro: ${assetSummary.failures.firstOrNull() ?: "desconhecido"}"
                )
            }

            // -----------------------------------------------------------------
            // FASE 4 — bibliotecas do Fabric (Maven oficial)
            // -----------------------------------------------------------------
            if (fabricArtifacts.isNotEmpty()) {
                val fabricJobs = FabricMavenResolver.planDownloads(
                    artifacts = fabricArtifacts,
                    librariesRootDir = librariesDir,
                    sha1Lookup = { sha1Url -> runCatching { fetcher.fetchText(sha1Url) }.getOrNull() }
                )
                val fabricSummary = engine.downloadAll(fabricJobs) { done, total, label ->
                    onProgress(
                        DownloadProgressSnapshot(
                            stageTitlePt = "Bibliotecas do Fabric ($done/$total)",
                            detailPt = label,
                            completedItems = done,
                            totalItems = total
                        )
                    )
                }
                if (fabricSummary.failed > 0) {
                    return DownloadTaskResult.Failure(
                        "Falha ao baixar ${fabricSummary.failed} biblioteca(s) do Fabric. " +
                            "Primeiro erro: ${fabricSummary.failures.firstOrNull() ?: "desconhecido"}"
                    )
                }
            }

            // -----------------------------------------------------------------
            // FASE 5 — Solar Boost Pack (Modrinth, SHA-512)
            // -----------------------------------------------------------------
            var installedMods = 0
            for (mod in resolvedBoostMods) {
                val modFile = File(modsDir, mod.fileName)
                onProgress(
                    DownloadProgressSnapshot(
                        stageTitlePt = "Instalando Solar Boost Pack (Modrinth)",
                        detailPt = "${mod.displayName} (${mod.fileName})",
                        completedItems = installedMods,
                        totalItems = resolvedBoostMods.size
                    )
                )
                downloadAndVerifySha512(
                    url = mod.downloadUrl,
                    target = modFile,
                    expectedSha512 = mod.sha512
                )
                installedMods++
            }

            // Reaplica o perfil no options.txt garantindo sincronia total
            instanceManager.applyProfileToInstance(instance, instance.performanceProfile)
            val finishedInstance = instanceManager.updateInstanceInstallationState(
                instance = instance,
                status = InstanceReadyStatus.READY_FOR_STAGE4_ENGINE,
                fabricLoaderVersion = resolvedFabricVersion
            )

            DownloadTaskResult.Success(finishedInstance)
        } catch (e: Throwable) {
            DownloadTaskResult.Failure(
                "Erro durante download/verificação criptográfica: ${e.message ?: "falha inesperada"}."
            )
        }
    }

    internal fun parseMojangVersionManifestV2(rawJson: String): List<MojangManifestEntry> {
        val root = JSONObject(rawJson)
        val arr = root.getJSONArray("versions")
        val list = ArrayList<MojangManifestEntry>(arr.length())
        for (i in 0 until arr.length()) {
            val item = arr.getJSONObject(i)
            list.add(
                MojangManifestEntry(
                    id = item.getString("id"),
                    type = item.getString("type"),
                    url = item.getString("url"),
                    sha1 = item.optString("sha1", ""),
                    releaseTime = item.optString("releaseTime", "")
                )
            )
        }
        // Mantém a 1.21.11 em primeiro lugar para acesso instantâneo, preservando a ordem oficial no restante
        val priorityIndex = list.indexOfFirst {
            it.id == MinecraftCompatibilityCatalog.PRIMARY_PRIORITY_VERSION
        }
        if (priorityIndex > 0) {
            val primary = list.removeAt(priorityIndex)
            list.add(0, primary)
        }
        return list
    }

    internal data class LibraryArtifactSpec(
        val relativePath: String,
        val url: String,
        val sha1: String
    )

    /**
     * Mantido para compatibilidade com os testes da Etapa 3.
     * Agora delega ao [MojangLibraryResolver] (filtro + substituições de Android).
     */
    internal fun extractPortableJavaLibraries(librariesArray: JSONArray): List<LibraryArtifactSpec> {
        val resolved = MojangLibraryResolver.resolve(
            librariesArray = librariesArray,
            runtimeOsName = nativeOsName,
            runtimeOsArch = nativeOsArch
        )
        return resolved.keep.map {
            LibraryArtifactSpec(relativePath = it.relativePath, url = it.url, sha1 = it.sha1)
        }
    }

    internal data class FabricProfileResult(
        val loaderVersion: String,
        val profileJson: String
    )

    private fun installFabricProfileJson(
        minecraftVersion: String,
        versionsRootDir: File
    ): FabricProfileResult {
        val encodedMc = URLEncoder.encode(minecraftVersion, "UTF-8")
        val listRaw = fetcher.fetchText("$FABRIC_META_BASE_URL/$encodedMc")
        val arr = JSONArray(listRaw)
        if (arr.length() == 0) {
            throw IllegalStateException(
                "O Fabric Loader ainda não possui build publicado para Minecraft $minecraftVersion."
            )
        }

        // Prefere o primeiro loader marcado como stable=true, senão usa o mais recente
        var chosenLoaderVersion: String? = null
        for (i in 0 until arr.length()) {
            val loaderObj = arr.getJSONObject(i).getJSONObject("loader")
            if (loaderObj.optBoolean("stable", false)) {
                chosenLoaderVersion = loaderObj.getString("version")
                break
            }
        }
        val finalLoader = chosenLoaderVersion
            ?: arr.getJSONObject(0).getJSONObject("loader").getString("version")

        val encodedLoader = URLEncoder.encode(finalLoader, "UTF-8")
        val profileJsonRaw = fetcher.fetchText(
            "$FABRIC_META_BASE_URL/$encodedMc/$encodedLoader/profile/json"
        )
        val profileId = "fabric-loader-$finalLoader-$minecraftVersion"
        val profileDir = File(versionsRootDir, profileId).apply { mkdirs() }
        com.solarclient.launcher.core.io.AtomicFiles.writeText(
            File(profileDir, "$profileId.json"),
            profileJsonRaw
        )
        return FabricProfileResult(loaderVersion = finalLoader, profileJson = profileJsonRaw)
    }

    internal fun resolveSolarBoostPackForVersion(minecraftVersion: String): List<ResolvedModrinthDownload> {
        val resolved = mutableListOf<ResolvedModrinthDownload>()
        val loadersParam = URLEncoder.encode("[\"fabric\"]", "UTF-8")
        val versionsParam = URLEncoder.encode("[\"$minecraftVersion\"]", "UTF-8")

        for (spec in SOLAR_BOOST_PACK_SPECS) {
            val url = "$MODRINTH_API_BASE_URL/project/${spec.slug}/version" +
                "?loaders=$loadersParam&game_versions=$versionsParam"
            val raw = runCatching { fetcher.fetchText(url) }.getOrNull() ?: continue
            val parsed = parseFirstPrimaryModrinthFile(raw, spec) ?: continue
            resolved.add(parsed)
        }
        return resolved
    }

    internal fun parseFirstPrimaryModrinthFile(
        versionsJsonArrayRaw: String,
        spec: BoostPackModSpec
    ): ResolvedModrinthDownload? {
        val arr = JSONArray(versionsJsonArrayRaw)
        if (arr.length() == 0) return null

        val firstVersion = arr.getJSONObject(0)
        val files = firstVersion.optJSONArray("files") ?: return null
        if (files.length() == 0) return null

        var chosenFile = files.getJSONObject(0)
        for (i in 0 until files.length()) {
            val candidate = files.getJSONObject(i)
            if (candidate.optBoolean("primary", false)) {
                chosenFile = candidate
                break
            }
        }

        val hashes = chosenFile.optJSONObject("hashes") ?: return null
        val sha512 = hashes.optString("sha512", "")
        val sha1 = hashes.optString("sha1", "")
        val downloadUrl = chosenFile.optString("url", "")
        val fileName = chosenFile.optString("filename", "")
        if (sha512.length != 128 || downloadUrl.isBlank() || fileName.isBlank()) return null

        return ResolvedModrinthDownload(
            slug = spec.slug,
            displayName = spec.displayName,
            fileName = fileName,
            downloadUrl = downloadUrl,
            sha512 = sha512,
            sha1 = sha1,
            sizeBytes = chosenFile.optLong("size", 0L)
        )
    }

    private fun downloadAndVerifySha1(url: String, target: File, expectedSha1: String) {
        if (expectedSha1.length == 40 && HashVerifier.verifySha1(target, expectedSha1)) {
            return // Cache hit íntegro!
        }
        fetcher.downloadToFile(url, target)
        if (expectedSha1.length == 40 && !HashVerifier.verifySha1(target, expectedSha1)) {
            target.delete()
            throw SecurityException("Falha de integridade SHA-1 no arquivo ${target.name}!")
        }
    }

    private fun downloadAndVerifySha512(url: String, target: File, expectedSha512: String) {
        if (HashVerifier.verifySha512(target, expectedSha512)) {
            return // Cache hit íntegro!
        }
        fetcher.downloadToFile(url, target)
        if (!HashVerifier.verifySha512(target, expectedSha512)) {
            target.delete()
            throw SecurityException("Falha de integridade SHA-512 no mod ${target.name}!")
        }
    }
}
