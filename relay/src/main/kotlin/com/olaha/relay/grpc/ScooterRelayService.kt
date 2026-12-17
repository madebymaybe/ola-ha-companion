package com.olaha.relay.grpc

import com.google.protobuf.ByteString
import com.olaha.relay.auth.RelayAuth
import com.olaha.relay.auth.RelayStreamAuthenticator
import com.olaha.relay.config.RelayConfig
import com.olaha.relay.metrics.RelayMetrics
import com.olaha.relay.storage.QuotaScope
import com.olaha.relay.storage.SqliteRelayStore
import com.olaha.relay.storage.StoreBatchResult
import com.olaha.relay.util.randomBytes
import com.olaha.relay.util.toHex
import com.olaha.sync.v1.PhoneRegistrationResult
import com.olaha.sync.v1.RelayChallenge
import com.olaha.sync.v1.RelayStored
import com.olaha.sync.v1.ScooterCommand
import com.olaha.sync.v1.ScooterFrame
import com.olaha.sync.v1.ScooterHello
import com.olaha.sync.v1.ScooterRelayGrpcKt
import io.grpc.Status
import io.grpc.StatusException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.slf4j.LoggerFactory
import java.util.concurrent.atomic.AtomicBoolean

/**
 * `ScooterRelay.Connect`: opaque batch ingest, phone routing registration, and
 * forwarding of phone acks. The relay never parses ciphertext and never treats
 * an ack as authoritative (ADR-0004).
 */
class ScooterRelayService(
    private val store: SqliteRelayStore,
    private val scooterSessions: SessionRegistry<ScooterSession>,
    private val phoneSessions: SessionRegistry<PhoneSession>,
    private val config: RelayConfig,
    private val metrics: RelayMetrics,
    private val clock: () -> Long = System::currentTimeMillis,
) : ScooterRelayGrpcKt.ScooterRelayCoroutineImplBase() {

    private val log = LoggerFactory.getLogger(ScooterRelayService::class.java)

    /**
     * Cryptographic stream verifier, or null while
     * `require_stream_authentication` is off (the placeholder handshake then
     * applies). Routing-only auth: it proves device identity to the relay and
     * confers no ack/deletion authority (ADR-0004).
     */
    private val authenticator: RelayStreamAuthenticator? =
        if (config.requireStreamAuthentication) {
            RelayStreamAuthenticator(config.relayPrivateKey, config.relayId) { role, deviceId ->
                store.deviceKey(role, deviceId)
            }
        } else {
            null
        }

    override fun connect(requests: Flow<ScooterFrame>): Flow<ScooterCommand> = channelFlow {
        val outgoing = Outgoing<ScooterCommand>()
        val authenticated = AtomicBoolean(false)
        var hello: ScooterHello? = null
        var issuedChallenge: ByteArray? = null
        var authenticationSeen = false
        var session: ScooterSession? = null
        var authDeadline: Job? = null

        val reader = launch {
            try {
                requests.collect { frame ->
                    when (frame.frameCase) {
                        ScooterFrame.FrameCase.HELLO -> {
                            if (hello != null) fail(Status.Code.INVALID_ARGUMENT, RelayErrorCodes.DUPLICATE_HELLO, "second Hello on the stream")
                            val h = frame.hello
                            if (h.scooterId.isEmpty()) fail(Status.Code.INVALID_ARGUMENT, RelayErrorCodes.BATCH_MALFORMED, "hello scooter_id is empty")
                            if (ProtocolVersions.negotiate(h.protocolVersion) == null) throw protocolVersionUnsupported(h.protocolVersion)
                            hello = h
                            val challenge = randomBytes(32)
                            issuedChallenge = challenge
                            if (authenticator != null) {
                                val identityKey = h.identityPublicKey.toByteArray()
                                if (identityKey.size != RelayAuth.KEY_BYTES) {
                                    throw authFailed("hello identity_public_key is missing or malformed")
                                }
                                // Do not bind on Hello: an unauthenticated
                                // client must not squat a previously unseen id.
                                // A different already-registered key fails now;
                                // a first-time key is bound only after its
                                // challenge response verifies below.
                                val registered = withContext(Dispatchers.IO) {
                                    store.deviceKey(RelayAuth.ROLE_SCOOTER, h.scooterId.toByteArray())
                                }
                                if (registered != null && !registered.contentEquals(identityKey)) {
                                    throw authFailed("scooter identity key does not match the registered one")
                                }
                            }
                            outgoing.send(
                                ScooterCommand.newBuilder().setChallenge(
                                    RelayChallenge.newBuilder()
                                        .setRelayId(ByteString.copyFrom(config.relayId))
                                        .setChallenge(ByteString.copyFrom(challenge))
                                        .build(),
                                ).build(),
                            )
                        }

                        ScooterFrame.FrameCase.AUTHENTICATION -> {
                            val h = hello ?: throw invalidFrameOrder("authentication before Hello")
                            if (authenticationSeen) throw authFailed("second authentication frame")
                            authenticationSeen = true
                            val verifier = authenticator
                            if (verifier != null) {
                                // X25519 challenge-response (SECURITY_CONTRACT,
                                // "Relay identity and authentication"): the
                                // device proves possession of its identity key
                                // over the relay's fresh challenge.
                                val challenge = issuedChallenge
                                    ?: throw authFailed("no challenge issued")
                                val nonce =
                                    frame.authentication.challengeResponseNonce.toByteArray()
                                val tag = frame.authentication.confirmationTag.toByteArray()
                                val verified = withContext(Dispatchers.IO) {
                                    verifier.verify(
                                        RelayAuth.ROLE_SCOOTER,
                                        h.scooterId.toByteArray(),
                                        challenge,
                                        nonce,
                                        tag,
                                        candidateDevicePublicKey = h.identityPublicKey.toByteArray(),
                                    )
                                }
                                if (!verified) throw authFailed("challenge response did not verify")
                                val bound = withContext(Dispatchers.IO) {
                                    store.bindDeviceKey(
                                        RelayAuth.ROLE_SCOOTER,
                                        h.scooterId.toByteArray(),
                                        h.identityPublicKey.toByteArray(),
                                    )
                                }
                                if (!bound) {
                                    throw authFailed("scooter identity key changed during authentication")
                                }
                            } else if (
                                config.requireAuthentication &&
                                frame.authentication.challengeResponseNonce.isEmpty()
                            ) {
                                // Placeholder framing check until
                                // require_stream_authentication is on.
                                throw authFailed("empty challenge response")
                            }
                            authenticated.set(true)
                            authDeadline?.cancel()
                            val s = ScooterSession(h.scooterId, outgoing)
                            session = s
                            scooterSessions.register(h.scooterId.toHex(), s)
                            log.debug(
                                "scooter {} authenticated ({})",
                                h.scooterId.toHex().take(8),
                                if (verifier != null) "verified" else "placeholder"
                            )
                        }

                        ScooterFrame.FrameCase.REGISTER_PHONE -> {
                            if (!authenticated.get()) throw authRequired()
                            val h = hello!!
                            val msg = frame.registerPhone
                            if (authenticator != null) {
                                // The scooter authorizes this phone: bind its
                                // identity key for stream authentication too.
                                val phoneKey = msg.phoneIdentityPublicKey.toByteArray()
                                if (phoneKey.size != RelayAuth.KEY_BYTES) {
                                    throw authFailed("phone identity_public_key is missing or malformed")
                                }
                                val bound = withContext(Dispatchers.IO) {
                                    store.bindDeviceKey(
                                        RelayAuth.ROLE_PHONE, msg.phoneId.toByteArray(), phoneKey
                                    )
                                }
                                if (!bound) {
                                    throw authFailed("phone identity key does not match the registered one")
                                }
                            }
                            val outcome = withContext(Dispatchers.IO) {
                                store.registerPhone(h.scooterId, msg.phoneId, msg.phoneIdentityPublicKey, clock())
                            }
                            if (outcome.registered) metrics.phoneRegistrations.incrementAndGet()
                            outgoing.send(
                                ScooterCommand.newBuilder().setPhoneRegistration(
                                    PhoneRegistrationResult.newBuilder()
                                        .setPhoneId(outcome.phoneId)
                                        .setRegistered(outcome.registered)
                                        .setErrorCode(outcome.errorCode)
                                        .build(),
                                ).build(),
                            )
                            if (outcome.registered) {
                                log.info(
                                    "scooter {} registered phone {}",
                                    h.scooterId.toHex().take(8), outcome.phoneId.toHex().take(8),
                                )
                            } else {
                                log.info(
                                    "scooter {} phone registration for {} rejected: {}",
                                    h.scooterId.toHex().take(8), outcome.phoneId.toHex().take(8), outcome.errorCode,
                                )
                            }
                        }

                        ScooterFrame.FrameCase.REVOKE_PHONE -> {
                            if (!authenticated.get()) throw authRequired()
                            val h = hello!!
                            val msg = frame.revokePhone
                            val outcome = withContext(Dispatchers.IO) {
                                store.revokePhone(h.scooterId, msg.phoneId, clock())
                            }
                            if (outcome.errorCode == "phone_revoked") metrics.phoneRevocations.incrementAndGet()
                            outgoing.send(
                                ScooterCommand.newBuilder().setPhoneRegistration(
                                    PhoneRegistrationResult.newBuilder()
                                        .setPhoneId(outcome.phoneId)
                                        .setRegistered(outcome.registered)
                                        .setErrorCode(outcome.errorCode)
                                        .build(),
                                ).build(),
                            )
                            log.info(
                                "scooter {} revoke phone {}: {}",
                                h.scooterId.toHex().take(8), outcome.phoneId.toHex().take(8), outcome.errorCode,
                            )
                        }

                        ScooterFrame.FrameCase.BATCH -> {
                            if (!authenticated.get()) throw authRequired()
                            handleBatch(frame, hello!!, outgoing)
                        }

                        // Unknown/future oneof variants are ignored, never interpreted.
                        ScooterFrame.FrameCase.FRAME_NOT_SET -> Unit
                        else -> Unit
                    }
                }
            } catch (e: StatusException) {
                metrics.streamErrors.incrementAndGet()
                outgoing.terminate(e)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                metrics.streamErrors.incrementAndGet()
                log.warn("scooter stream failed: {}", e.message)
                outgoing.terminate(internalError())
            } finally {
                session?.let { scooterSessions.remove(it.scooterId.toHex(), it) }
                outgoing.close()
            }
        }

        authDeadline = launch {
            delay(config.authDeadline.toMillis())
            if (!authenticated.get()) outgoing.terminate(authTimeout())
        }

        outgoing.consume { send(it) }
        reader.join()
    }

    private suspend fun handleBatch(
        frame: ScooterFrame,
        hello: ScooterHello,
        outgoing: Outgoing<ScooterCommand>,
    ) {
        val batch = frame.batch
        if (!batch.scooterId.equals(hello.scooterId)) {
            throw batchMalformed("batch scooter_id does not match the authenticated scooter")
        }
        val result = withContext(Dispatchers.IO) {
            store.storeBatch(
                scooterId = batch.scooterId,
                phoneId = batch.phoneId,
                batchId = batch.batchId,
                firstSequence = batch.firstSequence,
                lastSequence = batch.lastSequence,
                kind = batch.kindValue,
                envelopeVersion = batch.envelopeVersion,
                ciphertext = batch.ciphertext.toByteArray(),
                authenticatedScooterId = hello.scooterId,
                ttlMs = config.ttl.toMillis(),
                perScooterQuotaBytes = config.perScooterQuotaBytes,
                globalCapBytes = config.globalCapBytes,
                maxBatchBytes = config.maxBatchBytes,
                nowMs = clock(),
            )
        }
        when (result) {
            is StoreBatchResult.Stored -> {
                metrics.batchesStored.incrementAndGet()
                metrics.ciphertextBytesStored.addAndGet(batch.ciphertext.size().toLong())
                outgoing.send(relayStored(batch.batchId, result.acceptedAtUnixMs))
                // Routing hint only: the phone stream decides what to fetch.
                phoneSessions.get(batch.phoneId.toHex())?.wake()
                log.info(
                    "stored batch {}..{} for phone {} ({} bytes)",
                    batch.firstSequence, batch.lastSequence, batch.phoneId.toHex().take(8), batch.ciphertext.size(),
                )
            }

            is StoreBatchResult.Duplicate -> {
                metrics.duplicateBatches.incrementAndGet()
                outgoing.send(relayStored(batch.batchId, result.acceptedAtUnixMs))
                log.debug("idempotent retry for batch {}", batch.batchId.toHex().take(16))
            }

            is StoreBatchResult.Conflict -> {
                metrics.conflictingBatches.incrementAndGet()
                throw batchConflict(result.reason)
            }

            is StoreBatchResult.QuotaExceeded -> {
                metrics.quotaRejections.incrementAndGet()
                throw quotaExceeded(result.scope.name)
            }

            is StoreBatchResult.TooLarge -> throw batchTooLarge(result.size, result.limit)

            is StoreBatchResult.Malformed -> throw batchMalformed(result.reason)

            is StoreBatchResult.OutOfOrder -> throw batchOutOfOrder(result.reason)

            is StoreBatchResult.PhoneNotRegistered -> throw phoneNotRegistered(
                "phone ${result.phoneId.toHex().take(8)} is not registered for this scooter",
            )
        }
    }

    private fun relayStored(batchId: ByteString, acceptedAtUnixMs: Long): ScooterCommand =
        ScooterCommand.newBuilder().setRelayStored(
            RelayStored.newBuilder().setBatchId(batchId).setAcceptedAtUnixMs(acceptedAtUnixMs).build(),
        ).build()
}
