# Security policy

S1Scope is a community beta. The scooter's LAN API uses plain HTTP on port
`8765` on a trusted local network; never expose it to the internet or forward
the port from your router. The developer relay uses TLS and authenticated
device streams, but payload-level end-to-end encryption is not implemented yet.
See the [user guide](https://madebymaybe.github.io/ola-ha-companion/) and
[FAQ](https://madebymaybe.github.io/ola-ha-companion/faq#privacy-and-safety)
for the current limits.

Do not post API keys, pairing codes, relay private keys, backup files, logs,
or screenshots containing real account/device data in public issues.

## Reporting a vulnerability

Please report security problems privately through GitHub's private vulnerability
reporting:

https://github.com/madebymaybe/ola-ha-companion/security/advisories/new

Do not open a public issue with exploit details or sensitive data. For
non-security bugs, use the [issue tracker](https://github.com/madebymaybe/ola-ha-companion/issues).
