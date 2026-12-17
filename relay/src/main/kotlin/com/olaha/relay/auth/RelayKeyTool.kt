package com.olaha.relay.auth

import com.olaha.relay.util.randomBytes
import com.olaha.relay.util.toHex

/**
 * One-shot relay identity generator for an administrator's secure terminal.
 * The private key is printed only when explicitly requested by running this
 * class; it is never written to application logs or the relay database.
 *
 * Run with: java -cp 'lib/*' com.olaha.relay.auth.RelayKeyToolKt
 */
fun main() {
    val keys = RelayAuth.generateKeyPair()
    println("relay_id_hex=${randomBytes(16).toHex()}")
    println("relay_private_key_hex=${keys.privateKey.toHex()}")
    println("relay_public_key_hex=${keys.publicKey.toHex()}")
}
