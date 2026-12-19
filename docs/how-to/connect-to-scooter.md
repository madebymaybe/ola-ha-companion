# How to Connect Your Phone to Your Scooter

This guide shows you how to pair S1Scope Mobile with your scooter.

## Before You Start

- S1Scope Node is running on the head unit.
- Your phone and the scooter are on the same Wi-Fi network, or your phone is
  connected to the scooter hotspot.
- You can see the scooter head unit screen. It shows a 6-digit pairing code,
  and the API key as a fallback.

## Step-by-Step Instructions

### 1. Open S1Scope Mobile

Open **S1Scope Mobile** and stay on the setup screen. Scooter search only runs
while this screen is open.

> 📷 **Screenshot to capture:** the setup screen with **Nearby scooters**
> listed. See [../images/README.md](../images/README).

### 2. Find your scooter

Do one of the following:

- Tap your scooter under **Nearby scooters**.
  - If only one is found, it is already selected.
- Or tap **Scan pairing QR** and scan the QR code on the head unit.

### 3. Pair with the code

1. Enter the 6-digit pairing code shown on the head unit.
2. Tap **Pair & connect**.

The app saves the API key it receives, so next time it can connect without
the code. A pairing code works only once.

### 4. Check the live screen

The live screen opens by itself. Readings update about every 2 seconds
while it stays open.

### 5. If discovery found nothing: manual entry

1. On the setup screen, open **Advanced: manual entry**.
2. Enter the **Scooter host** shown on the head unit (for example
   `192.168.1.42`) and the **Port** (`8765` unless the head unit shows
   another).
3. Choose **API key** and paste the key from the head unit, or choose
   **Pairing code** and enter the 6 digits.
4. Tap **Check reachability** to test the address first.
5. Tap **Connect** (or **Pair & connect** if you used a code).

## Troubleshooting

**Problem**: No scooter appears under Nearby scooters

- Make sure your phone is on the same Wi-Fi network as the scooter.
- Make sure S1Scope Node is running.
- Stay on the setup screen — searching pauses when you leave it. Re-open
  the screen to search again.
- Use **Advanced: manual entry** with the host and port from the head unit.

**Problem**: The pairing code is rejected

- Enter all 6 digits, with no spaces.
- Use a fresh code from the head unit. A code works only once.
- Or switch to the **API key** choice under manual entry. The head unit
  shows the API key as a fallback.

**Problem**: "Check reachability" fails in manual entry

- Check the host and port against the head unit screen. One wrong digit is
  enough to fail.
- Re-join the same Wi-Fi network as the scooter.

**Problem**: Readings do not change

- Keep the live screen open. Updates pause when you leave the screen.
- Go back to the live screen and wait a few seconds.

## Related Guides

- [Getting Started with S1Scope Mobile](../getting-started)
- [How to Use Remote Sync](enable-relay-sync)
- [How to View Your Ride History](view-ride-history)
- [Frequently Asked Questions](../faq)
