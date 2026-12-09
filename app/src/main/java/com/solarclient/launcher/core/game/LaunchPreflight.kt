package com.solarclient.launcher.core.game

import com.solarclient.launcher.core.account.OfflineLaunchSession
import com.solarclient.launcher.core.security.ValidatedMinecraftAccount
import com.solarclient.launcher.core.version.MinecraftCompatibilityCatalog
import com.solarclient.launcher.core.version.RequiredJavaRuntime
import java.io.File

enum class PreflightSeverity { OK, WARNING, BLOCKER }

data class PreflightCheck(
    val titlePt: String,
    val detailPt: String,
    val severity: PreflightSeverity,
    val fixActionPt: String? = null
)

data class PreflightResult(
    val checks: List<PreflightCheck>
) {
    val hasBlocker: Boolean
        get() = checks.any { it.severity == PreflightSeverity.BLOCKER }

    val blockerCount: Int
        get() = checks.count { it.severity == PreflightSeverity.BLOCKER }

    val warningCount: Int
        get() = checks.count { it.severity == PreflightSeverity.WARNING }

    /** Texto único em português, pronto para mostrar antes do botão "Jogar". */
    fun summaryPt(): String {
        if (hasBlocker) {
            val blockers = checks.filter { it.severity == PreflightSeverity.BLOCKER }
            return "Não é possível jogar ainda:\n" + blockers.joinToString("\n") {
                "• ${it.titlePt}: ${it.detailPt}" + (it.fixActionPt?.let { fix -> " → $fix" } ?: "")
            }
        }
        return if (warningCount > 0) {
            "Tudo pronto, com $warningCount aviso(s). O jogo pode abrir."
        } else {
            "Tudo pronto para jogar."
        }
    }
}

/**
 * Pré-voo de lançamento: checa tudo o que pode impedir o jogo de abrir **antes** de
 * gastar 30 segundos carregando a JVM.
 *
 * Cada checagem tem severidade explícita:
 *  - `BLOCKER`: sem isso o jogo com certeza não abre (arquivos ausentes, sem conta).
 *  - `WARNING`: abre, mas pode ficar ruim (RAM apertada, temperatura alta, armazenamento).
 *  - `OK`: tudo certo.
 *
 * A regra de OutOfMemory/Android/LMK (RAM) usa o mesmo cálculo de [SafeMemoryCalculator].
 */
object LaunchPreflight {

    const val MIN_FREE_STORAGE_MB = 900L

    data class Inputs(
        val minecraftVersion: String,
        val versionJsonFile: File?,
        val clientJarFile: File?,
        val assetsObjectsDir: File?,
        val librariesDir: File?,
        val javaRuntimeDir: File?,
        val validatedAccount: ValidatedMinecraftAccount?,
        val offlineSession: OfflineLaunchSession?,
        val recommendedHeapMb: Int,
        val maxSafeHeapMb: Int,
        val freeStorageMb: Long,
        val batteryTemperatureC: Float?,
        val thermalSeverityPercent: Int,
        val isCharging: Boolean
    )

    fun run(inputs: Inputs): PreflightResult {
        val checks = mutableListOf<PreflightCheck>()

        // 1) Arquivos do jogo
        checks.add(
            when {
                inputs.versionJsonFile?.exists() != true -> PreflightCheck(
                    titlePt = "Versão do Minecraft não baixada",
                    detailPt = "O arquivo ${inputs.minecraftVersion}.json não está no aparelho.",
                    severity = PreflightSeverity.BLOCKER,
                    fixActionPt = "Toque em \"Baixar Oficial\" na instância."
                )

                inputs.clientJarFile?.exists() != true -> PreflightCheck(
                    titlePt = "client.jar ausente",
                    detailPt = "O jar oficial do Minecraft ${inputs.minecraftVersion} não foi encontrado.",
                    severity = PreflightSeverity.BLOCKER,
                    fixActionPt = "Toque em \"Baixar Oficial\" para baixar de novo (com SHA-1 verificado)."
                )

                else -> PreflightCheck(
                    titlePt = "Arquivos do jogo",
                    detailPt = "Versão $\\{inputs.minecraftVersion} presente e verificável.",
                    severity = PreflightSeverity.OK
                )
            }
        )

        // 2) Assets (sons/ícones)
        val assetsDir = inputs.assetsObjectsDir
        val assetsOk = assetsDir != null && assetsDir.isDirectory &&
            (assetsDir.listFiles()?.isNotEmpty() == true)
        checks.add(
            if (assetsOk) {
                PreflightCheck(
                    titlePt = "Sons e ícones",
                    detailPt = "Pasta assets/objects encontrada.",
                    severity = PreflightSeverity.OK
                )
            } else {
                PreflightCheck(
                    titlePt = "Sons e ícones ausentes",
                    detailPt = "Sem assets o jogo abre mudo e com ícones em branco.",
                    severity = PreflightSeverity.BLOCKER,
                    fixActionPt = "Baixe novamente a instância para buscar os assets oficiais."
                )
            }
        )

        // 3) Bibliotecas
        checks.add(
            if (inputs.librariesDir?.isDirectory == true) {
                PreflightCheck(
                    titlePt = "Bibliotecas Java",
                    detailPt = "Pasta libraries encontrada.",
                    severity = PreflightSeverity.OK
                )
            } else {
                PreflightCheck(
                    titlePt = "Bibliotecas Java ausentes",
                    detailPt = "O classpath do jogo está incompleto.",
                    severity = PreflightSeverity.BLOCKER,
                    fixActionPt = "Toque em \"Reverificar SHA\" na instância."
                )
            }
        )

        // 4) Runtime Java correto para a versão
        val (expectedJava, renderer) =
            MinecraftCompatibilityCatalog.resolveRuntimeForAnyVersion(inputs.minecraftVersion)
        val javaOk = inputs.javaRuntimeDir != null &&
            (File(inputs.javaRuntimeDir, "bin/java").exists() ||
                File(inputs.javaRuntimeDir, "jre/bin/java").exists())
        checks.add(
            if (javaOk) {
                PreflightCheck(
                    titlePt = "Java ${expectedJava.majorVersion} (ARM64)",
                    detailPt = "Runtime instalado e renderizador recomendado: ${renderer.name}.",
                    severity = PreflightSeverity.OK
                )
            } else {
                PreflightCheck(
                    titlePt = "Java ${expectedJava.majorVersion} não instalado",
                    detailPt = "O Minecraft $\\{inputs.minecraftVersion} precisa do " +
                        "${expectedJava.displayLabel}.",
                    severity = PreflightSeverity.BLOCKER,
                    fixActionPt = "O Solar Client baixa automaticamente no primeiro \"Jogar\"."
                )
            }
        )

        // 5) Conta
        val hasSession = inputs.validatedAccount != null || inputs.offlineSession != null
        checks.add(
            when {
                inputs.validatedAccount != null -> PreflightCheck(
                    titlePt = "Conta Microsoft validada",
                    detailPt = "Licença de Minecraft: Java Edition confirmada neste aparelho.",
                    severity = PreflightSeverity.OK
                )

                inputs.offlineSession != null -> PreflightCheck(
                    titlePt = "Modo Offline Legítimo ativo",
                    detailPt = "Sessão local para ${inputs.offlineSession.username} (singleplayer/LAN).",
                    severity = PreflightSeverity.WARNING
                )

                else -> PreflightCheck(
                    titlePt = "Nenhuma conta ativa",
                    detailPt = "É preciso entrar com a conta Microsoft (ou liberar o modo offline).",
                    severity = PreflightSeverity.BLOCKER,
                    fixActionPt = "Abra a aba Contas."
                )
            }
        )

        // 6) Memória
        val heap = inputs.recommendedHeapMb
        checks.add(
            when {
                heap > inputs.maxSafeHeapMb -> PreflightCheck(
                    titlePt = "Memória acima do seguro",
                    detailPt = "Heap de $\\{heap} MB maior que o teto seguro " +
                        "($\\{inputs.maxSafeHeapMb} MB) para este aparelho.",
                    severity = PreflightSeverity.BLOCKER,
                    fixActionPt = "Escolha o perfil Equilibrado."
                )

                heap < 1024 -> PreflightCheck(
                    titlePt = "Memória muito baixa",
                    detailPt = "Heap de $\\{heap} MB pode causar fechamento ao carregar chunks.",
                    severity = PreflightSeverity.WARNING,
                    fixActionPt = "Feche outros aplicativos antes de jogar."
                )

                else -> PreflightCheck(
                    titlePt = "Memória segura",
                    detailPt = "Heap de $\\{heap} MB dentro do teto de $\\{inputs.maxSafeHeapMb} MB.",
                    severity = PreflightSeverity.OK
                )
            }
        )

        // 7) Armazenamento
        checks.add(
            if (inputs.freeStorageMb >= MIN_FREE_STORAGE_MB) {
                PreflightCheck(
                    titlePt = "Armazenamento",
                    detailPt = "${inputs.freeStorageMb} MB livres.",
                    severity = PreflightSeverity.OK
                )
            } else {
                PreflightCheck(
                    titlePt = "Pouco espaço livre",
                    detailPt = "Apenas ${inputs.freeStorageMb} MB livres (recomendado: " +
                        "$MIN_FREE_STORAGE_MB MB).",
                    severity = PreflightSeverity.WARNING,
                    fixActionPt = "Libere espaço antes de jogar."
                )
            }
        )

        // 8) Térmico
        val temp = inputs.batteryTemperatureC
        checks.add(
            when {
                inputs.thermalSeverityPercent >= 70 -> PreflightCheck(
                    titlePt = "Celular muito quente",
                    detailPt = "O sistema já está limitando o desempenho. FPS vai cair.",
                    severity = PreflightSeverity.WARNING,
                    fixActionPt = "Deixe esfriar 2 minutos, tire a capa e jogue sem carregar."
                )

                temp != null && temp >= 42f -> PreflightCheck(
                    titlePt = "Temperatura elevada",
                    detailPt = "Bateria a $temp °C. Pode haver redução de FPS.",
                    severity = PreflightSeverity.WARNING,
                    fixActionPt = "Reduza a resolução para 65% no perfil Desempenho Máximo."
                )

                else -> PreflightCheck(
                    titlePt = "Temperatura",
                    detailPt = if (temp != null) {
                        "Bateria a $temp °C, dentro do normal."
                    } else {
                        "Não informado pelo Android (sensor restrito nesta ROM)."
                    },
                    severity = PreflightSeverity.OK
                )
            }
        )

        return PreflightResult(checks)
    }

    /** Nome amigável da JRE esperada para a versão. */
    fun expectedJavaFor(version: String): RequiredJavaRuntime =
        MinecraftCompatibilityCatalog.resolveRuntimeForAnyVersion(version).first
}
