package com.solarclient.launcher.core.diagnostics

/**
 * Filtro **default-deny** de dados pessoais e segredos em logs/diagnósticos.
 *
 * Regra do projeto (inegociável): nenhum token, senha, e-mail, chave ou dado pessoal
 * pode sair do aparelho — nem em log local, nem no arquivo `.txt` exportado.
 *
 * Estratégia em 3 camadas:
 *  1. **Chaves sensíveis**: qualquer `chave=valor` ou `"chave": "valor"` cujo nome contenha
 *     token/senha/secret/authorization etc. tem o valor substituído imediatamente.
 *  2. **Padrões conhecidos**: JWT (`eyJ...`), e-mail, UUID de conta, `Bearer <x>`,
 *     `XBL3.0 x=...`, e o aviso `Session ID is <x>` que o próprio Minecraft imprime.
 *  3. **Truncamento**: linhas gigantes (stack traces enormes) são cortadas para não
 *     gerar arquivos de 100 MB.
 *
 * Tudo isso é testado em JUnit com tokens sintéticos.
 */
object PiiRedactor {

    const val REDACTED = "[REMOVIDO]"

    private const val MAX_LINE_LENGTH = 4_000

    /** Nomes de campo que nunca podem aparecer com valor real. */
    private val sensitiveKeyRegex = Regex(
        "(?i)(\\b[\\w.-]*(?:access[_-]?token|refresh[_-]?token|id[_-]?token|token|senha|password|passwd|secret|authorization|auth[_-]?code|client[_-]?secret|device[_-]?code|user[_-]?code|session[_-]?id|xsts|xbl|uhs|microsoft[_-]?refresh)[\\w.-]*\\b\\s*[:=]\\s*)(\"?)([^\\s,;\"'\\]}\\n]+)(\"?)"
    )

    /** JWT (todos os tokens da Microsoft/Mojang são JWT). */
    private val jwtRegex = Regex("eyJ[A-Za-z0-9_-]{10,}\\.[A-Za-z0-9_-]{10,}\\.[A-Za-z0-9_-]{5,}")

    private val emailRegex = Regex("[A-Za-z0-9._%+\\-]+@[A-Za-z0-9.\\-]+\\.[A-Za-z]{2,}")

    private val bearerRegex = Regex("(?i)\\bBearer\\s+[A-Za-z0-9._\\-]+")

    private val xblRegex = Regex("(?i)\\bXBL3\\.0\\s+x=[^\\s]+")

    /** UUIDs de conta/perfil Minecraft (não são secretos, mas são identificadores pessoais). */
    private val minecraftUuidRegex = Regex(
        "(?i)\\b[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\b"
    )

    /** O Minecraft imprime "Session ID is <uuid>" no log — nunca deve sair. */
    private val sessionIdRegex = Regex("(?i)(Session ID is\\s+)\\S+")

    /** Filtra uma linha. */
    fun redactLine(line: String): String {
        var result = line
        if (result.length > MAX_LINE_LENGTH) {
            result = result.substring(0, MAX_LINE_LENGTH) + " […linha truncada…]"
        }
        result = sessionIdRegex.replace(result) { m -> m.groupValues[1] + REDACTED }
        result = sensitiveKeyRegex.replace(result) { m ->
            val key = m.groupValues[1]
            val quote = m.groupValues[2].ifBlank { "" }
            val closing = m.groupValues[4].ifBlank { "" }
            "$key$quote$REDACTED$closing"
        }
        result = bearerRegex.replace(result, "Bearer $REDACTED")
        result = xblRegex.replace(result, "XBL3.0 x=$REDACTED")
        result = jwtRegex.replace(result, REDACTED)
        result = emailRegex.replace(result, REDACTED)
        result = minecraftUuidRegex.replace(result, "<uuid-removido>")
        return result
    }

    /** Filtra um bloco de texto multilinha. */
    fun redact(text: String): String = text.lineSequence()
        .map { redactLine(it) }
        .joinToString("\n")

    /**
     * `true` se o texto ainda contém algo que parece segredo.
     * Usado como **última barreira** antes de exportar o arquivo de diagnóstico.
     */
    fun containsLikelySecret(text: String): Boolean {
        if (jwtRegex.containsMatchIn(text)) return true
        if (bearerRegex.containsMatchIn(text)) return true
        if (xblRegex.containsMatchIn(text)) return true
        if (sessionIdRegex.containsMatchIn(text) && !text.contains("Session ID is $REDACTED")) return true
        // Um `token=` com valor que não seja o marcador é suspeito.
        for (match in sensitiveKeyRegex.findAll(text)) {
            val value = match.groupValues[3]
            if (value.isNotBlank() && value != REDACTED) return true
        }
        return false
    }
}
