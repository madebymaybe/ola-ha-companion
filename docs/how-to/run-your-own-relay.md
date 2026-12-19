# Run Your Own Relay (Advanced)

This guide is for people who want to run their own S1Scope Relay server, so their
phone can get scooter readings while away from home without using anyone
else's server.

If you do not want to run a server, use the developer's S1Scope Relay instead —
see [How to Use Remote Sync](enable-relay-sync). Server operation
details belong in the
[relay manual](https://github.com/madebymaybe/s1scope-mobile/blob/main/relay/README.md);
this page only covers what you need to run one and point the app at it.

## Before You Start

- A computer or small server that stays on and can be reached by both your
  scooter and your phone over the internet.
- JDK 17 or newer on that machine, to build the relay.

## Step-by-Step Instructions

### 1. Get and build the relay

1. Get the relay source from
   [`s1scope-mobile/relay`](https://github.com/madebymaybe/s1scope-mobile/tree/main/relay).
2. Build it with the included Gradle wrapper:
   - Windows: `gradlew.bat build installDist`
   - Mac/Linux: `./gradlew build installDist`
3. The built relay starts with:
   `build/install/ola-relay/bin/ola-relay` (`.bat` on Windows).

See the [relay manual](https://github.com/madebymaybe/s1scope-mobile/blob/main/relay/README.md)
for Docker and test commands.

### 2. Configure it

1. Copy `relay.conf.example` to `relay.conf`.
2. Check at least:
   - `listen_host` / `listen_port` — where the relay listens
     (default port `50051`, loopback only by default).
   - `data_dir` — where queued readings are stored.
3. **Before exposing it to a network:** protect the connection with TLS,
   either directly (`tls_cert` / `tls_key` in the config) or with a reverse
   proxy in front of it. Plaintext (unprotected) mode is only for trying it
   out locally. Never bind it to all network interfaces without TLS.

### 3. Start the relay

1. Run the relay from the folder containing your `relay.conf`, or pass the
   config path as the first argument.
2. Leave it running. It keeps queued readings for a limited time
   (72 hours by default) until your phone collects them.

### 4. Point the phone at it

Follow Path B in [How to Use Remote Sync](enable-relay-sync#path-b-your-own-relay-advanced):
enter your relay's host and port in **Connection settings**, match the TLS
setting, save, then send the relay keys to the scooter over your paired
home-Wi-Fi connection.

## Honest limits

- The relay passes readings between your scooter and phone and holds them
  briefly when you are offline. It has no accounts.
- Payload-level end-to-end encryption and some relay authentication checks
  are still pending security review in the current relay — read the
  **Status** section of the
  [relay manual](https://github.com/madebymaybe/s1scope-mobile/blob/main/relay/README.md)
  before relying on your own relay for anything sensitive.
- The scooter still needs Wi-Fi to send. A relay cannot reach a scooter
  that is offline.

## Related Guides

- [How to Use Remote Sync](enable-relay-sync)
- [How to Connect Your Phone to Your Scooter](connect-to-scooter)
- [Frequently Asked Questions](../faq)
