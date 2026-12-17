package com.olaha.relay.auth

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RelayAuthTest {

    private fun hex(bytes: ByteArray): String =
        bytes.joinToString("") { "%02x".format(it.toInt() and 0xff) }

    private fun bytes(hex: String): ByteArray =
        hex.chunked(2).map { it.toInt(16).toByte() }.toByteArray()

    @Test
    fun keyedBlake2bMatchesKnownAnswer() {
        // Python: hashlib.blake2b(b"OLATLV1test", digest_size=32,
        //                        key=bytes(range(32))).hexdigest()
        val keyed = RelayAuth.deriveAuthKey(ByteArray(32) { it.toByte() }, "OLATLV1test".toByteArray())
        assertEquals(
            "127bd8f2281544ad6ce1cc1da9e5d71e672a52bfee65aba771bb4653233f6963",
            hex(keyed),
        )
    }

    @Test
    fun x25519AgreementMatchesRfc7748Vector() {
        val alicePrivate = bytes("77076d0a7318a57d3c16c17251b26645df4c2f87ebc0992ab177fba51db92c2a")
        val alicePublic = bytes("8520f0098930a754748b7ddcb43ef75a0dbf3a0d26381af4eba4a98eaa9b4e6a")
        val bobPrivate = bytes("5dab087e624a8a4b79e17f8b83800ee66f3bb1292618b6fd1c2f8b27ff88e0eb")
        val bobPublic = bytes("de9edb7d7b7dc1b4d35b61c2ece435373f8343c85b78674dadfc7e146f882b4f")
        val expected = "4a5d9d5ba4ce2de1728e3bf480350f25e07e21c947d19e3376f09b3c1e161742"

        assertEquals(expected, hex(RelayAuth.sharedSecret(alicePrivate, bobPublic)!!))
        assertEquals(expected, hex(RelayAuth.sharedSecret(bobPrivate, alicePublic)!!))
        assertEquals(hex(alicePublic), hex(RelayAuth.publicKeyOf(alicePrivate)))
        assertEquals(hex(bobPublic), hex(RelayAuth.publicKeyOf(bobPrivate)))
    }

    @Test
    fun x25519RejectsTheAllZeroLowOrderResult() {
        assertNull(RelayAuth.sharedSecret(ByteArray(32) { 1 }, ByteArray(32)))
    }

    @Test
    fun sharedSecretIsSymmetricForGeneratedKeys() {
        val a = RelayAuth.generateKeyPair()
        val b = RelayAuth.generateKeyPair()
        assertArrayEquals(RelayAuth.sharedSecret(a.privateKey, b.publicKey), RelayAuth.sharedSecret(b.privateKey, a.publicKey))
    }

    @Test
    fun confirmationTagRoundTripsAndRejectsTampering() {
        val key = ByteArray(32) { it.toByte() }
        val nonce = ByteArray(12) { (0x10 + it).toByte() }
        val aad = RelayAuth.ackAad(
            RelayAuth.ROLE_SCOOTER,
            bytes("0102"),
            bytes("aabb"),
            ByteArray(32) { 7 },
            nonce,
        )
        val tag = RelayAuth.confirmationTag(key, nonce, aad)
        assertEquals(RelayAuth.TAG_BYTES, tag.size)
        assertTrue(RelayAuth.verifyConfirmation(key, nonce, aad, tag))
        // Deterministic for the same inputs.
        assertArrayEquals(tag, RelayAuth.confirmationTag(key, nonce, aad))

        val tampered = tag.copyOf().also { it[0] = (it[0] + 1).toByte() }
        assertFalse(RelayAuth.verifyConfirmation(key, nonce, aad, tampered))
        assertFalse(RelayAuth.verifyConfirmation(ByteArray(32) { 1 }, nonce, aad, tag))
        assertFalse(RelayAuth.verifyConfirmation(key, ByteArray(12), aad, tag))
        assertFalse(RelayAuth.verifyConfirmation(key, nonce, aad + 0, tampered))
    }

    @Test
    fun authTranscriptDiffersByRoleAndBindsEveryField() {
        val challenge = ByteArray(32) { 3 }
        val scooter = RelayAuth.authTranscript(RelayAuth.ROLE_SCOOTER, bytes("01"), bytes("02"), challenge)
        val phone = RelayAuth.authTranscript(RelayAuth.ROLE_PHONE, bytes("01"), bytes("02"), challenge)
        assertFalse(scooter.contentEquals(phone))
        val otherChallenge = challenge.copyOf().also { it[0] = 4 }
        assertFalse(
            scooter.contentEquals(
                RelayAuth.authTranscript(RelayAuth.ROLE_SCOOTER, bytes("01"), bytes("02"), otherChallenge)
            )
        )
    }

    @Test
    fun handshakeRoundTripsBetweenDeviceAndRelay() {
        val relay = RelayAuth.generateKeyPair()
        val device = RelayAuth.generateKeyPair()
        val relayId = bytes("00112233445566778899aabbccddeeff")
        val deviceId = bytes("d725b8e168bfd3b39053bffd762b522d")
        val challenge = RelayAuth.randomChallenge()

        val (nonce, tag) = deviceConfirmation(
            role = RelayAuth.ROLE_SCOOTER,
            deviceId = deviceId,
            devicePrivateKey = device.privateKey,
            relayId = relayId,
            relayPublicKey = relay.publicKey,
            challenge = challenge,
        )!!

        val verifier = RelayStreamAuthenticator(relay.privateKey, relayId) { _, _ -> device.publicKey }
        assertTrue(verifier.verify(RelayAuth.ROLE_SCOOTER, deviceId, challenge, nonce, tag))

        // Role, device id, challenge, nonce and tag are all bound.
        assertFalse(verifier.verify(RelayAuth.ROLE_PHONE, deviceId, challenge, nonce, tag))
        assertFalse(verifier.verify(RelayAuth.ROLE_SCOOTER, bytes("00"), challenge, nonce, tag))
        val otherChallenge = challenge.copyOf().also { it[0] = (it[0] + 1).toByte() }
        assertFalse(verifier.verify(RelayAuth.ROLE_SCOOTER, deviceId, otherChallenge, nonce, tag))
        assertFalse(verifier.verify(RelayAuth.ROLE_SCOOTER, deviceId, challenge, ByteArray(12), tag))
        val tampered = tag.copyOf().also { it[0] = (it[0] + 1).toByte() }
        assertFalse(verifier.verify(RelayAuth.ROLE_SCOOTER, deviceId, challenge, nonce, tampered))

        // An unregistered device can never authenticate.
        val unknown = RelayStreamAuthenticator(relay.privateKey, relayId) { _, _ -> null }
        assertFalse(unknown.verify(RelayAuth.ROLE_SCOOTER, deviceId, challenge, nonce, tag))
    }

    @Test
    fun deviceProofMatchesTheSharedProtocolVector() {
        val relayPrivate = bytes("77076d0a7318a57d3c16c17251b26645df4c2f87ebc0992ab177fba51db92c2a")
        val devicePrivate = bytes("5dab087e624a8a4b79e17f8b83800ee66f3bb1292618b6fd1c2f8b27ff88e0eb")
        val proof = deviceConfirmation(
            role = RelayAuth.ROLE_SCOOTER,
            deviceId = bytes("01020304"),
            devicePrivateKey = devicePrivate,
            relayId = bytes("aabbccdd"),
            relayPublicKey = RelayAuth.publicKeyOf(relayPrivate),
            challenge = ByteArray(32) { 7 },
            nonce = bytes("000102030405060708090a0b"),
        )!!
        assertEquals("9b38867f24b3abd1649bd3325685647a", hex(proof.second))
    }

    @Test
    fun encodeIsTheDocumentedTlv() {
        // magic "OLATLV1" + tag 0x0001 + len 0x00000003 + "abc"
        assertEquals(
            "4f4c41544c5631000100000003616263",
            hex(RelayAuth.encode(RelayAuth.TAG_LABEL to "abc".toByteArray())),
        )
        assertNotNull(RelayAuth.encode())
    }
}
