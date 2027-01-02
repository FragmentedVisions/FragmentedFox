# FragmentedFox Changelog

Official, phone-tested **Stable** releases of FragmentedFox for Android (built from `Stable-Main`). Each public GitHub release includes its section from this file.

- **Testing builds (`NonStable--test`):** see [fragmentedfox-docs/nonstable-changelog.md](./fragmentedfox-docs/nonstable-changelog.md).
- **Technical build log (commits, workflow runs, branches):** see [fragmentedfox-docs/status.md](./fragmentedfox-docs/status.md).
- **Full list of changes from Firefox:** see [fragmentedfox-docs/changes.md](./fragmentedfox-docs/changes.md).

## v153.8.0-build65 (2026-12-28)

Stable release promoted from `NonStable--test` (`656b60bdf1`, run `52351711943`). Supersedes `v153.8.0-build56` with everything tested between build 56 and build 65.

### Highlights

- **Redesigned Settings & sub-settings:** Replaced the long flat Settings list with grouped rounded cards, icons, chevrons, concise summaries, and a quick-jump chip bar across Settings and 17 sub-settings screens (with dark mode text contrast fixed in Customize and Accessibility).
- **Spanish (`es`) language support:** Added Spanish translations across the app, including FragmentedFox's own strings.
- **Stronger Private Browsing & defaults:** Locked down screen-capture protection, assist content, Tab Search, icon caches, clipboard, notifications, Firefox Account web channels, and Custom Tab isolation; turned off leftover Safe Browsing list downloads and Mozilla system add-on update pings; enabled WebAuthn/passkeys; and defaulted DoH to Quad9.
- **Reliability & engine stability:** Fixed Extensions infinite loading on first run, upgraded video/PiP/media controls, fixed data wipes and session/cache handling, and cleaned up engine bridge leaks and crashes.
- **Lighter APK & dead-code cleanup:** Removed unused engine bridges, Glean debug tools, dead `SetupChecklist`/toolbar code, unused AndroidX libraries, and extra packaging metadata.

### Privacy & Security

- **Stopped unused background connections:** Turned off Safe Browsing malware/phishing/harmful-addon list downloads (tracker, cryptomining, and fingerprinting protection remain enabled), daily system add-on update pings to `aus5.mozilla.org` (regular extension installs/updates still work), and `window.dump()` in release builds.
- **Stricter Private Browsing & lock screen isolation:** Blocked private and locked tab URLs from Android assist content, Tab Search bypasses, shortcuts, PWA onboarding, icon caches, and home-screen actions; kept `FLAG_SECURE` active across nested private screens, banners, and PIN lock setup; marked private copies as sensitive on Android 13+; and stopped normal private tabs from responding to Firefox Account web-channel requests.
- **Cleaner browsing data wipes & removed tracker log DB:** Removed an unused database that logged blocked tracker hostnames (with startup cleanup for existing installs). Fixed data wipes to clear HSTS state, wait for engine/permission wipes, clean tab groups/icons/history/recently closed tabs more thoroughly, and delete tabs first on Delete on Quit.
- **Safer HTTPS, DoH, certificates & notifications:** Turned off plaintext HTTP probes in HTTPS-Only mode, fixed HTTPS-Only mode switching, defaulted DoH to Quad9 while preserving custom choices, used ASCII hostname + origin attributes for certificate-override checks, stopped saving permanent bad-certificate exceptions in private mode, and secured internal notification intents with per-process tokens and lock-screen redaction.
- **Hardened links, autofill, media, HTML & Custom Tabs:** Enabled WebAuthn/passkeys; protected Addresses against screenshots and gated Credit Cards behind device lock; restricted camera/mic recording broadcasts to the app and fixed Custom Tab recording indicators; fixed domain-highlighting checks for userinfo/non-HTTP(S) URLs; stopped broadcasting or saving Find-in-Page queries; isolated Custom Tab popups and malformed external intents; fixed incoming link/intent/PWA validation; and hardened Reader View HTML sanitization and escaping.

### Improvements & Fixes

- **Extensions & Translations:** Fixed Extensions spinning forever after first-run setup. Fixed Custom Tab translations, failed language download retries, deleting the sole English model, premature AI-control registration, blank/crashing translation banners, back-button/Data Saver dialog bugs, stale download sizes, and double-tap navigation.
- **Settings, Home & dark mode:** Unified the Settings screen (EN/ES), 17 sub-settings screens, and Home cards/collections/shortcut circles/Privacy Report pill with matching rounded borders and spacing; fixed dark-text-on-dark-card contrast for "Select App Icon" and "Font size"; opened Add Shortcut directly; fixed default top sites without MLS; stopped Home background jobs on exit; and defaulted first launch to dark theme.
- **Media, PiP, Sync & Toolbar:** Fixed PiP targeting in Custom Tabs/PWAs, orientation-lock clearing on play/pause, headphone-unplug pausing the wrong tab, and media/audio-focus leaks. Fixed Account Settings coroutine scope loss, unknown entry-point parcel crash, misleading "just synced" status, and synced-tab job cleanup. Fixed last-tab close navigation, redundant toolbar updates, stale URLs during redirects, duplicate tab-collection observers, Tab Strip syncing, swipe races, and Custom Tab session cleanup.
- **Tabs, Recently Closed, Autofill & engine bridge:** Fixed Collections recycling/leaks, tab-group editing/orphans, tab search (including inactive-only tabs), reorder gestures, Recently Closed private/normal mode handling and write serialization, Tab History nullable dialog cast, credit card/address editor bugs, PWA manifest/cursor cleanup, and DoH cancel/normalization. Made `GeckoResult` waits cancellable, closed rejected popup extension sessions, fixed extension/autofill/fetch/certificate/scroll-listener leaks and races, guarded null PDF-save window states, and guarded null file-picker cursors.

### Removed & Cleaned Up

- Removed unused `webpush` and `pageextraction` bridges (and tests), leftover `about:glean` tools, `TelemetryMiddleware`, `RecordedNimbusContext`/background experiment fetching, `SplashScreenManager`, `MarketingNotificationHelper`, unused `ProfilerService`, `AddShortcutBottomSheet`, and dead `Media`/`Sync`/`Toolbar`/`Custom Tabs`/`Intents`/`Tabs Tray`/`Tracking Protection`/`Home`/`Top Sites`/`Autofill`/`PWAs`/`Trust Panel`/`HTML Base64` helpers.
- Removed the dead `SetupChecklist` feature and unused `enableHomepageSearchBar` / `BrowserSimpleToolbar` code path (16 files, over 3,300 lines).
- Removed unused AndroidX dependencies (`exifinterface`, `lifecycle-service`, `viewpager2`, unused Compose adaptive/window-size-class libraries), redundant `concept-tabstray`, an unused drawable, and extra JAR metadata files from the APK.

## v153.8.0-build56 (2026-12-25)

Stable release based on Firefox ESR 153.8.0.

### Highlights

- Fixed security and correctness issues across TLS/HTTPS-Only, search/Awesomebar, and logins/autofill.
- Improved inline video playback and media notification reliability on mobile.
- Removed Mozilla crash report uploaders, wallpapers, and dead push/MLS modules.

### Privacy & Security

- **TLS & HTTPS-Only fixes:** Fixed bugs in the TLS certificate picker, certificate distinguished name parsing, and HTTPS-Only settings.
- **Search & Awesomebar privacy:** Fixed privacy, concurrency, and crash issues in search and the address bar.
- **Logins, passwords & autofill security:** Fixed security and correctness bugs across saved logins, password manager, credit cards, addresses, and autofill.

### Improvements & Fixes

- **Better video playback on mobile:** Fixed the play button overlay staying on screen while videos were already playing, stopped the screen from turning off during inline video playback, and fixed a media notification playback race.
- **Add-ons, bookmarks & history:** Fixed bugs, memory leaks, and removed dead menu code across extensions, bookmarks, and history.

### Removed & Cleaned Up

- Removed Mozilla crash report uploaders and UI, cleaned up leftover Mozilla artwork and links, removed the wallpapers feature, and removed dead push and MLS modules.

## v153.8.0-build53 (2026-12-12)

Stable release based on Firefox ESR 153.8.0.

### Highlights

- Enabled high-value Fission site isolation, Certificate Transparency enforcement, and active Bounce Tracking Protection.
- Disabled `navigator.sendBeacon` and restored `fdlibm` math behavior to reduce fingerprinting.
- Improved PWA, cache, cookie banner, session restore, and download reliability.

### Privacy & Security

- **Site isolation & stricter defaults:** Enabled high-value Fission site isolation (`ISOLATE_HIGH_VALUE`), turned on Certificate Transparency enforcement, enabled active Bounce Tracking Protection, disabled `navigator.sendBeacon`, and restored `fdlibm` math behavior to reduce fingerprinting differences.
- **Site permissions & prompts:** Fixed bugs across site permissions, permission prompts, file pickers, and quick settings.

### Improvements & Fixes

- **PWAs & caches:** Fixed PWA lifecycle, manifest, and shortcut handling, and fixed disk, memory, thumbnail, and share cache bugs.
- **Cookie banners & sessions:** Fixed cookie banner storage and panel issues, session restore and auto-save behavior, and window handling bugs.
- **Downloads:** Fixed multiple reliability issues in downloads.

### Removed & Cleaned Up

- Removed 17 unused Nimbus feature flags (11 in the engine and 6 in the app), dead tabs-tray and custom-tab toolbar code, and legacy Fennec bookmark shortcut handling.

## v153.8.0-build49 (2026-12-09)

First stable release on Firefox ESR 153.8.0.

### Highlights

- Upgraded from ESR 153.6 to ESR 153.8.0 (fixing a page hang triggered after switching tabs from Google Store links).
- Removed sponsored/online suggestion services (Contile, Ads Client, Merino, Firefox Suggest) and compiled out the native crash reporter.
- Tuned engine and app memory usage, including capping decoded image memory at 1/8 of RAM.

### Privacy & Security

- **Upgraded to ESR 153.8.0:** Moved up from ESR 153.6 (and skipped ESR 153.7), picking up upstream security fixes and resolving a page hang triggered after switching tabs from Google Store links.
- **No sponsored or online suggestions:** Removed Contile, Ads Client, Merino, Firefox Suggest, and the cards and crates built on them.
- **No native crash reporter:** Compiled out the native crash reporter to make the browser lighter and avoid sending crash data.

### Improvements & Fixes

- **Memory tuning:** Tuned engine and app memory usage by removing a duplicate memory-pressure listener, capping decoded image memory to 1/8 of RAM, and fixing app memory leaks.
- **Crash & UI fixes:** Fixed crashes involving custom search engines and manifest entries for deleted classes, fixed a PWA delegate bug, and fixed pull-to-refresh in settings search.

### Removed & Cleaned Up

- Left WebDriver out of the engine build, renamed leftover Firefox Suggest labels, and removed "Sent from Firefox", Japan guide cards, Nimbus debug screens, and unused Mozilla CI and developer files.
