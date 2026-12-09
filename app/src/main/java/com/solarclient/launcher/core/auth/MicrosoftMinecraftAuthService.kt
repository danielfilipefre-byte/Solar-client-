package com.solarclient.launcher.core.auth

import com.solarclient.launcher.core.security.ValidatedMinecraftAccount
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

data class DeviceCodeChallenge(
    val userCode: String,
    val verificationUri: String,
    val deviceCode: String,
    val expiresInSeconds: Int,
    val intervalSeconds: Int,
    val message: String
)

sealed class AuthStepResult<out T> {
    data class Success<T>(val value: T) : AuthStepResult<T>()
    data class Failure(val userMessagePt: String, val isPendingMojangApproval: Boolean = false) :
        AuthStepResult<Nothing>()
}

interface HttpJsonTransport {
    fun postForm(url: String, fields: Map<String, String>): HttpResponsePayload
    fun postJson(url: String, jsonBody: String, bearerToken: String? = null): HttpResponsePayload
    fun getJson(url: String, bearerToken: String? = null): HttpResponsePayload
}

data class HttpResponsePayload(
    val statusCode: Int,
    val body: String
)

object DefaultUrlConnectionTransport : HttpJsonTransport {

    private const val TIMEOUT_MS = 20_000

    override fun postForm(url: String, fields: Map<String, String>): HttpResponsePayload {
        val encoded = fields.entries.joinToString("&") { (k, v) ->
            "${URLEncoder.encode(k, "UTF-8")}=${URLEncoder.encode(v, "UTF-8")}"
        }
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            doOutput = true
            setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
            setRequestProperty("Accept", "application/json")
        }
        return executeAndRead(conn, encoded)
    }

    override fun postJson(url: String, jsonBody: String, bearerToken: String?): HttpResponsePayload {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Accept", "application/json")
            if (!bearerToken.isNullOrBlank()) {
                setRequestProperty("Authorization", "Bearer $bearerToken")
            }
        }
        return executeAndRead(conn, jsonBody)
    }

    override fun getJson(url: String, bearerToken: String?): HttpResponsePayload {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            setRequestProperty("Accept", "application/json")
            if (!bearerToken.isNullOrBlank()) {
                setRequestProperty("Authorization", "Bearer $bearerToken")
            }
        }
        return readResponse(conn)
    }

    private fun executeAndRead(conn: HttpURLConnection, payload: String): HttpResponsePayload {
        return try {
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { writer ->
                writer.write(payload)
                writer.flush()
            }
            readResponse(conn)
        } finally {
            conn.disconnect()
        }
    }

    private fun readResponse(conn: HttpURLConnection): HttpResponsePayload {
        val code = conn.responseCode
        val stream = if (code in 200..299) conn.inputStream else conn.errorStream
        val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
        return HttpResponsePayload(statusCode = code, body = text)
    }
}

/**
 * Autenticador Oficial Microsoft -> Xbox Live -> XSTS -> Minecraft Services.
 *
 * Implementa rigorosamente o esquema oficial:
 * 1. OAuth 2.0 Device Code no tenant `consumers` (`XboxLive.signin offline_access`)
 * 2. Polling respeitando `authorization_pending` e `slow_down`
 * 3. Xbox Live User Authenticate (`user.auth.xboxlive.com`)
 * 4. XSTS Authorize (`xsts.auth.xboxlive.com` para `rp://api.minecraftservices.com/`)
 * 5. Minecraft Login (`api.minecraftservices.com/authentication/login_with_xbox`)
 * 6. Verificação de posse (`GET /entitlements/mcstore` + `GET /minecraft/profile`)
 *
 * Nunca grava tokens em logs. Detecta explicitamente HTTP 403 em `login_with_xbox` (quando o Client ID
 * recém-criado no Azure ainda aguarda aprovação da Mojang em https://aka.ms/mce-reviewappid).
 */
class MicrosoftMinecraftAuthService(
    private val transport: HttpJsonTransport = DefaultUrlConnectionTransport
) {

    companion object {
        private const val MS_DEVICE_CODE_URL =
            "https://login.microsoftonline.com/consumers/oauth2/v2.0/devicecode"
        private const val MS_TOKEN_URL =
            "https://login.microsoftonline.com/consumers/oauth2/v2.0/token"
        private const val XBL_AUTH_URL =
            "https://user.auth.xboxlive.com/user/authenticate"
        private const val XSTS_AUTH_URL =
            "https://xsts.auth.xboxlive.com/xsts/authorize"
        private const val MC_LOGIN_XBOX_URL =
            "https://api.minecraftservices.com/authentication/login_with_xbox"
        private const val MC_ENTITLEMENTS_URL =
            "https://api.minecraftservices.com/entitlements/mcstore"
        private const val MC_PROFILE_URL =
            "https://api.minecraftservices.com/minecraft/profile"

        private const val OAUTH_SCOPE = "XboxLive.signin offline_access"
    }

    fun requestDeviceCode(clientId: String): AuthStepResult<DeviceCodeChallenge> {
        return try {
            val res = transport.postForm(
                url = MS_DEVICE_CODE_URL,
                fields = mapOf(
                    "client_id" to clientId.trim(),
                    "scope" to OAUTH_SCOPE
                )
            )
            if (res.statusCode !in 200..299) {
                val errDesc = runCatching {
                    JSONObject(res.body).optString("error_description")
                }.getOrDefault("")
                return AuthStepResult.Failure(
                    "Não foi possível iniciar o código Microsoft (HTTP ${res.statusCode}). " +
                        "Verifique se o Application (client) ID está correto e com 'Allow public client flows = Yes' no Azure. " +
                        errDesc.take(160)
                )
            }
            val json = JSONObject(res.body)
            AuthStepResult.Success(
                DeviceCodeChallenge(
                    userCode = json.getString("user_code"),
                    verificationUri = json.optString("verification_uri", "https://www.microsoft.com/link"),
                    deviceCode = json.getString("device_code"),
                    expiresInSeconds = json.optInt("expires_in", 900),
                    intervalSeconds = json.optInt("interval", 5).coerceAtLeast(3),
                    message = json.optString("message", "")
                )
            )
        } catch (_: Throwable) {
            AuthStepResult.Failure("Sem conexão com a Microsoft ao solicitar o código na tela. Verifique sua internet.")
        }
    }

    suspend fun pollAndCompleteSignIn(
        clientId: String,
        challenge: DeviceCodeChallenge,
        onProgressPt: (String) -> Unit = {}
    ): AuthStepResult<ValidatedMinecraftAccount> {
        var waitSeconds = challenge.intervalSeconds.coerceAtLeast(3)
        val deadlineMillis = System.currentTimeMillis() + (challenge.expiresInSeconds * 1000L)

        while (System.currentTimeMillis() < deadlineMillis) {
            delay(waitSeconds * 1000L)

            val tokenRes = try {
                transport.postForm(
                    url = MS_TOKEN_URL,
                    fields = mapOf(
                        "grant_type" to "urn:ietf:params:oauth:grant-type:device_code",
                        "client_id" to clientId.trim(),
                        "device_code" to challenge.deviceCode
                    )
                )
            } catch (_: Throwable) {
                return AuthStepResult.Failure("Conexão interrompida enquanto aguardava autorização Microsoft.")
            }

            if (tokenRes.statusCode in 200..299) {
                val tokenJson = JSONObject(tokenRes.body)
                val msAccessToken = tokenJson.getString("access_token")
                val msRefreshToken = tokenJson.optString("refresh_token", "")
                return completeXboxAndMinecraftChain(
                    msAccessToken = msAccessToken,
                    msRefreshToken = msRefreshToken,
                    onProgressPt = onProgressPt
                )
            }

            val errCode = runCatching { JSONObject(tokenRes.body).optString("error") }.getOrDefault("")
            when (errCode) {
                "authorization_pending" -> continue
                "slow_down" -> {
                    waitSeconds += 5
                    continue
                }
                "authorization_declined" -> {
                    return AuthStepResult.Failure("Você recusou a autorização na página da Microsoft.")
                }
                "expired_token" -> {
                    return AuthStepResult.Failure("O código na tela expirou. Toque para gerar um código novo.")
                }
                else -> {
                    return AuthStepResult.Failure(
                        "Falha ao validar código Microsoft (${errCode.ifBlank { "HTTP ${tokenRes.statusCode}" }})."
                    )
                }
            }
        }

        return AuthStepResult.Failure("Tempo esgotado aguardando digitação do código em microsoft.com/link.")
    }

    fun refreshSession(
        clientId: String,
        existingAccount: ValidatedMinecraftAccount
    ): AuthStepResult<ValidatedMinecraftAccount> {
        if (existingAccount.microsoftRefreshToken.isBlank()) {
            return AuthStepResult.Failure("Sessão expirada. Entre novamente com sua conta Microsoft.")
        }
        return try {
            val res = transport.postForm(
                url = MS_TOKEN_URL,
                fields = mapOf(
                    "grant_type" to "refresh_token",
                    "client_id" to clientId.trim(),
                    "refresh_token" to existingAccount.microsoftRefreshToken,
                    "scope" to OAUTH_SCOPE
                )
            )
            if (res.statusCode !in 200..299) {
                return AuthStepResult.Failure("Sessão Microsoft expirou. Faça login novamente quando tiver internet.")
            }
            val json = JSONObject(res.body)
            val newMsAccess = json.getString("access_token")
            val newMsRefresh = json.optString("refresh_token", existingAccount.microsoftRefreshToken)
            completeXboxAndMinecraftChain(newMsAccess, newMsRefresh) {}
        } catch (_: Throwable) {
            AuthStepResult.Failure("Sem internet para renovar o token online (o Modo Offline Legítimo continua disponível).")
        }
    }

    internal fun completeXboxAndMinecraftChain(
        msAccessToken: String,
        msRefreshToken: String,
        onProgressPt: (String) -> Unit
    ): AuthStepResult<ValidatedMinecraftAccount> {
        try {
            onProgressPt("Autenticando na Xbox Live...")
            val xblRequestJson = JSONObject().apply {
                put(
                    "Properties",
                    JSONObject().apply {
                        put("AuthMethod", "RPS")
                        put("SiteName", "user.auth.xboxlive.com")
                        put("RpsTicket", "d=$msAccessToken")
                    }
                )
                put("RelyingParty", "http://auth.xboxlive.com")
                put("TokenType", "JWT")
            }.toString()

            val xblRes = transport.postJson(XBL_AUTH_URL, xblRequestJson)
            if (xblRes.statusCode !in 200..299) {
                return AuthStepResult.Failure("Falha na etapa Xbox Live (HTTP ${xblRes.statusCode}).")
            }

            val xblJson = JSONObject(xblRes.body)
            val xblToken = xblJson.getString("Token")
            val userHash = xblJson
                .getJSONObject("DisplayClaims")
                .getJSONArray("xui")
                .getJSONObject(0)
                .getString("uhs")

            onProgressPt("Solicitando autorização de segurança XSTS...")
            val xstsRequestJson = JSONObject().apply {
                put(
                    "Properties",
                    JSONObject().apply {
                        put("SandboxId", "RETAIL")
                        put("UserTokens", JSONArray().put(xblToken))
                    }
                )
                put("RelyingParty", "rp://api.minecraftservices.com/")
                put("TokenType", "JWT")
            }.toString()

            val xstsRes = transport.postJson(XSTS_AUTH_URL, xstsRequestJson)
            if (xstsRes.statusCode !in 200..299) {
                val xErr = runCatching { JSONObject(xstsRes.body).optLong("XErr", 0L) }.getOrDefault(0L)
                return AuthStepResult.Failure(explainXstsErrorPt(xErr, xstsRes.statusCode))
            }

            val xstsToken = JSONObject(xstsRes.body).getString("Token")

            onProgressPt("Conectando ao Minecraft Services (Mojang)...")
            val mcLoginBody = JSONObject().apply {
                put("identityToken", "XBL3.0 x=$userHash;$xstsToken")
            }.toString()

            val mcLoginRes = transport.postJson(MC_LOGIN_XBOX_URL, mcLoginBody)
            if (mcLoginRes.statusCode == 403) {
                return AuthStepResult.Failure(
                    userMessagePt = "Microsoft e Xbox aprovaram sua conta, mas a API da Mojang retornou HTTP 403 " +
                        "(Invalid app registration). Desde maio/2023, todo Client ID novo do Azure precisa ser aprovado " +
                        "pela Mojang no formulário oficial https://aka.ms/mce-reviewappid antes de emitir tokens do Minecraft.",
                    isPendingMojangApproval = true
                )
            }
            if (mcLoginRes.statusCode !in 200..299) {
                return AuthStepResult.Failure(
                    "Falha ao obter token do Minecraft Services (HTTP ${mcLoginRes.statusCode})."
                )
            }

            val mcLoginJson = JSONObject(mcLoginRes.body)
            val mcAccessToken = mcLoginJson.getString("access_token")
            val expiresInSec = mcLoginJson.optLong("expires_in", 86_400L)

            onProgressPt("Verificando licença oficial do Minecraft: Java Edition...")
            val entitlementsRes = transport.getJson(MC_ENTITLEMENTS_URL, bearerToken = mcAccessToken)
            val hasEntitlementItem = if (entitlementsRes.statusCode in 200..299) {
                val items = JSONObject(entitlementsRes.body).optJSONArray("items") ?: JSONArray()
                hasJavaEntitlement(items)
            } else {
                false
            }

            val profileRes = transport.getJson(MC_PROFILE_URL, bearerToken = mcAccessToken)
            if (profileRes.statusCode == 404) {
                return if (hasEntitlementItem) {
                    AuthStepResult.Failure(
                        "Sua conta possui direito ao jogo (ex.: Game Pass), mas ainda não tem um nome de perfil Java criado. " +
                            "Entre uma vez em minecraft.net para escolher seu nickname e tente novamente."
                    )
                } else {
                    AuthStepResult.Failure(
                        "Esta conta Microsoft NÃO possui uma licença ativa de Minecraft: Java Edition. " +
                            "O Solar Client exige o jogo original para liberar o uso online e o Modo Offline Legítimo."
                    )
                }
            }
            if (profileRes.statusCode !in 200..299) {
                return AuthStepResult.Failure(
                    "Não foi possível consultar seu perfil Java na Mojang (HTTP ${profileRes.statusCode})."
                )
            }

            val profileJson = JSONObject(profileRes.body)
            val rawId = profileJson.optString("id", "")
            val playerName = profileJson.optString("name", "")
            if (rawId.isBlank() || playerName.isBlank()) {
                return AuthStepResult.Failure("Esta conta não possui um perfil válido de Minecraft: Java Edition.")
            }

            val nowSec = System.currentTimeMillis() / 1000L
            return AuthStepResult.Success(
                ValidatedMinecraftAccount(
                    minecraftUsername = playerName,
                    minecraftUuid = formatUuidIfCompact(rawId),
                    minecraftAccessToken = mcAccessToken,
                    microsoftRefreshToken = msRefreshToken,
                    tokenExpiresAtEpochSec = nowSec + expiresInSec,
                    validatedAtEpochSec = nowSec,
                    ownsJavaEditionConfirmed = true
                )
            )
        } catch (_: Throwable) {
            return AuthStepResult.Failure("Erro de rede ao validar sua conta nos servidores Xbox / Mojang.")
        }
    }

    private fun hasJavaEntitlement(items: JSONArray): Boolean {
        for (i in 0 until items.length()) {
            val name = items.optJSONObject(i)?.optString("name").orEmpty().lowercase()
            if (name == "product_minecraft" || name == "game_minecraft") {
                return true
            }
        }
        return false
    }

    private fun explainXstsErrorPt(xErr: Long, statusCode: Int): String {
        return when (xErr) {
            2148916227L -> "Esta conta está suspensa na Xbox Live."
            2148916233L -> "Esta conta Microsoft ainda não tem perfil Xbox criado. Entre uma vez em xbox.com ou minecraft.net para criá-lo."
            2148916235L -> "A Xbox Live não está disponível na região configurada nesta conta."
            2148916236L, 2148916237L -> "Sua conta exige verificação de idade na página da Xbox."
            2148916238L -> "Conta menor de 18 anos: um adulto precisa adicioná-la a um grupo Microsoft Family para usar launchers de terceiros."
            else -> "A autorização XSTS recusou o acesso (HTTP $statusCode, código $xErr)."
        }
    }

    internal fun formatUuidIfCompact(rawUuid: String): String {
        val clean = rawUuid.trim().replace("-", "").lowercase()
        if (clean.length != 32) return rawUuid.trim()
        return "${clean.substring(0, 8)}-${clean.substring(8, 12)}-" +
            "${clean.substring(12, 16)}-${clean.substring(16, 20)}-${clean.substring(20, 32)}"
    }
}
