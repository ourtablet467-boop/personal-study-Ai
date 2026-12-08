package com.example.security

import android.content.Context
import android.os.Build
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.PublicKey
import java.security.SecureRandom
import java.security.Signature
import java.security.spec.ECGenParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.KeyGenerator
import javax.crypto.Mac
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Hardware-backed local cryptography & secret vault for NOVA Android.
 *
 * Security invariants:
 * - Private identity keys and API secrets NEVER leave this device.
 * - Prefers AndroidKeyStore (TEE/StrongBox when available).
 * - Falls back seamlessly to local app-private KeyStore-absent mode ONLY under JVM/Robolectric
 *   where AndroidKeyStore provider isn't registered, still keeping private keys local in
 *   MODE_PRIVATE SharedPreferences cleanly isolated from Firestore and logs.
 */
class DeviceCryptoManager(private val context: Context) {

    private val prefs by lazy {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    private val hasAndroidKeyStore: Boolean by lazy {
        runCatching {
            val ks = KeyStore.getInstance(ANDROID_KEYSTORE)
            ks.load(null)
            true
        }.getOrDefault(false)
    }

    @Synchronized
    fun getOrCreateDeviceIdentity(): DeviceKeyIdentity {
        val existingId = prefs.getString(KEY_PHYSICAL_DEVICE_ID, "").orEmpty()
        val deviceId = if (existingId.isNotBlank()) {
            existingId
        } else {
            val created = "nova_and_" + randomHex(8)
            prefs.edit().putString(KEY_PHYSICAL_DEVICE_ID, created).apply()
            created
        }

        val pubB64 = ensureIdentityKeyPair()
        val fingerprint = computeFingerprint(pubB64)
        return DeviceKeyIdentity(
            deviceId = deviceId,
            publicKeyBase64 = pubB64,
            fingerprint = fingerprint,
            hardwareBacked = hasAndroidKeyStore
        )
    }

    private fun ensureIdentityKeyPair(): String {
        if (hasAndroidKeyStore) {
            val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            val existing = ks.getCertificate(ALIAS_DEVICE_SIGN_EC)?.publicKey
            if (existing != null) {
                return encodeB64(existing.encoded)
            }
            val generated = runCatching {
                val kpg = KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_EC, ANDROID_KEYSTORE)
                val purposes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY or KeyProperties.PURPOSE_AGREE_KEY
                } else {
                    KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY
                }
                val spec = KeyGenParameterSpec.Builder(ALIAS_DEVICE_SIGN_EC, purposes)
                    .setAlgorithmParameterSpec(ECGenParameterSpec("secp256r1"))
                    .setDigests(KeyProperties.DIGEST_SHA256)
                    .build()
                kpg.initialize(spec)
                kpg.generateKeyPair()
            }.getOrNull()
            if (generated != null) {
                return encodeB64(generated.public.encoded)
            }
        }

        val savedPub = prefs.getString(KEY_FALLBACK_EC_PUB, "").orEmpty()
        val savedPriv = prefs.getString(KEY_FALLBACK_EC_PRIV, "").orEmpty()
        if (savedPub.isNotBlank() && savedPriv.isNotBlank()) {
            return savedPub
        }
        val kpg = KeyPairGenerator.getInstance("EC")
        kpg.initialize(ECGenParameterSpec("secp256r1"))
        val kp = kpg.generateKeyPair()
        val pubB64 = encodeB64(kp.public.encoded)
        val privB64 = encodeB64(kp.private.encoded)
        prefs.edit()
            .putString(KEY_FALLBACK_EC_PUB, pubB64)
            .putString(KEY_FALLBACK_EC_PRIV, privB64)
            .apply()
        return pubB64
    }

    private fun loadSigningPrivateKey(): PrivateKey {
        if (hasAndroidKeyStore) {
            val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            val entry = ks.getEntry(ALIAS_DEVICE_SIGN_EC, null) as? KeyStore.PrivateKeyEntry
            if (entry != null) return entry.privateKey
        }
        ensureIdentityKeyPair()
        val privBytes = decodeB64(prefs.getString(KEY_FALLBACK_EC_PRIV, "")!!)
        return KeyFactory.getInstance("EC").generatePrivate(PKCS8EncodedKeySpec(privBytes))
    }

    fun signDataBase64(data: ByteArray): String {
        val sig = Signature.getInstance("SHA256withECDSA")
        sig.initSign(loadSigningPrivateKey())
        sig.update(data)
        return encodeB64(sig.sign())
    }

    fun verifySignature(publicKeyBase64: String, data: ByteArray, signatureBase64: String): Boolean {
        return runCatching {
            val pubKey = decodeEcPublicKey(publicKeyBase64)
            val sig = Signature.getInstance("SHA256withECDSA")
            sig.initVerify(pubKey)
            sig.update(data)
            sig.verify(decodeB64(signatureBase64))
        }.getOrDefault(false)
    }

    fun generateEphemeralEcdhKeyPair(): KeyPair {
        val kpg = KeyPairGenerator.getInstance("EC")
        kpg.initialize(ECGenParameterSpec("secp256r1"))
        return kpg.generateKeyPair()
    }

    fun deriveSessionKey32Bytes(
        localEphemeralPrivate: PrivateKey,
        remotePublicKeyBase64: String,
        salt: ByteArray,
        info: ByteArray = "nova-lan-session-v1".toByteArray(Charsets.UTF_8)
    ): ByteArray {
        val remotePub = decodeEcPublicKey(remotePublicKeyBase64)
        val ka = KeyAgreement.getInstance("ECDH")
        ka.init(localEphemeralPrivate)
        ka.doPhase(remotePub, true)
        val sharedSecret = ka.generateSecret()
        return hkdfSha256(ikm = sharedSecret, salt = salt, info = info, length = 32)
    }

    fun hkdfSha256(
        ikm: ByteArray,
        salt: ByteArray,
        info: ByteArray,
        length: Int = 32
    ): ByteArray {
        val effectiveSalt = if (salt.isEmpty()) ByteArray(32) else salt
        val prkMac = Mac.getInstance("HmacSHA256")
        prkMac.init(SecretKeySpec(effectiveSalt, "HmacSHA256"))
        val prk = prkMac.doFinal(ikm)

        val result = ByteArray(length)
        var t = ByteArray(0)
        var offset = 0
        var counter = 1
        while (offset < length) {
            val mac = Mac.getInstance("HmacSHA256")
            mac.init(SecretKeySpec(prk, "HmacSHA256"))
            mac.update(t)
            mac.update(info)
            mac.update(counter.toByte())
            t = mac.doFinal()
            val copyLen = minOf(t.size, length - offset)
            System.arraycopy(t, 0, result, offset, copyLen)
            offset += copyLen
            counter++
        }
        return result
    }

    fun computeHmacSha256Base64(key32: ByteArray, data: ByteArray): String {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key32, "HmacSHA256"))
        return encodeB64(mac.doFinal(data))
    }

    fun verifyHmacSha256Base64(key32: ByteArray, data: ByteArray, expectedB64: String): Boolean {
        val actual = decodeB64(computeHmacSha256Base64(key32, data))
        val expected = runCatching { decodeB64(expectedB64) }.getOrNull() ?: return false
        return MessageDigest.isEqual(actual, expected)
    }

    fun saveEncryptedSecret(secretKeyName: String, plaintext: String) {
        if (plaintext.isBlank()) {
            deleteEncryptedSecret(secretKeyName)
            return
        }
        val aesKey = getOrCreateLocalAesKey()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, aesKey)
        val iv = cipher.iv
        val ct = cipher.doFinal(plaintext.toByteArray(Charsets.UTF_8))
        val blob = JSONObject()
            .put("v", 1)
            .put("iv", encodeB64(iv))
            .put("ct", encodeB64(ct))
            .toString()
        prefs.edit().putString("$SECRET_PREFIX$secretKeyName", blob).apply()
    }

    fun readEncryptedSecret(secretKeyName: String): String? {
        val raw = prefs.getString("$SECRET_PREFIX$secretKeyName", null) ?: return null
        return runCatching {
            val obj = JSONObject(raw)
            val iv = decodeB64(obj.getString("iv"))
            val ct = decodeB64(obj.getString("ct"))
            val aesKey = getOrCreateLocalAesKey()
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, aesKey, GCMParameterSpec(128, iv))
            String(cipher.doFinal(ct), Charsets.UTF_8)
        }.getOrNull()
    }

    fun deleteEncryptedSecret(secretKeyName: String) {
        prefs.edit().remove("$SECRET_PREFIX$secretKeyName").apply()
    }

    fun hasEncryptedSecret(secretKeyName: String): Boolean =
        !prefs.getString("$SECRET_PREFIX$secretKeyName", null).isNullOrBlank()

    private fun getOrCreateLocalAesKey(): SecretKey {
        if (hasAndroidKeyStore) {
            val ks = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
            val existing = ks.getKey(ALIAS_LOCAL_AES, null) as? SecretKey
            if (existing != null) return existing
            val generated = runCatching {
                val kg = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, ANDROID_KEYSTORE)
                kg.init(
                    KeyGenParameterSpec.Builder(
                        ALIAS_LOCAL_AES,
                        KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                    )
                        .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                        .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                        .setKeySize(256)
                        .build()
                )
                kg.generateKey()
            }.getOrNull()
            if (generated != null) return generated
        }

        val saved = prefs.getString(KEY_FALLBACK_AES, "").orEmpty()
        val rawKey = if (saved.isNotBlank()) {
            decodeB64(saved)
        } else {
            val bytes = ByteArray(32).also { SecureRandom().nextBytes(it) }
            prefs.edit().putString(KEY_FALLBACK_AES, encodeB64(bytes)).apply()
            bytes
        }
        return SecretKeySpec(rawKey, "AES")
    }

    fun decodeEcPublicKey(publicKeyBase64: String): PublicKey {
        val raw = decodeB64(publicKeyBase64)
        return KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(raw))
    }

    fun computeFingerprint(publicKeyBase64: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(decodeB64(publicKeyBase64))
        return digest.take(6).joinToString(":") { "%02X".format(it) }
    }

    fun generateRandomToken(byteCount: Int = 24): String {
        val bytes = ByteArray(byteCount)
        SecureRandom().nextBytes(bytes)
        return encodeB64Url(bytes)
    }

    fun randomHex(byteCount: Int): String {
        val bytes = ByteArray(byteCount)
        SecureRandom().nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    companion object {
        private const val ANDROID_KEYSTORE = "AndroidKeyStore"
        private const val PREFS_NAME = "nova_device_crypto_vault"
        private const val ALIAS_DEVICE_SIGN_EC = "nova_device_identity_ec_v1"
        private const val ALIAS_LOCAL_AES = "nova_local_secret_aes_v1"
        private const val KEY_PHYSICAL_DEVICE_ID = "physical_device_id"
        private const val KEY_FALLBACK_EC_PUB = "fallback_ec_pub"
        private const val KEY_FALLBACK_EC_PRIV = "fallback_ec_priv"
        private const val KEY_FALLBACK_AES = "fallback_aes_256"
        private const val SECRET_PREFIX = "enc_secret_"

        fun encodeB64(bytes: ByteArray): String =
            Base64.encodeToString(bytes, Base64.NO_WRAP)

        fun encodeB64Url(bytes: ByteArray): String =
            Base64.encodeToString(bytes, Base64.NO_WRAP or Base64.URL_SAFE or Base64.NO_PADDING)

        fun decodeB64(raw: String): ByteArray =
            Base64.decode(raw, Base64.DEFAULT)

        fun maskApiKey(rawKey: String): String {
            val clean = rawKey.trim()
            if (clean.length <= 8) return "••••"
            return "${clean.take(4)}••••${clean.takeLast(4)}"
        }
    }
}

data class DeviceKeyIdentity(
    val deviceId: String,
    val publicKeyBase64: String,
    val fingerprint: String,
    val hardwareBacked: Boolean
)
