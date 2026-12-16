package com.olaha.relay

import com.olaha.relay.config.RelayConfig
import com.olaha.relay.grpc.PhoneRelayService
import com.olaha.relay.grpc.PhoneSession
import com.olaha.relay.grpc.ScooterRelayService
import com.olaha.relay.grpc.ScooterSession
import com.olaha.relay.grpc.SessionRegistry
import com.olaha.relay.grpc.superseded
import com.olaha.relay.metrics.RelayMetrics
import com.olaha.relay.storage.SqliteRelayStore
import io.grpc.Server
import io.grpc.netty.shaded.io.grpc.netty.GrpcSslContexts
import io.grpc.netty.shaded.io.grpc.netty.NettyServerBuilder
import java.net.InetSocketAddress
import java.util.concurrent.TimeUnit

/** Wires the gRPC services to the store and the per-device session registries. */
class RelayServer(
    val config: RelayConfig,
    val store: SqliteRelayStore,
    val metrics: RelayMetrics = RelayMetrics(),
) {
    val scooterSessions = SessionRegistry<ScooterSession> { it.outgoing.terminate(superseded()) }
    val phoneSessions = SessionRegistry<PhoneSession> { it.outgoing.terminate(superseded()) }

    val scooterService = ScooterRelayService(store, scooterSessions, phoneSessions, config, metrics)
    val phoneService = PhoneRelayService(store, scooterSessions, phoneSessions, config, metrics)

    fun build(): Server {
        val builder = NettyServerBuilder
            .forAddress(InetSocketAddress(config.listenHost, config.listenPort))
            .maxInboundMessageSize(config.maxMessageBytes)
            // Public-endpoint hardening: bound what one peer can consume.
            // A relay stream is one long-lived call, so a small per-connection
            // cap is enough; idle connections are reaped, and keepalives are
            // only honoured for connections that carry calls (a client cannot
            // keep half-open connections alive for free).
            .maxConcurrentCallsPerConnection(MAX_CONCURRENT_CALLS_PER_CONNECTION)
            .maxConnectionIdle(MAX_CONNECTION_IDLE_MINUTES.toLong(), TimeUnit.MINUTES)
            .maxConnectionAge(MAX_CONNECTION_AGE_HOURS.toLong(), TimeUnit.HOURS)
            .maxConnectionAgeGrace(MAX_CONNECTION_AGE_GRACE_SECONDS.toLong(), TimeUnit.SECONDS)
            .keepAliveTime(KEEPALIVE_TIME_MINUTES.toLong(), TimeUnit.MINUTES)
            .keepAliveTimeout(KEEPALIVE_TIMEOUT_SECONDS.toLong(), TimeUnit.SECONDS)
            .permitKeepAliveWithoutCalls(false)
            .addService(scooterService)
            .addService(phoneService)
        if (config.tlsEnabled) {
            val sslContext = GrpcSslContexts
                .forServer(config.tlsCertPath!!.toFile(), config.tlsKeyPath!!.toFile())
                .build()
            builder.sslContext(sslContext)
        }
        return builder.build()
    }

    companion object {
        /** One relay stream per device connection; the rest are short calls. */
        const val MAX_CONCURRENT_CALLS_PER_CONNECTION = 8

        /** Reap connections that never carry a call (port scanners, fuzzers). */
        const val MAX_CONNECTION_IDLE_MINUTES = 1

        /** Bound the lifetime of a connection so leaks cannot be permanent. */
        const val MAX_CONNECTION_AGE_HOURS = 24
        const val MAX_CONNECTION_AGE_GRACE_SECONDS = 60

        /** Server-side keepalive policy for clients that enable keepalive. */
        const val KEEPALIVE_TIME_MINUTES = 2
        const val KEEPALIVE_TIMEOUT_SECONDS = 20
    }
}
