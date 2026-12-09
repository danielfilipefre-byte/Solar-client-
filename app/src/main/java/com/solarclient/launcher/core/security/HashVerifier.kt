package com.solarclient.launcher.core.security

import java.io.File
import java.io.InputStream
import java.security.MessageDigest

/**
 * Verificador criptográfico oficial de integridade de arquivos (SHA-1 para Mojang / Fabric
 * e SHA-512 para pacotes e mods da CDN do Modrinth).
 */
object HashVerifier {

    fun sha1Hex(bytes: ByteArray): String = digestHex("SHA-1", bytes)

    fun sha512Hex(bytes: ByteArray): String = digestHex("SHA-512", bytes)

    fun sha1Hex(file: File): String = file.inputStream().use { digestStreamHex("SHA-1", it) }

    fun sha512Hex(file: File): String = file.inputStream().use { digestStreamHex("SHA-512", it) }

    fun verifySha1(file: File, expectedSha1: String): Boolean {
        if (!file.exists() || !file.isFile) return false
        val cleanExpected = expectedSha1.trim().lowercase()
        if (cleanExpected.length != 40) return false
        return sha1Hex(file).equals(cleanExpected, ignoreCase = true)
    }

    fun verifySha512(file: File, expectedSha512: String): Boolean {
        if (!file.exists() || !file.isFile) return false
        val cleanExpected = expectedSha512.trim().lowercase()
        if (cleanExpected.length != 128) return false
        return sha512Hex(file).equals(cleanExpected, ignoreCase = true)
    }

    private fun digestHex(algorithm: String, bytes: ByteArray): String {
        val md = MessageDigest.getInstance(algorithm)
        val digest = md.digest(bytes)
        return toLowerHex(digest)
    }

    private fun digestStreamHex(algorithm: String, stream: InputStream): String {
        val md = MessageDigest.getInstance(algorithm)
        val buffer = ByteArray(16 * 1024)
        while (true) {
            val read = stream.read(buffer)
            if (read <= 0) break
            md.update(buffer, 0, read)
        }
        return toLowerHex(md.digest())
    }

    private fun toLowerHex(bytes: ByteArray): String {
        val hexChars = "0123456789abcdef"
        val out = CharArray(bytes.size * 2)
        for (i in bytes.indices) {
            val v = bytes[i].toInt() and 0xFF
            out[i * 2] = hexChars[v ushr 4]
            out[i * 2 + 1] = hexChars[v and 0x0F]
        }
        return String(out)
    }
}
