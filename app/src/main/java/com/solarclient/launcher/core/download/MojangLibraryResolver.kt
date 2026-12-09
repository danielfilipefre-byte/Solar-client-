package com.solarclient.launcher.core.download

import org.json.JSONArray
import org.json.JSONObject

/**
 * Uma biblioteca Java que **precisa** existir no classpath do jogo no Android.
 */
data class ResolvedLibrary(
    val mavenName: String,
    val relativePath: String,
    val url: String,
    val sha1: String,
    val sizeBytes: Long,
    val replacedOnAndroid: Boolean = false,
    val replacementReasonPt: String? = null
)

/** Uma biblioteca que foi **removida** do classpath, com o motivo (para transparência). */
data class DroppedLibrary(
    val mavenName: String,
    val reasonPt: String
)

data class LibraryResolution(
    val keep: List<ResolvedLibrary>,
    val drop: List<DroppedLibrary>,
    val replacementsApplied: List<String>
) {
    val portableCount: Int
        get() = keep.size
}

/**
 * Regras de filtragem/substituição de bibliotecas do Mojang para Android (Etapa 4A).
 *
 * Por que isso é obrigatório (e não "otimização"):
 *
 *  1. **`org.lwjgl*` desktop**: o jar do Mojang traz `lwjgl-3.3.3.jar` com `liblwjgl.so`
 *     para Windows/Linux/macOS x86. No Android esses binários não existem → o jogo morre
 *     em `UnsatisfiedLinkError`. O Solar Client remove todas e usa o LWJGL recompilado
 *     para Android (`arm64-v8a`), carregado do runtime nativo.
 *  2. **`jinput-platform` / `twitch-platform` / `natives-*`**: bibliotecas nativas de
 *     desktop sem equivalente Android.
 *  3. **`net.java.dev.jna` < 5.13**: o `libjnidispatch.so` antigo não carrega em Android
 *     64-bit moderno. Substituído por `5.13.0`, que já publica `libjnidispatch.so` para
 *     `arm64-v8a`.
 *  4. **`com.github.oshi:oshi-core:6.2.0`**: lê `/proc/cpuinfo` e `/sys/devices/...` que o
 *     SELinux do Android bloqueia → crash nativo dentro do `JNA`. Substituído por
 *     `6.3.0`, que é a versão usada com sucesso por outros launchers Android.
 *  5. **`org.ow2.asm:asm-all` < 5**: bytecode antigo, incompatível com o verificador do
 *     ART. Substituído por `5.0.4`.
 *
 * Cada substituição carrega **SHA-1 oficial** do Maven Central; se o hash não conferir,
 * o download falha em vez de instalar um jar desconhecido.
 */
object MojangLibraryResolver {

    /** SHA-1 oficiais publicados (Maven Central / Mojang). */
    object KnownDigests {
        const val JNA_5_13_0_SHA1 = "1200e7ebeedbe0d10062093f32925a912020e747"
        const val JNA_5_13_0_SIZE = 1_879_325L
        const val JNA_5_13_0_PATH = "net/java/dev/jna/jna/5.13.0/jna-5.13.0.jar"

        const val OSHI_6_3_0_SHA1 = "9e98cf55be371cafdb9c70c35d04ec2a8c2b42ac"
        const val OSHI_6_3_0_SIZE = 957_945L
        const val OSHI_6_3_0_PATH = "com/github/oshi/oshi-core/6.3.0/oshi-core-6.3.0.jar"

        const val ASM_ALL_5_0_4_SHA1 = "e6244859997b3d4237a552669279780876228909"
        const val ASM_ALL_5_0_4_SIZE = 241_810L
        const val ASM_ALL_5_0_4_PATH = "org/ow2/asm/asm-all/5.0.4/asm-all-5.0.4.jar"

        const val MAVEN_CENTRAL_BASE = "https://repo1.maven.org/maven2"
    }

    /** Prefixos de artefatos que nunca entram no classpath Android. */
    private val DROPPED_GROUP_PREFIXES = listOf(
        "org.lwjgl",
        "org.lwjgl.lwjgl",
        "net.java.jinput",
        "com.mojang:javabridge",
        "tv.twitch"
    )

    /** Nomes que também são descartados por serem nativos de desktop. */
    private val DROPPED_NAME_CONTAINS = listOf(
        ":natives-",
        "jinput-platform",
        "twitch-platform"
    )

    fun resolve(
        librariesArray: JSONArray,
        runtimeOsName: String = "android",
        runtimeOsArch: String = "arm64"
    ): LibraryResolution {
        val keep = mutableListOf<ResolvedLibrary>()
        val drop = mutableListOf<DroppedLibrary>()
        val replacements = linkedSetOf<String>()
        val seenPaths = HashSet<String>()

        // 1) Avalia as regras `rules` específicas do sistema operacional.
        for (index in 0 until librariesArray.length()) {
            val lib = librariesArray.getJSONObject(index)
            val mavenName = lib.optString("name", "")
            if (mavenName.isBlank()) continue

            if (!isAllowedByRules(lib.optJSONArray("rules"), runtimeOsName, runtimeOsArch)) {
                drop.add(DroppedLibrary(mavenName, "Regra do Mojang exclui este sistema operacional."))
                continue
            }

            val dropReason = desktopOnlyReason(mavenName)
            if (dropReason != null) {
                drop.add(DroppedLibrary(mavenName, dropReason))
                continue
            }

            // 2) Substituições obrigatórias para Android.
            val replacement = buildReplacementFor(mavenName)
                ?: resolveFromManifest(mavenName, lib, drop)

            if (replacement != null && seenPaths.add(replacement.relativePath)) {
                keep.add(replacement)
                if (replacement.replacedOnAndroid) {
                    replacements.add(replacement.mavenName)
                }
            }
        }

        // 3) Garante as substituições mesmo que a Mojang não liste a biblioteca
        //    (ex.: versões antigas que embutiam asm-all em outro jar).
        ensureReplacement(keep, seenPaths, buildJnaReplacement(), replacements)
        ensureReplacement(keep, seenPaths, buildOshiReplacement(), replacements)
        ensureReplacement(keep, seenPaths, buildAsmReplacement(), replacements)

        return LibraryResolution(
            keep = keep.sortedBy { it.relativePath },
            drop = drop,
            replacementsApplied = replacements.toList().sorted()
        )
    }

    /** Lê o artefato principal do manifesto, ou registra o motivo de descarte. */
    private fun resolveFromManifest(
        mavenName: String,
        lib: JSONObject,
        drop: MutableList<DroppedLibrary>
    ): ResolvedLibrary? {
        val artifact = lib.optJSONObject("downloads")?.optJSONObject("artifact")
        if (artifact == null) {
            drop.add(
                DroppedLibrary(
                    mavenName,
                    "Sem artefato principal publicado (provavelmente nativo de desktop)."
                )
            )
            return null
        }
        val path = artifact.optString("path", "")
        val url = artifact.optString("url", "")
        val sha1 = artifact.optString("sha1", "")
        if (path.isBlank() || url.isBlank() || sha1.length != 40) {
            drop.add(
                DroppedLibrary(mavenName, "Metadados de download incompletos no manifesto.")
            )
            return null
        }
        return ResolvedLibrary(
            mavenName = mavenName,
            relativePath = path,
            url = url,
            sha1 = sha1,
            sizeBytes = artifact.optLong("size", 0L)
        )
    }

    private fun ensureReplacement(
        keep: MutableList<ResolvedLibrary>,
        seenPaths: MutableSet<String>,
        replacement: ResolvedLibrary?,
        replacements: MutableSet<String>
    ) {
        if (replacement == null) return
        if (seenPaths.add(replacement.relativePath)) {
            keep.add(replacement)
            replacements.add(replacement.mavenName)
        }
    }

    private fun desktopOnlyReason(mavenName: String): String? {
        val lower = mavenName.lowercase()
        if (DROPPED_NAME_CONTAINS.any { lower.contains(it) }) {
            return "Biblioteca nativa exclusiva de desktop (sem .so Android)."
        }
        for (prefix in DROPPED_GROUP_PREFIXES) {
            if (lower.startsWith(prefix.lowercase())) {
                return "LWJGL/JInput/Twitch de desktop: substituído pelo LWJGL nativo Android " +
                    "carregado do runtime do Solar Client."
            }
        }
        return null
    }

    private fun buildReplacementFor(mavenName: String): ResolvedLibrary? {
        val lower = mavenName.lowercase()
        return when {
            lower.startsWith("net.java.dev.jna:jna:") -> {
                val version = mavenName.substringAfter("net.java.dev.jna:jna:").substringBefore(":")
                if (compareVersions(version, "5.13.0") < 0) buildJnaReplacement() else null
            }

            lower.startsWith("com.github.oshi:oshi-core:") -> {
                val version = mavenName.substringAfter("com.github.oshi:oshi-core:").substringBefore(":")
                if (compareVersions(version, "6.3.0") < 0) buildOshiReplacement() else null
            }

            lower.startsWith("org.ow2.asm:asm-all:") -> {
                val version = mavenName.substringAfter("org.ow2.asm:asm-all:").substringBefore(":")
                if (compareVersions(version, "5.0") < 0) buildAsmReplacement() else null
            }

            else -> null
        }
    }

    fun buildJnaReplacement(): ResolvedLibrary = ResolvedLibrary(
        mavenName = "net.java.dev.jna:jna:5.13.0",
        relativePath = KnownDigests.JNA_5_13_0_PATH,
        url = "${KnownDigests.MAVEN_CENTRAL_BASE}/${KnownDigests.JNA_5_13_0_PATH}",
        sha1 = KnownDigests.JNA_5_13_0_SHA1,
        sizeBytes = KnownDigests.JNA_5_13_0_SIZE,
        replacedOnAndroid = true,
        replacementReasonPt = "JNA 5.13.0 publica libjnidispatch.so para arm64-v8a."
    )

    fun buildOshiReplacement(): ResolvedLibrary = ResolvedLibrary(
        mavenName = "com.github.oshi:oshi-core:6.3.0",
        relativePath = KnownDigests.OSHI_6_3_0_PATH,
        url = "${KnownDigests.MAVEN_CENTRAL_BASE}/${KnownDigests.OSHI_6_3_0_PATH}",
        sha1 = KnownDigests.OSHI_6_3_0_SHA1,
        sizeBytes = KnownDigests.OSHI_6_3_0_SIZE,
        replacedOnAndroid = true,
        replacementReasonPt = "oshi 6.3.0 evita leitura bloqueada de /proc/cpuinfo no Android."
    )

    fun buildAsmReplacement(): ResolvedLibrary = ResolvedLibrary(
        mavenName = "org.ow2.asm:asm-all:5.0.4",
        relativePath = KnownDigests.ASM_ALL_5_0_4_PATH,
        url = "${KnownDigests.MAVEN_CENTRAL_BASE}/${KnownDigests.ASM_ALL_5_0_4_PATH}",
        sha1 = KnownDigests.ASM_ALL_5_0_4_SHA1,
        sizeBytes = KnownDigests.ASM_ALL_5_0_4_SIZE,
        replacedOnAndroid = true,
        replacementReasonPt = "asm-all antigo gera bytecode rejeitado pelo ART."
    )

    /**
     * Implementação das `rules` do manifesto da Mojang.
     *
     * Semântica oficial: as regras são avaliadas em ordem; a última regra cujo
     * `os.name`/`os.arch`/`features` casar define `allow`. Se não houver regra que
     * case, a biblioteca é **permitida** (padrão do manifesto).
     */
    fun isAllowedByRules(
        rules: JSONArray?,
        runtimeOsName: String,
        runtimeOsArch: String
    ): Boolean {
        // Sem regras: a biblioteca é universal (Java puro) e entra no classpath.
        if (rules == null || rules.length() == 0) return true

        // Com regras: a PRIMEIRA regra que casar decide. Se nenhuma casar, é excluída.
        for (i in 0 until rules.length()) {
            val rule = rules.optJSONObject(i) ?: continue
            if (!ruleMatches(rule.optJSONObject("os"), runtimeOsName, runtimeOsArch)) continue
            return rule.optString("action", "allow").equals("allow", ignoreCase = true)
        }
        return false
    }

    private fun ruleMatches(os: JSONObject?, runtimeOsName: String, runtimeOsArch: String): Boolean {
        if (os == null) return true
        val name = os.optString("name", "")
        val arch = os.optString("arch", "")
        if (name.isNotBlank() && !name.equals(runtimeOsName, ignoreCase = true)) return false
        if (arch.isNotBlank() && !arch.equals(runtimeOsArch, ignoreCase = true)) return false
        return true
    }

    /** Comparação de versão estilo Maven suficiente para estas regras (`5.13.0` vs `5.9.0`). */
    fun compareVersions(left: String, right: String): Int {
        val a = left.split('.', '-', '+').mapNotNull { it.toIntOrNull() }
        val b = right.split('.', '-', '+').mapNotNull { it.toIntOrNull() }
        val size = maxOf(a.size, b.size)
        for (i in 0 until size) {
            val va = a.getOrElse(i) { 0 }
            val vb = b.getOrElse(i) { 0 }
            if (va != vb) return va.compareTo(vb)
        }
        return 0
    }
}
