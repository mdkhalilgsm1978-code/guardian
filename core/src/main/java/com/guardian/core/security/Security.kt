package com.guardian.core.security

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * PBKDF2 password / PIN hashing. Pure JVM (no Android types in signatures) so it
 * is unit-testable. Plain-text passwords and PINs are never stored.
 */
object PasswordHasher {
    private const val ITERATIONS = 120_000
    private const val KEY_LENGTH_BITS = 256
    private val random = SecureRandom()

    fun generateSalt(): String {
        val bytes = ByteArray(16)
        random.nextBytes(bytes)
        return Base64.getEncoder().encodeToString(bytes)
    }

    fun hash(secret: String, saltBase64: String): String {
        val salt = Base64.getDecoder().decode(saltBase64)
        val spec = PBEKeySpec(secret.toCharArray(), salt, ITERATIONS, KEY_LENGTH_BITS)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        return Base64.getEncoder().encodeToString(factory.generateSecret(spec).encoded)
    }

    fun verify(secret: String, saltBase64: String, expectedHashBase64: String): Boolean {
        if (saltBase64.isBlank() || expectedHashBase64.isBlank()) return false
        val actual = hash(secret, saltBase64)
        return MessageDigest.isEqual(
            actual.toByteArray(Charsets.UTF_8),
            expectedHashBase64.toByteArray(Charsets.UTF_8)
        )
    }
}

/** Convenience wrapper for the local vault / app PIN (4-8 digits). */
object PinManager {
    fun isValidPinFormat(pin: String): Boolean = pin.length in 4..8 && pin.all { it.isDigit() }
    fun newSalt(): String = PasswordHasher.generateSalt()
    fun hashPin(pin: String, saltBase64: String): String = PasswordHasher.hash(pin, saltBase64)
    fun verifyPin(pin: String, saltBase64: String, expectedHashBase64: String): Boolean =
        PasswordHasher.verify(pin, saltBase64, expectedHashBase64)
}

/**
 * AES-256/GCM vault encryption. On device the key lives in the Android
 * Keystore (alias [KEY_ALIAS]) and never leaves it. The encrypt/decrypt
 * functions taking an explicit [SecretKey] are pure JVM for unit tests.
 * Wire format: 12-byte IV followed by ciphertext+tag.
 */
object VaultCrypto {
    const val KEY_ALIAS = "guardian_vault"
    private const val TRANSFORMATION = "AES/GCM/NoPadding"
    private const val GCM_TAG_BITS = 128
    private const val IV_BYTES = 12

    fun encryptWithKey(plain: ByteArray, key: SecretKey): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, key)
        val iv = cipher.iv
        val cipherText = cipher.doFinal(plain)
        return iv + cipherText
    }

    fun decryptWithKey(payload: ByteArray, key: SecretKey): ByteArray {
        require(payload.size > IV_BYTES) { "Vault payload too short" }
        val iv = payload.copyOfRange(0, IV_BYTES)
        val cipherText = payload.copyOfRange(IV_BYTES, payload.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, iv))
        return cipher.doFinal(cipherText)
    }

    /** For tests / non-Keystore use only. */
    fun generateSoftwareKey(): SecretKey {
        val generator = KeyGenerator.getInstance("AES")
        generator.init(256)
        return SecretKeySpec(generator.generateKey().encoded, "AES")
    }

    /** Returns the Keystore-backed vault key, creating it on first use. */
    fun getOrCreateKeystoreKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore")
        keyStore.load(null)
        (keyStore.getEntry(KEY_ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        val spec = KeyGenParameterSpec.Builder(
            KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        generator.init(spec)
        return generator.generateKey()
    }

    fun encryptForVault(plain: ByteArray): ByteArray = encryptWithKey(plain, getOrCreateKeystoreKey())
    fun decryptFromVault(payload: ByteArray): ByteArray = decryptWithKey(payload, getOrCreateKeystoreKey())
}
