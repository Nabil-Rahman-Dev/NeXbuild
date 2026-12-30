package com.example.core.security

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import com.example.core.storage.Sha256Util
import java.nio.charset.StandardCharsets
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.cert.X509Certificate
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

data class SigningProfile(
    val alias: String,
    val organization: String,
    val createdAt: Long,
    val fingerprintSha256: String,
    val keyAlgorithm: String,
    val isHardwareBacked: Boolean
)

/**
 * Android Keystore-backed vault for encrypting signing credentials and managing
 * RSA-2048 signing identities without storing raw secrets on disk.
 */
class KeystoreVault(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val keyStore: KeyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }

    fun encryptSecret(aliasKey: String, plaintext: String): Boolean {
        return try {
            val masterKey = getOrCreateMasterKey()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, masterKey)
            val iv = cipher.iv
            val encrypted = cipher.doFinal(plaintext.toByteArray(StandardCharsets.UTF_8))
            val combined = ByteArray(iv.size + encrypted.size)
            System.arraycopy(iv, 0, combined, 0, iv.size)
            System.arraycopy(encrypted, 0, combined, iv.size, encrypted.size)
            prefs.edit()
                .putString("enc_$aliasKey", Base64.encodeToString(combined, Base64.NO_WRAP))
                .apply()
            true
        } catch (_: Exception) {
            false
        }
    }

    fun decryptSecret(aliasKey: String): String? {
        val encoded = prefs.getString("enc_$aliasKey", null) ?: return null
        return try {
            val combined = Base64.decode(encoded, Base64.NO_WRAP)
            if (combined.size <= IV_LENGTH) return null
            val iv = combined.copyOfRange(0, IV_LENGTH)
            val payload = combined.copyOfRange(IV_LENGTH, combined.size)
            val masterKey = getOrCreateMasterKey()
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, masterKey, GCMParameterSpec(GCM_TAG_BITS, iv))
            String(cipher.doFinal(payload), StandardCharsets.UTF_8)
        } catch (_: Exception) {
            null
        }
    }

    fun createSigningIdentity(alias: String, organization: String): SigningProfile {
        val safeAlias = alias.trim().replace(Regex("[^A-Za-z0-9_-]"), "_").ifBlank { "nexbuild_release" }
        val fullAlias = "nexsign_$safeAlias"
        val fingerprint = try {
            if (!keyStore.containsAlias(fullAlias)) {
                val kpg = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_RSA, ANDROID_KEYSTORE)
                val spec = KeyGenParameterSpec.Builder(
                    fullAlias,
                    KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY
                )
                    .setKeySize(2048)
                    .setDigests(KeyProperties.DIGEST_SHA256, KeyProperties.DIGEST_SHA512)
                    .setSignaturePaddings(KeyProperties.SIGNATURE_PADDING_RSA_PKCS1)
                    .build()
                kpg.initialize(spec)
                kpg.generateKeyPair()
            }
            val pubKey = keyStore.getCertificate(fullAlias)?.publicKey?.encoded
                ?: fullAlias.toByteArray(StandardCharsets.UTF_8)
            val digest = MessageDigest.getInstance("SHA-256").digest(pubKey)
            digest.joinToString(":") { "%02X".format(it) }
        } catch (_: Exception) {
            Sha256Util.hashString("$safeAlias|$organization").uppercase().chunked(2).joinToString(":")
        }

        val now = System.currentTimeMillis()
        prefs.edit()
            .putString("active_alias", safeAlias)
            .putString("profile_${safeAlias}_org", organization.ifBlank { "NexBrand" })
            .putLong("profile_${safeAlias}_ts", now)
            .putString("profile_${safeAlias}_fp", fingerprint)
            .apply()

        val all = getSavedAliases().toMutableSet()
        all.add(safeAlias)
        prefs.edit().putStringSet("aliases", all).apply()

        return SigningProfile(
            alias = safeAlias,
            organization = organization.ifBlank { "NexBrand" },
            createdAt = now,
            fingerprintSha256 = fingerprint,
            keyAlgorithm = "RSA-2048 / SHA-256",
            isHardwareBacked = keyStore.containsAlias(fullAlias)
        )
    }

    fun getProfiles(): List<SigningProfile> {
        return getSavedAliases().map { alias ->
            SigningProfile(
                alias = alias,
                organization = prefs.getString("profile_${alias}_org", "NexBrand") ?: "NexBrand",
                createdAt = prefs.getLong("profile_${alias}_ts", System.currentTimeMillis()),
                fingerprintSha256 = prefs.getString("profile_${alias}_fp", "") ?: "",
                keyAlgorithm = "RSA-2048 / SHA-256",
                isHardwareBacked = runCatching { keyStore.containsAlias("nexsign_$alias") }.getOrDefault(false)
            )
        }.sortedByDescending { it.createdAt }
    }

    /** Key and certificate of the active signing profile; a debug profile is created if none exists. */
    fun signingKey(): Pair<PrivateKey, X509Certificate> {
        val alias = getActiveAlias()?.takeIf { keyStore.containsAlias("nexsign_$it") }
            ?: createSigningIdentity("nexbuild_debug", "NexBrand").alias
        val key = keyStore.getKey("nexsign_$alias", null) as PrivateKey
        return key to (keyStore.getCertificate("nexsign_$alias") as X509Certificate)
    }

    fun getActiveAlias(): String? = prefs.getString("active_alias", null)

    fun setActiveAlias(alias: String) {
        prefs.edit().putString("active_alias", alias).apply()
    }

    fun deleteProfile(alias: String) {
        runCatching {
            val fullAlias = "nexsign_$alias"
            if (keyStore.containsAlias(fullAlias)) keyStore.deleteEntry(fullAlias)
        }
        val all = getSavedAliases().toMutableSet()
        all.remove(alias)
        prefs.edit()
            .putStringSet("aliases", all)
            .remove("profile_${alias}_org")
            .remove("profile_${alias}_ts")
            .remove("profile_${alias}_fp")
            .remove("enc_pwd_$alias")
            .apply()
        if (getActiveAlias() == alias) {
            prefs.edit().putString("active_alias", all.firstOrNull()).apply()
        }
    }

    private fun getSavedAliases(): Set<String> = prefs.getStringSet("aliases", emptySet()) ?: emptySet()

    private fun getOrCreateMasterKey(): SecretKey {
        keyStore.getEntry(MASTER_KEY_ALIAS, null)?.let { entry ->
            if (entry is KeyStore.SecretKeyEntry) return entry.secretKey
        }
        val keyGen = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
        val spec = KeyGenParameterSpec.Builder(
            MASTER_KEY_ALIAS,
            KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
        )
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        keyGen.init(spec)
        return keyGen.generateKey()
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val MASTER_KEY_ALIAS = "nexbuild_aes_master_key"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
        private const val IV_LENGTH = 12
        private const val GCM_TAG_BITS = 128
        private const val PREFS_NAME = "nexbuild_keystore_vault"
    }
}
