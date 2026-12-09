package com.solarclient.launcher.core.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.solarclient.launcher.BuildConfig
import org.json.JSONObject
import java.io.File
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Sessão validada de conta oficial Microsoft com posse confirmada de Minecraft: Java Edition.
 *
 * REGRAS DE SEGURANÇA:
 * - Os tokens (minecraftAccessToken e microsoftRefreshToken) NUNCA aparecem em toString(), logs ou texto puro.
 * - O nome e o UUID vêm exclusivamente da resposta oficial de `GET /minecraft/profile` da Mojang.
 * - O Modo Offline Legítimo usa exatamente o mesmo username e UUID validados desta conta — não existe
 *   campo para inventar outro nome ou trocar UUID para imitar terceiros.
 */
data class ValidatedMinecraftAccount(
    val minecraftUsername: String,
    val minecraftUuid: String,
    val minecraftAccessToken: String,
    val microsoftRefreshToken: String,
    val tokenExpiresAtEpochSec: Long,
    val validatedAtEpochSec: Long,
    val ownsJavaEditionConfirmed: Boolean
) {
    override fun toString(): String {
        return "ValidatedMinecraftAccount(username=$minecraftUsername, uuid=$minecraftUuid, " +
            "ownsJava=$ownsJavaEditionConfirmed, tokens=[REDACTED])"
    }
}

interface TokenVaultStorage {
    fun saveAccount(account: ValidatedMinecraftAccount)
    fun loadAccount(): ValidatedMinecraftAccount?
    fun clearAccount()
    fun saveCustomClientId(clientId: String)
    fun loadCustomClientId(): String
}

/**
 * Cofre criptografado nativo usando Android Keystore (AES-256-GCM autenticado).
 * Nenhum token é gravado em texto plano no armazenamento do dispositivo.
 */
class AndroidKeystoreVault(private val context: Context) : TokenVaultStorage {

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val KEY_ALIAS = "solar_client_account_aes_v1"
        private const val VAULT_FILENAME = "solar_account_vault.enc"
        private const val PREFS_PUBLIC_CONFIG = "solar_public_auth_config"
        private const val KEY_CUSTOM_CLIENT_ID = "custom_microsoft_client_id"
    }

    private val vaultFile: File
        get() = File(context.noBackupFilesDir, VAULT_FILENAME)

    override fun saveAccount(account: ValidatedMinecraftAccount) {
        val json = JSONObject().apply {
            put("username", account.minecraftUsername)
            put("uuid", account.minecraftUuid)
            put("mcAccessToken", account.minecraftAccessToken)
            put("msRefreshToken", account.microsoftRefreshToken)
            put("expiresAtSec", account.tokenExpiresAtEpochSec)
            put("validatedAtSec", account.validatedAtEpochSec)
            put("ownsJava", account.ownsJavaEditionConfirmed)
        }.toString()

        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, getOrCreateSecretKey())
        val iv = cipher.iv
        val cipherBytes = cipher.doFinal(json.toByteArray(Charsets.UTF_8))

        val payload = JSONObject().apply {
            put("iv", Base64.encodeToString(iv, Base64.NO_WRAP))
            put("ct", Base64.encodeToString(cipherBytes, Base64.NO_WRAP))
        }.toString()

        val tempFile = File(vaultFile.parentFile, "$VAULT_FILENAME.tmp")
        tempFile.writeText(payload, Charsets.UTF_8)
        if (!tempFile.renameTo(vaultFile)) {
            tempFile.copyTo(vaultFile, overwrite = true)
            tempFile.delete()
        }
    }

    override fun loadAccount(): ValidatedMinecraftAccount? {
        if (!vaultFile.exists()) return null
        return try {
            val payload = JSONObject(vaultFile.readText(Charsets.UTF_8))
            val iv = Base64.decode(payload.getString("iv"), Base64.NO_WRAP)
            val cipherBytes = Base64.decode(payload.getString("ct"), Base64.NO_WRAP)

            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, getOrCreateSecretKey(), GCMParameterSpec(128, iv))
            val plainJson = String(cipher.doFinal(cipherBytes), Charsets.UTF_8)
            val obj = JSONObject(plainJson)

            ValidatedMinecraftAccount(
                minecraftUsername = obj.getString("username"),
                minecraftUuid = obj.getString("uuid"),
                minecraftAccessToken = obj.getString("mcAccessToken"),
                microsoftRefreshToken = obj.getString("msRefreshToken"),
                tokenExpiresAtEpochSec = obj.getLong("expiresAtSec"),
                validatedAtEpochSec = obj.getLong("validatedAtSec"),
                ownsJavaEditionConfirmed = obj.optBoolean("ownsJava", false)
            )
        } catch (_: Throwable) {
            null
        }
    }

    override fun clearAccount() {
        if (vaultFile.exists()) {
            vaultFile.delete()
        }
    }

    override fun saveCustomClientId(clientId: String) {
        context.getSharedPreferences(PREFS_PUBLIC_CONFIG, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_CUSTOM_CLIENT_ID, clientId.trim())
            .apply()
    }

    override fun loadCustomClientId(): String {
        return context.getSharedPreferences(PREFS_PUBLIC_CONFIG, Context.MODE_PRIVATE)
            .getString(KEY_CUSTOM_CLIENT_ID, "")
            ?.trim()
            .orEmpty()
    }

    private fun getOrCreateSecretKey(): SecretKey {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        val existing = keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry
        if (existing != null) return existing.secretKey

        val keyGenerator = KeyGenerator.getInstance(
            KeyProperties.KEY_ALGORITHM_AES,
            ANDROID_KEYSTORE
        )
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()

        keyGenerator.init(spec)
        return keyGenerator.generateKey()
    }
}

/**
 * Resolve o Application (client) ID da Microsoft respeitando a Opção A escolhida pelo usuário:
 * 1. Se o usuário informou um Client ID próprio na tela do app, usa esse valor.
 * 2. Caso contrário, usa o BuildConfig.MICROSOFT_CLIENT_ID injetado via GitHub Actions Secret.
 */
object MicrosoftClientIdResolver {

    private val guidRegex = Regex(
        "^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$"
    )

    fun resolveEffectiveClientId(
        customClientIdInApp: String,
        buildConfigClientId: String = BuildConfig.MICROSOFT_CLIENT_ID
    ): String? {
        val customTrimmed = customClientIdInApp.trim()
        if (isValidGuid(customTrimmed)) return customTrimmed

        val secretTrimmed = buildConfigClientId.trim()
        if (isValidGuid(secretTrimmed)) return secretTrimmed

        return null
    }

    fun isValidGuid(candidate: String): Boolean {
        val trimmed = candidate.trim()
        if (trimmed == "00000000-0000-0000-0000-000000000000") return false
        return guidRegex.matches(trimmed)
    }
}
