package com.solarclient.launcher.core.account

import com.solarclient.launcher.core.security.ValidatedMinecraftAccount

/**
 * Modelo de políticas e sessão de conta (Etapa 3).
 *
 * REGRAS INEGOCIÁVEIS DE CONFORMIDADE (EULA MOJANG):
 * 1. O padrão é sempre o login oficial da Microsoft via código na tela (Device Code OAuth2).
 * 2. O Modo Offline Legítimo permanece BLOQUEADO até que pelo menos uma conta Microsoft oficial
 *    com licença válida de Minecraft: Java Edition seja validada neste aparelho.
 * 3. Quando ativado, o Modo Offline Legítimo usa EXCLUSIVAMENTE o mesmo nome (`minecraftUsername`) e
 *    UUID (`minecraftUuid`) oficiais da conta validada neste aparelho, com token nulo/offline ("0")
 *    para jogar sem internet — não há campo para inventar outro nome, falsificar outro jogador nem
 *    tentar entrar em servidores `online-mode=true`.
 */
data class OfflineLaunchSession(
    val username: String,
    val uuid: String,
    val accessToken: String = "0",
    val userType: String = "msa_offline_verified"
)

object OfflineModePolicy {

    const val OFFICIAL_AUTH_HEADLINE =
        "Login Oficial Microsoft (Padrão)"

    const val OFFICIAL_AUTH_DESCRIPTION =
        "Entre com sua conta Microsoft que possui o Minecraft: Java Edition usando um código rápido na tela " +
            "(microsoft.com/link), sem precisar digitar sua senha dentro do aplicativo."

    const val OFFLINE_MODE_TITLE =
        "Modo Offline Legítimo (Desbloqueado após validar sua conta oficial)"

    const val OFFLINE_UNLOCK_REQUIREMENT =
        "Por respeito às regras oficiais do Minecraft (EULA da Mojang), o Modo Offline fica trancado até você " +
            "validar pelo menos uma vez neste celular uma conta Microsoft que tenha o Minecraft: Java Edition comprado."

    const val AZURE_MOJANG_APPROVAL_EXPLANATION =
        "Nota oficial importante: a Microsoft exige um Application (client) ID gratuito no portal Azure " +
            "(Personal Microsoft accounts only + Allow public client flows = Yes) E aprovação gratuita desse ID pela Mojang " +
            "em https://aka.ms/mce-reviewappid para acessar api.minecraftservices.com."

    val allowedUsesPt: List<String> = listOf(
        "Jogar seus mundos de um jogador (Singleplayer) quando estiver sem internet, em viagens ou economizando dados móveis.",
        "Testar mods, configurações gráficas e versões diferentes com rapidez.",
        "Jogar em rede local (LAN / mesmo Wi-Fi) em casa ou em servidores privados seus que estejam com \"online-mode=false\"."
    )

    val clearLimitationsPt: List<String> = listOf(
        "NÃO entra em servidores oficiais ou públicos com \"online-mode\" ligado (como Hypixel e servidores originais).",
        "NÃO carrega sua skin nem sua capa oficial da internet enquanto estiver sem conexão.",
        "NÃO permite falsificar a identidade de outros jogadores, trocar UUID escondido nem burlar verificação de licença."
    )

    fun canUseLegitimateOfflineMode(account: ValidatedMinecraftAccount?): Boolean {
        return account != null &&
            account.ownsJavaEditionConfirmed &&
            account.minecraftUsername.isNotBlank() &&
            account.minecraftUuid.isNotBlank()
    }

    /**
     * Cria a sessão offline legítima preservando estritamente a identidade já validada do dono do aparelho.
     * Retorna `null` se nenhuma conta Microsoft com Minecraft Java tiver sido validada.
     */
    fun createLegitimateOfflineSession(account: ValidatedMinecraftAccount?): OfflineLaunchSession? {
        if (!canUseLegitimateOfflineMode(account)) return null
        val verified = account ?: return null
        return OfflineLaunchSession(
            username = verified.minecraftUsername,
            uuid = verified.minecraftUuid
        )
    }
}
