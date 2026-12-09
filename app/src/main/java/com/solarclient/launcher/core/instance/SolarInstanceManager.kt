package com.solarclient.launcher.core.instance

import com.solarclient.launcher.core.io.AtomicFiles
import com.solarclient.launcher.core.profile.SolarPerformanceProfile
import com.solarclient.launcher.core.version.MinecraftCompatibilityCatalog
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

enum class ModLoaderType(val id: String, val displayLabel: String) {
    FABRIC("fabric", "Fabric Loader"),
    VANILLA("vanilla", "Vanilla (Puro)")
}

enum class InstanceReadyStatus(val labelPt: String) {
    NOT_DOWNLOADED("Não instalado"),
    INSTALLING("Baixando e verificando hashes..."),
    READY_FOR_STAGE4_ENGINE("Pronto (Arquivos + Mods + options.txt verificados)")
}

data class SolarInstance(
    val id: String,
    val displayName: String,
    val minecraftVersion: String,
    val loaderType: ModLoaderType,
    val fabricLoaderVersion: String?,
    val includeSolarBoostPack: Boolean,
    val performanceProfile: SolarPerformanceProfile,
    val status: InstanceReadyStatus,
    val installedModCount: Int = 0,
    val createdAtEpochSec: Long = System.currentTimeMillis() / 1000L
)

/**
 * Gerenciador real de Instâncias Isoladas (inspirado na arquitetura do Prism Launcher)
 * e gerador físico do `options.txt` calibrado para cada perfil do Solar Client.
 *
 * Estrutura física em disco de cada instância (`<appFilesDir>/instances/<instanceId>/`):
 *   ├── instance.json           (metadados da instância)
 *   └── .minecraft/             (diretório de jogo 100% isolado!)
 *       ├── options.txt         (gerado/atualizado conforme o Perfil Solar)
 *       ├── mods/               (mods .jar verificados por SHA-512)
 *       ├── config/             (configs isoladas de Sodium/Lithium/EntityCulling)
 *       ├── saves/              (mundos locais)
 *       ├── resourcepacks/      (pacotes de textura)
 *       ├── shaderpacks/        (pacotes de shader futuros)
 *       └── logs/               (logs de execução)
 */
class SolarInstanceManager(private val rootStorageDir: File) {

    val instancesRootDir: File
        get() = File(rootStorageDir, "instances").apply { mkdirs() }

    val sharedCacheRootDir: File
        get() = File(rootStorageDir, "shared_cache").apply { mkdirs() }

    fun ensureDefaultPrimaryInstance(): List<SolarInstance> {
        val existing = loadAllInstances()
        if (existing.isNotEmpty()) return existing

        val default12111 = createInstance(
            displayName = "Solar 1.21.11 (Otimizado)",
            minecraftVersion = MinecraftCompatibilityCatalog.PRIMARY_PRIORITY_VERSION,
            loaderType = ModLoaderType.FABRIC,
            includeSolarBoostPack = true,
            profile = SolarPerformanceProfile.BALANCED
        )
        return listOf(default12111)
    }

    fun loadAllInstances(): List<SolarInstance> {
        val dirs = instancesRootDir.listFiles()?.filter { it.isDirectory }.orEmpty()
        return dirs.mapNotNull { dir ->
            val metaFile = File(dir, "instance.json")
            if (!metaFile.exists()) return@mapNotNull null
            runCatching { parseInstanceJson(metaFile.readText(Charsets.UTF_8), dir) }.getOrNull()
        }.sortedByDescending { it.minecraftVersion == MinecraftCompatibilityCatalog.PRIMARY_PRIORITY_VERSION }
    }

    fun createInstance(
        displayName: String,
        minecraftVersion: String,
        loaderType: ModLoaderType,
        includeSolarBoostPack: Boolean,
        profile: SolarPerformanceProfile
    ): SolarInstance {
        val safeSlug = buildSafeSlug(displayName, minecraftVersion)
        val instanceDir = File(instancesRootDir, safeSlug)
        val gameDir = File(instanceDir, ".minecraft")

        // Cria árvore completa isolada da instância
        listOf(
            gameDir,
            File(gameDir, "mods"),
            File(gameDir, "config"),
            File(gameDir, "saves"),
            File(gameDir, "resourcepacks"),
            File(gameDir, "shaderpacks"),
            File(gameDir, "logs")
        ).forEach { it.mkdirs() }

        val forceOpenGl = minecraftVersion.trim().startsWith("26.") ||
            minecraftVersion.trim().startsWith("27.")

        // Gera options.txt real imediatamente conforme o perfil escolhido
        OptionsTxtGenerator.writeOptionsTxt(
            targetFile = File(gameDir, "options.txt"),
            profile = profile,
            minecraftVersion = minecraftVersion,
            forcePreferOpenGlBackend = forceOpenGl
        )

        val instance = SolarInstance(
            id = safeSlug,
            displayName = displayName.trim().ifBlank { "Minecraft $minecraftVersion" },
            minecraftVersion = minecraftVersion.trim(),
            loaderType = loaderType,
            fabricLoaderVersion = null,
            includeSolarBoostPack = includeSolarBoostPack && loaderType == ModLoaderType.FABRIC,
            performanceProfile = profile,
            status = InstanceReadyStatus.NOT_DOWNLOADED,
            installedModCount = countInstalledJarMods(gameDir)
        )
        saveInstanceMetadata(instance)
        return instance
    }

    fun applyProfileToInstance(
        instance: SolarInstance,
        newProfile: SolarPerformanceProfile
    ): SolarInstance {
        val gameDir = getGameDirectory(instance.id)
        gameDir.mkdirs()
        val forceOpenGl = instance.minecraftVersion.startsWith("26.") ||
            instance.minecraftVersion.startsWith("27.")

        OptionsTxtGenerator.writeOptionsTxt(
            targetFile = File(gameDir, "options.txt"),
            profile = newProfile,
            minecraftVersion = instance.minecraftVersion,
            forcePreferOpenGlBackend = forceOpenGl
        )

        val updated = instance.copy(performanceProfile = newProfile)
        saveInstanceMetadata(updated)
        return updated
    }

    fun updateInstanceInstallationState(
        instance: SolarInstance,
        status: InstanceReadyStatus,
        fabricLoaderVersion: String? = instance.fabricLoaderVersion
    ): SolarInstance {
        val gameDir = getGameDirectory(instance.id)
        val updated = instance.copy(
            status = status,
            fabricLoaderVersion = fabricLoaderVersion,
            installedModCount = countInstalledJarMods(gameDir)
        )
        saveInstanceMetadata(updated)
        return updated
    }

    fun deleteInstance(instanceId: String) {
        val dir = File(instancesRootDir, instanceId)
        if (dir.exists()) {
            dir.deleteRecursively()
        }
    }

    fun getInstanceDirectory(instanceId: String): File = File(instancesRootDir, instanceId)

    fun getGameDirectory(instanceId: String): File = File(getInstanceDirectory(instanceId), ".minecraft")

    fun listInstalledModFileNames(instanceId: String): List<String> {
        val modsDir = File(getGameDirectory(instanceId), "mods")
        return modsDir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".jar", ignoreCase = true) }
            ?.map { it.name }
            ?.sorted()
            .orEmpty()
    }

    private fun countInstalledJarMods(gameDir: File): Int {
        val modsDir = File(gameDir, "mods")
        return modsDir.listFiles()?.count { it.isFile && it.name.endsWith(".jar", ignoreCase = true) } ?: 0
    }

    private fun saveInstanceMetadata(instance: SolarInstance) {
        val dir = getInstanceDirectory(instance.id).apply { mkdirs() }
        val json = JSONObject().apply {
            put("id", instance.id)
            put("displayName", instance.displayName)
            put("minecraftVersion", instance.minecraftVersion)
            put("loaderType", instance.loaderType.id)
            put("fabricLoaderVersion", instance.fabricLoaderVersion ?: "")
            put("includeSolarBoostPack", instance.includeSolarBoostPack)
            put("performanceProfile", instance.performanceProfile.id)
            put("status", instance.status.name)
            put("createdAtEpochSec", instance.createdAtEpochSec)
        }
        // Escrita atômica: se o processo morrer no meio, o instance.json antigo
        // continua válido e a instância nunca "desaparece" do launcher.
        AtomicFiles.writeText(File(dir, "instance.json"), json.toString(2))
    }

    private fun parseInstanceJson(rawJson: String, dir: File): SolarInstance {
        val obj = JSONObject(rawJson)
        val loaderId = obj.optString("loaderType", ModLoaderType.FABRIC.id)
        val loader = ModLoaderType.entries.firstOrNull { it.id == loaderId } ?: ModLoaderType.FABRIC
        val profileId = obj.optString("performanceProfile", SolarPerformanceProfile.BALANCED.id)
        val profile = SolarPerformanceProfile.entries.firstOrNull { it.id == profileId }
            ?: SolarPerformanceProfile.BALANCED
        val statusName = obj.optString("status", InstanceReadyStatus.NOT_DOWNLOADED.name)
        val status = runCatching { InstanceReadyStatus.valueOf(statusName) }
            .getOrDefault(InstanceReadyStatus.NOT_DOWNLOADED)

        val gameDir = File(dir, ".minecraft")
        return SolarInstance(
            id = obj.optString("id", dir.name),
            displayName = obj.getString("displayName"),
            minecraftVersion = obj.getString("minecraftVersion"),
            loaderType = loader,
            fabricLoaderVersion = obj.optString("fabricLoaderVersion").takeIf { it.isNotBlank() },
            includeSolarBoostPack = obj.optBoolean("includeSolarBoostPack", true),
            performanceProfile = profile,
            status = status,
            installedModCount = countInstalledJarMods(gameDir),
            createdAtEpochSec = obj.optLong("createdAtEpochSec", 0L)
        )
    }

    private fun buildSafeSlug(displayName: String, mcVersion: String): String {
        val base = "${displayName.lowercase()}-${mcVersion.lowercase()}"
            .replace(Regex("[^a-z0-9._-]+"), "-")
            .trim('-')
            .take(40)
            .ifBlank { "solar-$mcVersion" }
        var candidate = base
        var suffix = 2
        while (File(instancesRootDir, candidate).exists()) {
            candidate = "$base-$suffix"
            suffix++
        }
        return candidate
    }
}

/**
 * Gerador real e não-destrutivo do `options.txt` do Minecraft: Java Edition.
 * Se o jogador já tiver atalhos de teclas/idioma/volume salvos, preserva todas as chaves customizadas
 * e sobrescreve apenas os parâmetros gráficos/desempenho do perfil Solar selecionado.
 */
object OptionsTxtGenerator {

    fun writeOptionsTxt(
        targetFile: File,
        profile: SolarPerformanceProfile,
        minecraftVersion: String,
        forcePreferOpenGlBackend: Boolean
    ) {
        val existingEntries = linkedMapOf<String, String>()
        if (targetFile.exists()) {
            targetFile.readLines(Charsets.UTF_8).forEach { line ->
                val idx = line.indexOf(':')
                if (idx > 0) {
                    val key = line.substring(0, idx).trim()
                    val value = line.substring(idx + 1).trim()
                    existingEntries[key] = value
                }
            }
        }

        // Padrões amigáveis para jogador brasileiro caso o arquivo esteja sendo criado do zero
        existingEntries.putIfAbsent("lang", "pt_br")
        existingEntries.putIfAbsent("guiScale", "3")
        existingEntries.putIfAbsent("rawMouseInput", "false")
        existingEntries.putIfAbsent("pauseOnLostFocus", "false")

        when (profile) {
            SolarPerformanceProfile.MAX_PERFORMANCE -> {
                existingEntries["renderDistance"] = "${profile.renderDistanceChunks}"
                existingEntries["simulationDistance"] = "${profile.simulationDistanceChunks}"
                existingEntries["maxFps"] = "${profile.targetFpsCap}"
                existingEntries["enableVsync"] = "false"
                existingEntries["graphicsMode"] = "0" // Fast
                existingEntries["particles"] = "2" // Minimal
                existingEntries["renderClouds"] = "\"false\""
                existingEntries["ao"] = "0" // Smooth Lighting OFF
                existingEntries["biomeBlendRadius"] = "0"
                existingEntries["entityShadows"] = "false"
                existingEntries["entityDistanceScaling"] = "0.6"
                existingEntries["mipmapLevels"] = "0"
            }

            SolarPerformanceProfile.BALANCED -> {
                existingEntries["renderDistance"] = "${profile.renderDistanceChunks}"
                existingEntries["simulationDistance"] = "${profile.simulationDistanceChunks}"
                existingEntries["maxFps"] = "${profile.targetFpsCap}"
                existingEntries["enableVsync"] = "true"
                existingEntries["graphicsMode"] = "0" // Fast
                existingEntries["particles"] = "1" // Decreased
                existingEntries["renderClouds"] = "\"fast\""
                existingEntries["ao"] = "1" // Smooth Lighting Minimum/Balanced
                existingEntries["biomeBlendRadius"] = "2"
                existingEntries["entityShadows"] = "false"
                existingEntries["entityDistanceScaling"] = "0.8"
                existingEntries["mipmapLevels"] = "2"
            }

            SolarPerformanceProfile.QUALITY -> {
                existingEntries["renderDistance"] = "${profile.renderDistanceChunks}"
                existingEntries["simulationDistance"] = "${profile.simulationDistanceChunks}"
                existingEntries["maxFps"] = "${profile.targetFpsCap}"
                existingEntries["enableVsync"] = "true"
                existingEntries["graphicsMode"] = "1" // Fancy
                existingEntries["particles"] = "0" // All
                existingEntries["renderClouds"] = "\"true\""
                existingEntries["ao"] = "2" // Smooth Lighting Maximum
                existingEntries["biomeBlendRadius"] = "3"
                existingEntries["entityShadows"] = "true"
                existingEntries["entityDistanceScaling"] = "1.0"
                existingEntries["mipmapLevels"] = "4"
            }
        }

        // Proteção automática para Minecraft 26.2+ na Adreno 610 (evita crash/lentidão no Vulkan 1.1)
        if (forcePreferOpenGlBackend || minecraftVersion.startsWith("26.")) {
            existingEntries["preferredGraphicsBackend"] = "\"opengl\""
        }

        targetFile.parentFile?.mkdirs()
        val serialized = buildString {
            existingEntries.forEach { (k, v) ->
                append(k).append(':').append(v).append('\n')
            }
        }
        AtomicFiles.writeText(targetFile, serialized)

        // Também grava metadados auxiliares de escala de resolução do Solar Client para a Etapa 4 (SurfaceView)
        val solarRenderConfig = JSONObject().apply {
            put("profileId", profile.id)
            put("resolutionScalePercent", profile.resolutionScalePercent)
            put("targetFpsCap", profile.targetFpsCap)
            put("minecraftVersion", minecraftVersion)
            put("preferOpenGlEs32", true)
            put("boostModsTarget", JSONArray(listOf("sodium", "lithium", "ferrite-core", "immediatelyfast", "entityculling")))
        }
        val configDir = File(targetFile.parentFile, "config").apply { mkdirs() }
        AtomicFiles.writeText(
            File(configDir, "solar_client_profile.json"),
            solarRenderConfig.toString(2)
        )
    }
}
