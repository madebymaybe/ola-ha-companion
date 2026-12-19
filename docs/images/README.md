# Guide screenshots

The user guides mark where screenshots belong, but **no screenshots are
captured yet** — the guides are written from the current app's screens and
labels, not from device captures. Do not publish screenshot images until
they are captured from the shipped app; until then the guides' text notes
stand in for the images (there are intentionally no broken image links).

## How to capture each screenshot

Run the current S1Scope Mobile app on a real phone, open the screen named below,
and save the screenshot with the exact file name shown, in this folder.
Then replace the guide's text note with a normal image link.

| File | Screen to capture | What it should show |
| --- | --- | --- |
| `setup-screen.png` | S1Scope Mobile setup screen | **Nearby scooters**, **Scan pairing QR**, and the pairing-code field |
| `live-telemetry.png` | Live screen | **Live telemetry** status and readings |
| `ride-history.png` | Ride history | The ride list, or "No rides recorded yet." if empty |
| `ride-details.png` | Ride details | A ride summary with its recorded readings |
| `connection-settings.png` | Connection settings | **Developer relay** card with **Connect to developer's relay**, plus relay sync status |

Suggested image links, once captured (paths relative to each guide):

- From `docs/getting-started.md`: `images/<file>.png`
- From `docs/how-to/*.md` and `docs/tutorials/*.md`: `../images/<file>.png`

## Before publishing screenshots

1. Hide or crop out any real API key or pairing code. Never publish either.
2. Check every step in the guides against the live app. Update the wording
   if a label has changed.
3. Remove the "Screenshot to capture" notes once the real image is in
   place.
