package com.solarclient.launcher.core.stage3

import com.solarclient.launcher.core.account.OfflineModePolicy
import com.solarclient.launcher.core.auth.AuthStepResult
import com.solarclient.launcher.core.auth.HttpJsonTransport
import com.solarclient.launcher.core.auth.HttpResponsePayload
import com.solarclient.launcher.core.auth.MicrosoftMinecraftAuthService
import com.solarclient.launcher.core.download.OfficialContentDownloader
import com.solarclient.launcher.core.download.OfficialHttpFetcher
import com.solarclient.launcher.core.instance.InstanceReadyStatus
import com.solarclient.launcher.core.instance.ModLoaderType
import com.solarclient.launcher.core.instance.SolarInstanceManager
import com.solarclient.launcher.core.profile.SolarPerformanceProfile
import com.solarclient.launcher.core.security.HashVerifier
import com.solarclient.launcher.core.security.MicrosoftClientIdResolver
import com.solarclient.launcher.core.security.ValidatedMinecraftAccount
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class Stage3AuthDownloadInstanceTest {

    @Test
    fun `HashVerifier validates exact SHA-1 and SHA-512 and rejects tampered files`() {
        val tempDir = Files.createTempDirectory("solar_hash_test").toFile()
        try {
            val payload = "SolarClient-1.21.11-OfficialIntegrityCheck".toByteArray(Charsets.UTF_8)
            val file = tempDir.resolve("sample.jar")
            file.writeBytes(payload)

            val expectedSha1 = HashVerifier.sha1Hex(payload)
            val expectedSha512 = HashVerifier.sha512Hex(payload)

            assertEquals(40, expectedSha1.length)
            assertEquals(128, expectedSha512.length)
            assertTrue(HashVerifier.verifySha1(file, expectedSha1))
            assertTrue(HashVerifier.verifySha512(file, expectedSha512))

            // Adultera 1 byte -> deve reprovar imediatamente
            file.writeBytes(payload + byteArrayOf(0x01))
            assertFalse(HashVerifier.verifySha1(file, expectedSha1))
            assertFalse(HashVerifier.verifySha512(file, expectedSha512))
        } finally {
            tempDir.deleteRecursively()
        }
    }

    @Test
    fun `MicrosoftClientIdResolver implements Option A priority and rejects placeholder GUIDs`() {
        val secretGuid = "11111111-2222-3333-4444-555555555555"
        val customGuid = "aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee"

        assertEquals(
            customGuid,
            MicrosoftClientIdResolver.resolveEffectiveClientId(customGuid, secretGuid)
        )
        assertEquals(
            secretGuid,
            MicrosoftClientIdResolver.resolveEffectiveClientId("", secretGuid)
        )
        assertNull(
            MicrosoftClientIdResolver.resolveEffectiveClientId(
                "00000000-0000-0000-0000-000000000000",
                ""
            )
        )
    }

    @Test
    fun `Legitimate Offline Mode stays locked before validation and preserves exact verified identity`() {
        assertNull(OfflineModePolicy.createLegitimateOfflineSession(null))

        val unowned = ValidatedMinecraftAccount(
            minecraftUsername = "PlayerSemJogo",
            minecraftUuid = "12345678-1234-1234-1234-123456789abc",
            minecraftAccessToken = "secret_mc_token",
            microsoftRefreshToken = "secret_refresh_token",
            tokenExpiresAtEpochSec = 999999L,
            validatedAtEpochSec = 1000L,
            ownsJavaEditionConfirmed = false
        )
        assertFalse(OfflineModePolicy.canUseLegitimateOfflineMode(unowned))
        assertNull(OfflineModePolicy.createLegitimateOfflineSession(unowned))

        val verifiedOwner = unowned.copy(
            minecraftUsername = "SolarPlayerBR",
            ownsJavaEditionConfirmed = true
        )
        assertTrue(OfflineModePolicy.canUseLegitimateOfflineMode(verifiedOwner))

        // Garante que toString() jamais vaza tokens em logs
        assertFalse(verifiedOwner.toString().contains("secret_mc_token"))
        assertFalse(verifiedOwner.toString().contains("secret_refresh_token"))

        val offlineSession = OfflineModePolicy.createLegitimateOfflineSession(verifiedOwner)
        assertNotNull(offlineSession)
        assertEquals("SolarPlayerBR", offlineSession!!.username)
        assertEquals("12345678-1234-1234-1234-123456789abc", offlineSession.uuid)
        assertEquals("0", offlineSession.accessToken)
    }

    @Test
    fun `MicrosoftMinecraftAuthService handles Mojang HTTP 403 allowlist pending and full Xbox-XSTS-MC chain`() {
        // Caso 1: Client ID ainda não aprovado pela Mojang -> retorna diagnóstico claro de HTTP 403
        val unapprovedTransport = object : HttpJsonTransport {
            override fun postForm(url: String, fields: Map<String, String>) =
                HttpResponsePayload(200, "{}")

            override fun postJson(url: String, jsonBody: String, bearerToken: String?): HttpResponsePayload {
                return when {
                    url.contains("user.auth.xboxlive.com") -> HttpResponsePayload(
                        200,
                        """{"Token":"xbl_tok","DisplayClaims":{"xui":[{"uhs":"uhs123"}]}}"""
                    )
                    url.contains("xsts.auth.xboxlive.com") -> HttpResponsePayload(
                        200,
                        """{"Token":"xsts_tok","DisplayClaims":{"xui":[{"uhs":"uhs123"}]}}"""
                    )
                    url.contains("login_with_xbox") -> HttpResponsePayload(
                        403,
                        """{"errorMessage":"Invalid app registration"}"""
                    )
                    else -> HttpResponsePayload(404, "{}")
                }
            }

            override fun getJson(url: String, bearerToken: String?) = HttpResponsePayload(200, "{}")
        }

        val unapprovedRes = MicrosoftMinecraftAuthService(unapprovedTransport)
            .completeXboxAndMinecraftChain("ms_tok", "ms_ref") {}
        assertTrue(unapprovedRes is AuthStepResult.Failure)
        val fail = unapprovedRes as AuthStepResult.Failure
        assertTrue(fail.isPendingMojangApproval)
        assertTrue(fail.userMessagePt.contains("aka.ms/mce-reviewappid"))

        // Caso 2: Cadeia completa aprovada com posse de Java Edition confirmada
        val approvedTransport = object : HttpJsonTransport {
            override fun postForm(url: String, fields: Map<String, String>) =
                HttpResponsePayload(200, "{}")

            override fun postJson(url: String, jsonBody: String, bearerToken: String?): HttpResponsePayload {
                return when {
                    url.contains("user.auth.xboxlive.com") -> HttpResponsePayload(
                        200,
                        """{"Token":"xbl_tok","DisplayClaims":{"xui":[{"uhs":"uhs123"}]}}"""
                    )
                    url.contains("xsts.auth.xboxlive.com") -> HttpResponsePayload(
                        200,
                        """{"Token":"xsts_tok","DisplayClaims":{"xui":[{"uhs":"uhs123"}]}}"""
                    )
                    url.contains("login_with_xbox") -> HttpResponsePayload(
                        200,
                        """{"access_token":"mc_jwt_tok","expires_in":86400}"""
                    )
                    else -> HttpResponsePayload(404, "{}")
                }
            }

            override fun getJson(url: String, bearerToken: String?): HttpResponsePayload {
                return when {
                    url.contains("entitlements/mcstore") -> HttpResponsePayload(
                        200,
                        """{"items":[{"name":"product_minecraft"},{"name":"game_minecraft"}]}"""
                    )
                    url.contains("minecraft/profile") -> HttpResponsePayload(
                        200,
                        """{"id":"069a79f444e94726a5befca90e38aaf5","name":"DanielSolar"}"""
                    )
                    else -> HttpResponsePayload(404, "{}")
                }
            }
        }

        val approvedRes = MicrosoftMinecraftAuthService(approvedTransport)
            .completeXboxAndMinecraftChain("ms_tok", "ms_ref") {}
        assertTrue(approvedRes is AuthStepResult.Success)
        val account = (approvedRes as AuthStepResult.Success).value
        assertEquals("DanielSolar", account.minecraftUsername)
        assertEquals("069a79f4-44e9-4726-a5be-fca90e38aaf5", account.minecraftUuid)
        assertTrue(account.ownsJavaEditionConfirmed)
    }

    @Test
    fun `InstanceManager isolates directories, writes real options_txt and OfficialDownloader verifies SHA1 and SHA512`() {
        val rootDir = Files.createTempDirectory("solar_instances_test").toFile()
        try {
            val manager = SolarInstanceManager(rootDir)
            val instA = manager.createInstance(
                displayName = "PvP 1.21.11",
                minecraftVersion = "1.21.11",
                loaderType = ModLoaderType.FABRIC,
                includeSolarBoostPack = true,
                profile = SolarPerformanceProfile.MAX_PERFORMANCE
            )
            val instB = manager.createInstance(
                displayName = "Survival 26.3",
                minecraftVersion = "26.3",
                loaderType = ModLoaderType.VANILLA,
                includeSolarBoostPack = false,
                profile = SolarPerformanceProfile.QUALITY
            )

            val gameDirA = manager.getGameDirectory(instA.id)
            val gameDirB = manager.getGameDirectory(instB.id)
            assertFalse(gameDirA.absolutePath == gameDirB.absolutePath)

            val optionsA = gameDirA.resolve("options.txt").readText()
            assertTrue(optionsA.contains("renderDistance:6"))
            assertTrue(optionsA.contains("maxFps:120"))

            val optionsB = gameDirB.resolve("options.txt").readText()
            assertTrue(optionsB.contains("renderDistance:12"))
            assertTrue(optionsB.contains("preferredGraphicsBackend:\"opengl\""))

            // Simula download oficial fim a fim com verificação real de SHA-1 e SHA-512
            val fakeClientBytes = "official-client-1.21.11-jar".toByteArray()
            val fakeLibBytes = "official-library-jar".toByteArray()
            val fakeAssetIndexBytes = """{"objects":{}}""".toByteArray()
            val fakeSodiumBytes = "official-modrinth-sodium-jar".toByteArray()

            val clientSha1 = HashVerifier.sha1Hex(fakeClientBytes)
            val libSha1 = HashVerifier.sha1Hex(fakeLibBytes)
            val assetSha1 = HashVerifier.sha1Hex(fakeAssetIndexBytes)
            val sodiumSha512 = HashVerifier.sha512Hex(fakeSodiumBytes)
            val sodiumSha1 = HashVerifier.sha1Hex(fakeSodiumBytes)

            val versionJsonText = """
                {
                  "id": "1.21.11",
                  "assetIndex": {
                    "id": "19",
                    "sha1": "$assetSha1",
                    "url": "https://piston-meta.mojang.com/assets/19.json"
                  },
                  "downloads": {
                    "client": {
                      "sha1": "$clientSha1",
                      "url": "https://piston-data.mojang.com/client-1.21.11.jar"
                    }
                  },
                  "libraries": [
                    {
                      "name": "com.mojang:brigadier:1.3.10",
                      "downloads": {
                        "artifact": {
                          "path": "com/mojang/brigadier/1.3.10/brigadier-1.3.10.jar",
                          "sha1": "$libSha1",
                          "url": "https://libraries.minecraft.net/com/mojang/brigadier/1.3.10/brigadier-1.3.10.jar"
                        }
                      }
                    }
                  ]
                }
            """.trimIndent()
            val versionJsonBytes = versionJsonText.toByteArray()
            val versionJsonSha1 = HashVerifier.sha1Hex(versionJsonBytes)

            val manifestV2Text = """
                {
                  "latest": {"release": "26.3", "snapshot": "26.4-snapshot-9"},
                  "versions": [
                    {"id": "26.3", "type": "release", "url": "https://piston-meta.mojang.com/26.3.json", "sha1": "$versionJsonSha1", "releaseTime": "2026-09-15"},
                    {"id": "1.21.11", "type": "release", "url": "https://piston-meta.mojang.com/1.21.11.json", "sha1": "$versionJsonSha1", "releaseTime": "2025-12-01"}
                  ]
                }
            """.trimIndent()

            val mockFetcher = object : OfficialHttpFetcher {
                override fun fetchText(url: String): String {
                    return when {
                        url.contains("version_manifest_v2.json") -> manifestV2Text
                        url.endsWith("/loader/1.21.11") ->
                            """[{"loader":{"version":"0.16.10","stable":true}}]"""
                        url.endsWith("/profile/json") ->
                            """{"id":"fabric-loader-0.16.10-1.21.11","inheritsFrom":"1.21.11"}"""
                        url.contains("api.modrinth.com/v2/project/sodium") -> """
                            [{
                              "files": [{
                                "primary": true,
                                "filename": "sodium-fabric-0.6.10+mc1.21.11.jar",
                                "url": "https://cdn.modrinth.com/data/sodium/sodium.jar",
                                "size": ${fakeSodiumBytes.size},
                                "hashes": {"sha512": "$sodiumSha512", "sha1": "$sodiumSha1"}
                              }]
                            }]
                        """.trimIndent()
                        url.contains("api.modrinth.com/v2/project/") -> "[]"
                        else -> throw IllegalArgumentException("Unexpected URL: $url")
                    }
                }

                override fun downloadToFile(url: String, destinationFile: File) {
                    destinationFile.parentFile?.mkdirs()
                    val bytes = when {
                        url.endsWith("1.21.11.json") -> versionJsonBytes
                        url.endsWith("19.json") -> fakeAssetIndexBytes
                        url.endsWith("client-1.21.11.jar") -> fakeClientBytes
                        url.endsWith("brigadier-1.3.10.jar") -> fakeLibBytes
                        url.endsWith("sodium.jar") -> fakeSodiumBytes
                        else -> error("Unknown download URL $url")
                    }
                    destinationFile.writeBytes(bytes)
                }
            }

            val downloader = OfficialContentDownloader(mockFetcher)
            val catalogRes = downloader.fetchMojangCatalog()
            assertTrue(catalogRes is com.solarclient.launcher.core.download.DownloadTaskResult.Success)
            val catalog = (catalogRes as com.solarclient.launcher.core.download.DownloadTaskResult.Success).data
            // 1.21.11 deve vir promovida para o topo!
            assertEquals("1.21.11", catalog.first().id)

            val installRes = downloader.installOrVerifyInstance(
                instance = instA,
                instanceManager = manager,
                manifestCatalog = catalog,
                onProgress = {}
            )
            assertTrue(installRes is com.solarclient.launcher.core.download.DownloadTaskResult.Success)
            val updatedInst = (installRes as com.solarclient.launcher.core.download.DownloadTaskResult.Success).data
            assertEquals(InstanceReadyStatus.READY_FOR_STAGE4_ENGINE, updatedInst.status)
            assertEquals("0.16.10", updatedInst.fabricLoaderVersion)
            assertEquals(1, updatedInst.installedModCount)
            assertEquals(
                listOf("sodium-fabric-0.6.10+mc1.21.11.jar"),
                manager.listInstalledModFileNames(instA.id)
            )
        } finally {
            rootDir.deleteRecursively()
        }
    }
}
