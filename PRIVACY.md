# FragmentedFox privacy

FragmentedFox is a browser. This page says what the Android app sends and where. It is written from a review of the code and the default settings, not from a traffic capture. A capture on a fresh install is planned. Details are in [network contacts](./fragmentedfox-docs/network.md) and [telemetry](./fragmentedfox-docs/telemetry.md).

## What FragmentedFox does not do

- It sends no telemetry, usage statistics or technical data to Fragmented Visions or to Mozilla. The telemetry code is switched off when the app is built, and the first run no longer sends anything.
- Fragmented Visions runs no servers for this app, and there are no accounts to create.
- Sponsored shortcuts, sponsored stories, Pocket stories, ads and Firefox Suggest are removed, not just switched off.
- It does not download experiments, surveys or feature rollouts from Mozilla, and the ones Mozilla bundled in the app are removed, so Mozilla cannot switch features on in your copy.
- It does not open connections or look up domains for links you have not opened, and sites cannot read your battery level.
- It does not use Google Safe Browsing. The lists are off, so it sends nothing to Google for that, and it does not warn you about known phishing or malware sites.
- It has no background jobs that talk to Mozilla's messaging or survey systems. The notification worker, the in-app surveys and Mozilla's built-in promotional messages (such as the default browser card and notification) are removed, not just switched off.
- Videos and audio do not start by themselves. Autoplay is blocked by default and a page may only start playback within a few seconds of a tap.
- WebRTC is off, so sites cannot find your local network address through it.
- It does not send crash reports or crash telemetry to Mozilla; crash upload services are removed and crashes are only stored locally on your device (`About → Crashes`).
- Tracking parameters are removed from links you open, and other sites only learn the name of the site you came from, never the page. Trackers get no referrer at all.
- `navigator.sendBeacon` is off (`beacon.enabled = false`), so pages cannot send background beacon pings when you leave or close a tab.

## Protections that are on by default

- Enhanced Tracking Protection is on Strict, fingerprinting protection runs in every tab (not only private ones), and Bounce Tracking Protection runs in active mode (mode 1).
- Local Network Access (LNA) requests from public sites to your local network are blocked by default.
- HTTPS-only mode is on in all tabs.
- DNS lookups use encrypted DNS in the "Increased" mode: the encrypted lookup is tried first, and if it fails the app falls back to your normal DNS for that lookup. The "Max" mode never falls back and can be picked in settings.
- Screenshots of private tabs are blocked.
- Backups of the app's data are off.
- Only TLS ciphers with forward secrecy and authentication are offered, TLS 1.3 early data is off, and servers without secure renegotiation are refused.

## What it does contact

| Service | Why | When |
| --- | --- | --- |
| The websites you visit | to load them | when you open a page |
| Your search engine (DuckDuckGo by default) | to search, and to suggest results as you type | when you search. Suggestions can be turned off in settings |
| Quad9 | encrypted DNS lookups, the default resolver | when you load pages. The resolver can be changed in settings |
| Mozilla Remote Settings | tracker lists, the list of tracking link parameters to remove, certificate revocation lists, the add-on blocklist | about every 2 hours |
| addons.mozilla.org | to find, install and update add-ons | when you use add-ons |
| Mozilla account servers | to sync | only if you sign in |
| Mozilla language data | to translate a page on your device | the first time you translate between a pair of languages |
| `site.api.espn.com` | live sports scores for the Native Home widget | only if you add and enable a sports widget |
| `geocoding-api.open-meteo.com` and `api.open-meteo.com` | city search and weather forecasts for the Native Home widget | only if you add a weather widget |
| User-chosen RSS/Atom feed URLs | feed headlines for the Native Home widget | only if you add a feed widget |

Each third-party service above is covered by its operator's own privacy notice.

## What is stored on your phone

Browsing data, saved logins and saved cards stay on the phone. Nothing is uploaded unless you sign in to a Mozilla account to sync.

- **Saved cards:** the card number is encrypted with AES-256-GCM, using a random 256-bit key made the first time you save a card. The name, expiry date, card type and last 4 digits are stored unencrypted in the same database. The CVV is never stored.
- **Where the key is kept:** on all builds (including release builds), the encryption key is wrapped by the Android Keystore (`forceInsecure = false` in `Core.kt`), with atomic migration from older unencrypted key storage. Backups are off, which also keeps app-private files off cloud backups.
- **Saved logins** use the same Keystore-wrapped key storage.

On some phones Android Keystore keys can be lost after system updates or restores; if that happens, encrypted data that can no longer be decrypted is cleared rather than kept unreadable. See [changes](./fragmentedfox-docs/changes.md).

## Settings you can change

The Data collection settings screen has been removed completely because telemetry, studies, and Mozilla crash reporting are all gone. You can still inspect local crash entries under Settings → About → Crashes.

## Changes

If the app starts contacting something new, this page and the network contacts page are updated in the same change.
