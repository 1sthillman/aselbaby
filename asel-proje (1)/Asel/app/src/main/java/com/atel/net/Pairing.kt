package com.atel.net

import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/** Eşleştirme kodu: 8 karakter; PBKDF2-HMAC-SHA256 ile 256 bitlik anahtara çevrilir. */
object Pairing {
    const val ALPHABET = "ABCDEFGHJKMNPQRSTUVWXYZ23456789"
    const val LENGTH = 12
    private const val ITERATIONS = 100_000
    private val SALT = "atel.pairing.v1".toByteArray(Charsets.UTF_8)

    fun generate(rng: SecureRandom = SecureRandom()): String =
        buildString { repeat(LENGTH) { append(ALPHABET[rng.nextInt(ALPHABET.length)]) } }

    fun normalize(input: String): String? {
        val s = input.uppercase().filter { it.isLetterOrDigit() }
        if (s.length != LENGTH || s.any { it !in ALPHABET }) return null
        return s
    }

    fun format(code: String): String = code.chunked(4).joinToString("-")

    fun deriveKey(code: String): ByteArray {
        val spec = PBEKeySpec(code.toCharArray(), SALT, ITERATIONS, 256)
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    fun newDeviceId(rng: SecureRandom = SecureRandom()): String =
        ByteArray(4).also { rng.nextBytes(it) }.joinToString("") { "%02x".format(it) }
}
