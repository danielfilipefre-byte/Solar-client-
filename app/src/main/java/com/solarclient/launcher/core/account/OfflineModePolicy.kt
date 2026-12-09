package com.solarclient.launcher.core.account

/**
 * Modelo de políticas e textos transparentes de conta para a Etapa 2.
 *
 * REGRA DE CONFORMIDADE (EULA MOJANG):
 * - O padrão é sempre o login oficial da Microsoft via código na tela (Device Code OAuth2).
 * - O Modo Offline Legítimo permanece BLOQUEADO até que pelo menos uma conta Microsoft oficial
 *   com licença válida de Minecraft: Java Edition seja validada neste aparelho.
 * - Na Etapa 2, apenas o desenho e o texto educativo/regras de bloqueio estão ativos;
 *   a comunicação real com a API Microsoft/Xbox/Minecraft entra na Etapa 3.
 */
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

    val allowedUsesPt: List<String> = listOf(
        "Jogar seus mundos de um jogador (Singleplayer) quando estiver sem internet, em viagens ou economizando dados móveis.",
        "Testar mods, configurações gráficas e versões diferentes com rapidez.",
        "Jogar em rede local (LAN / mesmo Wi-Fi) em casa ou em servidores privados de estudo/teste seus que estejam com \"online-mode=false\"."
    )

    val clearLimitationsPt: List<String> = listOf(
        "NÃO entra em servidores oficiais ou públicos com \"online-mode\" ligado (como Hypixel e servidores originais).",
        "NÃO carrega sua skin nem sua capa oficial da internet enquanto estiver sem conexão.",
        "NÃO permite falsificar a identidade de outros jogadores, trocar UUID escondido nem burlar verificação de licença."
    )
}
