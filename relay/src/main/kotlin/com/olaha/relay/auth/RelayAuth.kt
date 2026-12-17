package com.olaha.relay.auth

import org.bouncycastle.crypto.InvalidCipherTextException
import org.bouncycastle.crypto.agreement.X25519Agreement
import org.bouncycastle.crypto.digests.Blake2bDigest
import org.bouncycastle.crypto.modes.ChaCha20Poly1305
import org.bouncycastle.crypto.params.AEADParameters
import org.bouncycastle.crypto.params.KeyParameter
import org.bouncycastle.crypto.params.X25519PrivateKeyParameters
import org.bouncycastle.crypto.params.X25519PublicKeyParameters
import java.nio.ByteBuffer
import java.security.SecureRandom

/**
 * Cryptographic construction for relay stream authentication, following
 * `docs/SECURITY_CONTRACT.md` ("Relay identity and authentication").
 *
 * The relay has a long-term X25519 keypair (`relay_pub` is pinned by the
 * devices' configuration). Every device (scooter, phone) has its own X25519
 * identity keypair, registered with the relay. On each stream the relay sends
 * a fresh 32-byte challenge plus its relay id, and the device answers with an
 * empty-plaintext ChaCha20-Poly1305 tag:
 *
 * ```
 * dh    = X25519(device_priv, relay_pub) = X25519(relay_priv, device_pub)
 * T     = OLATLV1("ola-relay-auth-v1", role, device_id, relay_id, challenge)
 * k_auth = BLAKE2b-256(key = dh, message = T)
 * AAD   = OLATLV1("ola-relay-auth-ack-v1", role, device_id, relay_id,
 *                 challenge, nonce)
 * tag   = ChaCha20-Poly1305(k_auth, nonce, aad = AAD, plaintext = "")
 * ```
 *
 * The relay recomputes `k_auth` from its private key and the registered
 * device public key, and verifies the tag. This authenticates the device to
 * the relay for routing only; it is not the phone's end-to-end ack
 * authentication to the scooter and confers no deletion or loss authority.
 *
 * This is our concrete proposal for the construction the contract leaves
 * "pending security review"; the transcript tags below are part of it.
 */
object RelayAuth {
    const val KEY_BYTES = 32
    const val NONCE_BYTES = 12
    const val TAG_BYTES = 16
    const val CHALLENGE_BYTES = 32

    const val MAGIC = "OLATLV1"
    const val AUTH_LABEL = "ola-relay-auth-v1"
    const val ACK_LABEL = "ola-relay-auth-ack-v1"

    const val ROLE_SCOOTER = "scooter"
    const val ROLE_PHONE = "phone"

    // OLATLV1 field tags (part of the reviewed transcript).
    const val TAG_LABEL = 1
    const val TAG_ROLE = 2
    const val TAG_DEVICE_ID = 3
    const val TAG_RELAY_ID = 4
    const val TAG_CHALLENGE = 5
    const val TAG_NONCE = 6

    private val secureRandom = SecureRandom()

    /** A fresh X25519 keypair: private scalar and public point, 32 bytes each. */
    class KeyPair(val privateKey: ByteArray, val publicKey: ByteArray)

    fun generateKeyPair(): KeyPair {
        val privateKey = X25519PrivateKeyParameters(secureRandom)
        return KeyPair(
            privateKey = privateKey.encoded,
            publicKey = privateKey.generatePublicKey().encoded,
        )
    }

    fun publicKeyOf(privateKey: ByteArray): ByteArray =
        X25519PrivateKeyParameters(privateKey, 0).generatePublicKey().encoded

    fun randomChallenge(): ByteArray = ByteArray(CHALLENGE_BYTES).also(secureRandom::nextBytes)

    fun randomNonce(): ByteArray = ByteArray(NONCE_BYTES).also(secureRandom::nextBytes)

    /**
     * X25519 shared secret. Returns null for an all-zero result, the
     * low-order-point case the contract says to reject.
     */
    fun sharedSecret(privateKey: ByteArray, publicKey: ByteArray): ByteArray? {
        if (privateKey.size != KEY_BYTES || publicKey.size != KEY_BYTES) return null
        return try {
            val agreement = X25519Agreement()
            agreement.init(X25519PrivateKeyParameters(privateKey, 0))
            val secret = ByteArray(agreement.agreementSize)
            agreement.calculateAgreement(X25519PublicKeyParameters(publicKey, 0), secret, 0)
            secret.takeIf { value -> value.any { it.toInt() != 0 } }
        } catch (_: Exception) {
            // Low-order public key: BouncyCastle refuses the all-zero result.
            null
        }
    }

    /** The `T` transcript of the auth key derivation. */
    fun authTranscript(
        role: String,
        deviceId: ByteArray,
        relayId: ByteArray,
        challenge: ByteArray,
    ): ByteArray = encode(
        TAG_LABEL to AUTH_LABEL.toByteArray(Charsets.US_ASCII),
        TAG_ROLE to role.toByteArray(Charsets.US_ASCII),
        TAG_DEVICE_ID to deviceId,
        TAG_RELAY_ID to relayId,
        TAG_CHALLENGE to challenge,
    )

    /** The AAD bound into the confirmation tag. */
    fun ackAad(
        role: String,
        deviceId: ByteArray,
        relayId: ByteArray,
        challenge: ByteArray,
        nonce: ByteArray,
    ): ByteArray = encode(
        TAG_LABEL to ACK_LABEL.toByteArray(Charsets.US_ASCII),
        TAG_ROLE to role.toByteArray(Charsets.US_ASCII),
        TAG_DEVICE_ID to deviceId,
        TAG_RELAY_ID to relayId,
        TAG_CHALLENGE to challenge,
        TAG_NONCE to nonce,
    )

    /** `BLAKE2b-256(key = dh, message = transcript)`. */
    fun deriveAuthKey(sharedSecret: ByteArray, transcript: ByteArray): ByteArray {
        // BLAKE2b digest sizes are given in bytes (32 = 256 bits).
        val digest = Blake2bDigest(sharedSecret, 32, null, null)
        digest.update(transcript, 0, transcript.size)
        return ByteArray(32).also { digest.doFinal(it, 0) }
    }

    /** Empty-plaintext ChaCha20-Poly1305 tag (16 bytes) for [authKey]. */
    fun confirmationTag(authKey: ByteArray, nonce: ByteArray, aad: ByteArray): ByteArray {
        require(authKey.size == KEY_BYTES) { "auth key must be $KEY_BYTES bytes" }
        require(nonce.size == NONCE_BYTES) { "nonce must be $NONCE_BYTES bytes" }
        val aead = ChaCha20Poly1305()
        aead.init(true, AEADParameters(KeyParameter(authKey), TAG_BYTES * 8, nonce, aad))
        val out = ByteArray(aead.getOutputSize(0))
        val len = aead.processBytes(ByteArray(0), 0, 0, out, 0)
        aead.doFinal(out, len)
        return out
    }

    /** Constant-time verification of [tag] for [authKey]. Never throws. */
    fun verifyConfirmation(
        authKey: ByteArray,
        nonce: ByteArray,
        aad: ByteArray,
        tag: ByteArray,
    ): Boolean {
        if (authKey.size != KEY_BYTES || nonce.size != NONCE_BYTES || tag.isEmpty()) return false
        return try {
            val aead = ChaCha20Poly1305()
            aead.init(false, AEADParameters(KeyParameter(authKey), TAG_BYTES * 8, nonce, aad))
            val out = ByteArray(maxOf(aead.getOutputSize(tag.size), TAG_BYTES))
            val len = aead.processBytes(tag, 0, tag.size, out, 0)
            aead.doFinal(out, len)
            true
        } catch (_: InvalidCipherTextException) {
            false
        } catch (_: Exception) {
            false
        }
    }

    /** OLATLV1: magic, then fields as `tag:u16be || length:u32be || value`. */
    fun encode(vararg fields: Pair<Int, ByteArray>): ByteArray {
        val magic = MAGIC.toByteArray(Charsets.US_ASCII)
        var size = magic.size
        for ((_, value) in fields) size += 2 + 4 + value.size
        val buffer = ByteBuffer.allocate(size).put(magic)
        for ((tag, value) in fields) {
            buffer.putShort(tag.toShort())
            buffer.putInt(value.size)
            buffer.put(value)
        }
        return buffer.array()
    }
}
