package com.solarclient.launcher.core.diagnostics

/**
 * Tradução de erros técnicos para **português simples**, dizendo o que aconteceu e o que fazer.
 *
 * Regra do projeto: nunca mostrar "Exception in thread main java.lang.OutOfMemoryError"
 * cru para o jogador. Ele precisa ler "O jogo ficou sem memória. Abra Perfis & FPS e
 * escolha Equilibrado."
 */
data class TranslatedError(
    val titlePt: String,
    val happenedPt: String,
    val whatToDoPt: String,
    val code: String
)

object PortugueseErrorTranslator {

    private val rules: List<Pair<Regex, TranslatedError>> = listOf(
        Regex("(?i)OutOfMemoryError|java\\.lang\\.OutOfMemory|GC overhead limit") to TranslatedError(
            titlePt = "O jogo ficou sem memória",
            happenedPt = "O Minecraft pediu mais memória do que o aparelho conseguiu liberar " +
                "e o Android encerrou o processo para não travar o celular.",
            whatToDoPt = "Abra Perfis & FPS, escolha \"Equilibrado\" e feche outros aplicativos. " +
                "Se continuar, reduza a distância de renderização na instância.",
            code = "SOLAR-MEM-001"
        ),
        Regex("(?i)UnsatisfiedLinkError|dlopen failed|couldn't find \"lib") to TranslatedError(
            titlePt = "Faltou uma biblioteca nativa",
            happenedPt = "Uma biblioteca nativa do motor (por exemplo LWJGL, MobileGlues ou OpenAL) " +
                "não foi encontrada no aparelho.",
            whatToDoPt = "Vá em Instâncias e toque em \"Baixar Oficial\" novamente para reparar os " +
                "arquivos. Se persistir, exporte o diagnóstico e envie para nós.",
            code = "SOLAR-NATIVE-002"
        ),
        Regex("(?i)GL_INVALID|GL error|EGL_BAD|Failed to create (EGL|GL)") to TranslatedError(
            titlePt = "O driver gráfico recusou o pedido",
            happenedPt = "O aparelho não aceitou a configuração de OpenGL ES pedida pelo jogo " +
                "(comum em drivers antigos ou ao trocar de renderizador).",
            whatToDoPt = "Em Instâncias, escolha o perfil \"Desempenho Máximo\" (65% de resolução) " +
                "e tente novamente. Se o problema continuar, troque o renderizador para MobileGlues.",
            code = "SOLAR-GPU-003"
        ),
        Regex("(?i)UnknownHost|Unable to resolve host|No address associated with hostname") to TranslatedError(
            titlePt = "Sem conexão com a internet",
            happenedPt = "O aparelho não conseguiu encontrar o servidor oficial (Mojang, Fabric ou Modrinth).",
            whatToDoPt = "Confira se o Wi-Fi/dados móveis estão ligados e tente novamente. " +
                "Downloads já iniciados continuam de onde pararam.",
            code = "SOLAR-NET-004"
        ),
        Regex("(?i)SocketTimeout|Read timed out|connect timed out") to TranslatedError(
            titlePt = "A internet está muito lenta",
            happenedPt = "A conexão demorou mais do que o limite para responder.",
            whatToDoPt = "Aproxime-se do roteador ou use Wi-Fi. Toque em \"Baixar Oficial\" de novo: " +
                "o download continua do ponto onde parou.",
            code = "SOLAR-NET-005"
        ),
        Regex("(?i)HTTP 403|Invalid app registration|aka\\.ms/mce-reviewappid") to TranslatedError(
            titlePt = "O login da Microsoft ainda não foi aprovado",
            happenedPt = "O identificador do aplicativo (Client ID) usado no login ainda está em " +
                "análise pela Mojang/Microsoft.",
            whatToDoPt = "Aguarde a aprovação ou use um Client ID já aprovado na aba Contas. " +
                "Detalhes em aka.ms/mce-reviewappid.",
            code = "SOLAR-AUTH-006"
        ),
        Regex("(?i)HTTP 401|Unauthorized|Invalid token|expired") to TranslatedError(
            titlePt = "Sua sessão expirou",
            happenedPt = "O token de acesso venceu (a Microsoft renova a cada poucas horas).",
            whatToDoPt = "Saia da conta e entre novamente na aba Contas.",
            code = "SOLAR-AUTH-007"
        ),
        Regex("(?i)HTTP 404|Not Found") to TranslatedError(
            titlePt = "O arquivo não existe mais no servidor",
            happenedPt = "O endereço oficial respondeu que o arquivo não está mais disponível " +
                "(pode ter sido substituído por outra versão).",
            whatToDoPt = "Atualize o catálogo da Mojang na aba Instâncias e tente baixar de novo.",
            code = "SOLAR-NET-008"
        ),
        Regex("(?i)SHA-1|SHA-512|integridade|hash") to TranslatedError(
            titlePt = "Um arquivo chegou corrompido",
            happenedPt = "A verificação de segurança (hash) não bateu: o arquivo baixado está " +
                "diferente do oficial.",
            whatToDoPt = "Tente baixar novamente em uma rede estável. O Solar Client já apagou o " +
                "arquivo inválido para sua segurança.",
            code = "SOLAR-INTEGRITY-009"
        ),
        Regex("(?i)No space left|ENOSPC|disk full") to TranslatedError(
            titlePt = "O armazenamento do celular encheu",
            happenedPt = "Não há espaço livre suficiente para baixar o Minecraft e o Java.",
            whatToDoPt = "Libere pelo menos 2 GB em \"Armazenamento\" e tente de novo.",
            code = "SOLAR-STORAGE-010"
        ),
        Regex("(?i)Address already in use|EADDRINUSE") to TranslatedError(
            titlePt = "Já existe um jogo aberto",
            happenedPt = "Uma instância anterior do jogo ainda está rodando em segundo plano.",
            whatToDoPt = "Feche o jogo pelos recentes do Android e abra novamente.",
            code = "SOLAR-RUNTIME-011"
        ),
        Regex("(?i)Session ID is|Failed to verify username|invalid session") to TranslatedError(
            titlePt = "O servidor não aceitou a sessão",
            happenedPt = "O servidor multiplayer exige uma sessão online válida da Microsoft.",
            whatToDoPt = "Entre com a conta Microsoft na aba Contas (o Modo Offline Legítimo só " +
                "funciona em servidores offline/LAN).",
            code = "SOLAR-MP-012"
        ),
        Regex("(?i)UnsupportedClassVersion|class file version") to TranslatedError(
            titlePt = "Versão de Java incompatível",
            happenedPt = "O jogo ou um mod foi compilado para uma versão de Java diferente da instalada.",
            whatToDoPt = "O Solar Client escolhe o Java automaticamente pela versão do Minecraft. " +
                "Apague a instância e crie de novo para corrigir.",
            code = "SOLAR-JAVA-013"
        ),
        Regex("(?i)Fabric.*(failed|error)|Mixin.*(failed|apply)") to TranslatedError(
            titlePt = "Um mod ou o Fabric não carregou",
            happenedPt = "O Fabric Loader encontrou um mod incompatível com a versão do Minecraft.",
            whatToDoPt = "Desative o Solar Boost Pack ao criar a instância, ou remova o mod mais " +
                "recente da pasta mods.",
            code = "SOLAR-MOD-014"
        ),
        Regex("(?i)exit code [1-9]|exited with code") to TranslatedError(
            titlePt = "O jogo fechou sozinho",
            happenedPt = "O processo do Minecraft terminou com erro antes de mostrar a tela inicial.",
            whatToDoPt = "Abra o Centro de Logs, toque em \"Exportar diagnóstico\" e envie o arquivo " +
                "para nós. O log já vem sem tokens nem dados pessoais.",
            code = "SOLAR-RUNTIME-015"
        )
    )

    /** Fallback honesto: não inventa causa, mas dá o próximo passo. */
    private val fallback = TranslatedError(
        titlePt = "Algo deu errado",
        happenedPt = "O Solar Client encontrou um erro que ainda não tem tradução automática.",
        whatToDoPt = "Toque em \"Exportar diagnóstico\" no Centro de Logs e envie o arquivo. " +
            "Ele não contém senhas, tokens nem dados pessoais.",
        code = "SOLAR-UNKNOWN-999"
    )

    fun translate(rawError: String?): TranslatedError {
        if (rawError.isNullOrBlank()) return fallback
        for ((pattern, translated) in rules) {
            if (pattern.containsMatchIn(rawError)) return translated
        }
        return fallback
    }

    /** Mensagem pronta para exibir na tela (3 linhas). */
    fun toUserMessage(rawError: String?): String {
        val t = translate(rawError)
        return buildString {
            appendLine("${t.titlePt} (${t.code})")
            appendLine()
            appendLine("O que aconteceu: ${t.happenedPt}")
            append("O que fazer: ${t.whatToDoPt}")
        }.trim()
    }
}
