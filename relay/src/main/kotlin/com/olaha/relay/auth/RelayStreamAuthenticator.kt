package com.olaha.relay.auth

/**
 * Verifies one device's stream confirmation tag against the relay's identity
 * key and the device public key registered for `(role, deviceId)`.
 *
 * See [RelayAuth] for the construction. Never throws: any missing key,
 * malformed input or mismatch is simply `false` (the caller fails the stream).
 */
class RelayStreamAuthenticator(
    private val relayPrivateKey: ByteArray,
    private val relayId: ByteArray,
    private val deviceKey: (role: String, deviceId: ByteArray) -> ByteArray?
) {
    fun verify(
        role: String,
        deviceId: ByteArray,
        challenge: ByteArray,
        nonce: ByteArray,
        tag: ByteArray,
        /** Candidate key from Hello for a first-time bind, after proof succeeds. */
        candidateDevicePublicKey: ByteArray? = null,
    ): Boolean {
        if (relayPrivateKey.size != RelayAuth.KEY_BYTES) return false
        if (relayId.isEmpty() || challenge.size != RelayAuth.CHALLENGE_BYTES) return false
        if (nonce.size != RelayAuth.NONCE_BYTES || tag.isEmpty()) return false
        val devicePublicKey = candidateDevicePublicKey
            ?: deviceKey(role, deviceId)
            ?: return false
        if (devicePublicKey.size != RelayAuth.KEY_BYTES) return false
        val shared = RelayAuth.sharedSecret(relayPrivateKey, devicePublicKey) ?: return false
        val transcript = RelayAuth.authTranscript(role, deviceId, relayId, challenge)
        val authKey = RelayAuth.deriveAuthKey(shared, transcript)
        val aad = RelayAuth.ackAad(role, deviceId, relayId, challenge, nonce)
        return RelayAuth.verifyConfirmation(authKey, nonce, aad, tag)
    }
}

/**
 * Device side of the handshake: the nonce and confirmation tag to send back
 * for [challenge], or null when the relay public key is unusable.
 *
 * Lives here so the apps and the relay tests share one implementation; the
 * device apps supply their identity private key and the pinned relay key.
 */
fun deviceConfirmation(
    role: String,
    deviceId: ByteArray,
    devicePrivateKey: ByteArray,
    relayId: ByteArray,
    relayPublicKey: ByteArray,
    challenge: ByteArray,
    nonce: ByteArray = RelayAuth.randomNonce()
): Pair<ByteArray, ByteArray>? {
    if (nonce.size != RelayAuth.NONCE_BYTES) return null
    val shared = RelayAuth.sharedSecret(devicePrivateKey, relayPublicKey) ?: return null
    val transcript = RelayAuth.authTranscript(role, deviceId, relayId, challenge)
    val authKey = RelayAuth.deriveAuthKey(shared, transcript)
    val aad = RelayAuth.ackAad(role, deviceId, relayId, challenge, nonce)
    return nonce to RelayAuth.confirmationTag(authKey, nonce, aad)
}
