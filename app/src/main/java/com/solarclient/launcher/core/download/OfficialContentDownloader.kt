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

object UrlConnectionOfficialFetcher : OfficialHttpFetcher {

    private const val USER_AGENT = "SolarClient-Android/0.2.0 (github.com/danielfilipefre-byte/Solar-client-)"
    private const val CONNECT_TIMEOUT_MS = 20_000
    private const val READ_TIMEOUT_MS = 45_000

    override fun fetchText(url: String): String {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("User-Agent", USER_AGENT)
            setRequestProperty("Accept", "application/json")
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
        val tempFile = File(destinationFile.parentFile, "${destinationFile.name}.part")
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            setRequestProperty("User-Agent", USER_AGENT)
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code ao baixar ${destinationFile.name}")
            }
            conn.inputStream.use { input ->
                tempFile.outputStream().use { output ->
                    input.copyTo(output, bufferSize = 32 * 1024)
                }
            }
            if (!tempFile.renameTo(destinationFile)) {
                tempFile.copyTo(destinationFile, overwrite = true)
                tempFile.delete()
            }
        } finally {
            conn.disconnect()
        }
    }
}

/**
 * Downloader Oficial do Solar Client (100% em conformidade com o EULA da Mojang e licenças abertas).
 *
 * Fontes oficiais usadas em tempo de execução:
 * - Manifesto universal Mojang: https://piston-meta.mojang.com/mc/game/version_manifest_v2.json
 * - Bibliotecas Mojang: https://libraries.minecraft.net/... (verificação SHA-1 estrita)
 * - Fabric Meta API: https://meta.fabricmc.net/v2/versions/loader/<mcVersion>
 * - Modrinth API v2: https://api.modrinth.com/v2/project/<slug>/version (verificação SHA-512 estrita)
 */
class OfficialContentDownloader(
    private val fetcher: OfficialHttpFetcher = UrlConnectionOfficialFetcher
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
            downloadAndVerifySha1(
                url = entry.url,
                target = versionJsonFile,
                expectedSha1 = entry.sha1
            )

            val versionJson = JSONObject(versionJsonFile.readText(Charsets.UTF_8))

            // 2. Baixa e verifica SHA-1 do assetIndex JSON oficial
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

            // 3. Baixa e verifica SHA-1 do client.jar oficial direto da Mojang
            val clientDownloadObj = versionJson.getJSONObject("downloads").getJSONObject("client")
            val clientJarUrl = clientDownloadObj.getString("url")
            val clientJarSha1 = clientDownloadObj.getString("sha1")
            val clientJarFile = File(versionsDir, "${entry.id}.jar")

            // Coleta bibliotecas Java puras necessárias (ignorando binários nativos Windows/macOS/Linux x86)
            val libraryArtifacts = extractPortableJavaLibraries(versionJson.getJSONArray("libraries"))

            // Se Fabric estiver habilitado, consulta Fabric Meta API
            var resolvedFabricVersion: String? = null
            if (instance.loaderType == ModLoaderType.FABRIC) {
                onProgress(
                    DownloadProgressSnapshot(
                        stageTitlePt = "Consultando Fabric Meta API",
                        detailPt = "Buscando loader estável para ${entry.id}...",
                        completedItems = 1,
                        totalItems = libraryArtifacts.size + 8
                    )
                )
                resolvedFabricVersion = installFabricProfileJson(
                    minecraftVersion = entry.id,
                    versionsRootDir = File(sharedCache, "versions")
                )
            }

            // Resolve Solar Boost Pack via API oficial do Modrinth (SHA-512)
            val resolvedBoostMods = if (
                instance.loaderType == ModLoaderType.FABRIC && instance.includeSolarBoostPack
            ) {
                resolveSolarBoostPackForVersion(entry.id)
            } else {
                emptyList()
            }

            val totalSteps = 1 + libraryArtifacts.size + resolvedBoostMods.size
            var doneSteps = 0

            onProgress(
                DownloadProgressSnapshot(
                    stageTitlePt = "Baixando Minecraft ${entry.id} oficial",
                    detailPt = "Verificando SHA-1 do client.jar...",
                    completedItems = doneSteps,
                    totalItems = totalSteps
                )
            )
            downloadAndVerifySha1(
                url = clientJarUrl,
                target = clientJarFile,
                expectedSha1 = clientJarSha1
            )
            doneSteps++

            // 4. Baixa todas as bibliotecas Java com verificação SHA-1 (pula se já estiver em cache válido!)
            for (lib in libraryArtifacts) {
                val libFile = File(librariesDir, lib.relativePath)
                onProgress(
                    DownloadProgressSnapshot(
                        stageTitlePt = "Verificando bibliotecas (${doneSteps}/$totalSteps)",
                        detailPt = libFile.name,
                        completedItems = doneSteps,
                        totalItems = totalSteps
                    )
                )
                downloadAndVerifySha1(
                    url = lib.url,
                    target = libFile,
                    expectedSha1 = lib.sha1
                )
                doneSteps++
            }

            // 5. Baixa os mods do Solar Boost Pack direto do Modrinth com verificação SHA-512
            for (mod in resolvedBoostMods) {
                val modFile = File(modsDir, mod.fileName)
                onProgress(
                    DownloadProgressSnapshot(
                        stageTitlePt = "Instalando Solar Boost Pack (Modrinth)",
                        detailPt = "${mod.displayName} (${mod.fileName})",
                        completedItems = doneSteps,
                        totalItems = totalSteps
                    )
                )
                downloadAndVerifySha512(
                    url = mod.downloadUrl,
                    target = modFile,
                    expectedSha512 = mod.sha512
                )
                doneSteps++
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

    internal fun extractPortableJavaLibraries(librariesArray: JSONArray): List<LibraryArtifactSpec> {
        val result = mutableListOf<LibraryArtifactSpec>()
        for (i in 0 until librariesArray.length()) {
            val libObj = librariesArray.getJSONObject(i)
            val name = libObj.optString("name", "")
            // Bibliotecas nativas desktop (:natives-windows, :natives-macos, :natives-linux-x86)
            // são substituídas na Etapa 4 pelas bibliotecas nativas ARM64 do Android (LWJGL3/OpenAL).
            if (name.contains(":natives-")) continue

            val artifact = libObj
                .optJSONObject("downloads")
                ?.optJSONObject("artifact")
                ?: continue

            val path = artifact.optString("path", "")
            val url = artifact.optString("url", "")
            val sha1 = artifact.optString("sha1", "")
            if (path.isNotBlank() && url.isNotBlank() && sha1.length == 40) {
                result.add(LibraryArtifactSpec(relativePath = path, url = url, sha1 = sha1))
            }
        }
        return result
    }

    private fun installFabricProfileJson(
        minecraftVersion: String,
        versionsRootDir: File
    ): String {
        val encodedMc = URLEncoder.encode(minecraftVersion, "UTF-8")
        val listRaw = fetcher.fetchText("$FABRIC_META_BASE_URL/$encodedMc")
        val arr = JSONArray(listRaw)
        if (arr.length() == 0) {
            throw IllegalStateException("O Fabric Loader ainda não possui build publicado para Minecraft $minecraftVersion.")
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
        File(profileDir, "$profileId.json").writeText(profileJsonRaw, Charsets.UTF_8)
        return finalLoader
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
