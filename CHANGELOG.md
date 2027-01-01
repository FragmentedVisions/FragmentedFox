# FragmentedFox Changelog

User-facing release notes for FragmentedFox for Android. Each release on GitHub includes its section from this file so you can see what changed before installing an update.

For the technical build log (workflow runs, commit hashes, and branches), see [fragmentedfox-docs/status.md](./fragmentedfox-docs/status.md). For the full list of how FragmentedFox differs from Firefox, see [fragmentedfox-docs/changes.md](./fragmentedfox-docs/changes.md).

## Unreleased

Changes currently on `NonStable--test` that have not been built into an APK yet.

### Privacy & Security

- **Private Browsing clipboard & share sheet protection:** Marked images copied from private tabs as sensitive on Android 13+, stopped share previews from fetching private tab favicons over non-private connections, skipped writing QR share PNGs to cache in private mode, and validated QR code share URIs against this app's FileProvider before opening.
- **Safer context menu link checks:** Checked the actual resolved URL scheme (`getUrl()`) instead of link text when deciding whether to allow sharing or copying a link.
- **Private Browsing favicon, collection & email mask isolation:** Stopped private tab favicons and visited URLs from being written to or read from shared memory/disk icon caches (and stopped failure-cache probing across modes), forwarded private-mode flags in Tab Strip, Tab thumbnails, Tab search, and ThumbnailCard fallbacks, blocked "Save to collection" for private tabs, and suppressed Firefox Relay email mask prompts/hostnames in private tabs.
- **Accurate domain matching for site icons:** Fixed a suffix check that matched unrelated `*wikipedia.org` domains when injecting tippy-top site icons.
- **Respected Remote Settings & Relay toggles:** Stopped scheduling periodic Remote Settings background syncs when remote search configuration is disabled, skipped starting Relay integration when email masks are off, and synced Relay engine mode with the email mask suggestions setting.
- **Color-coded URL shield & multi-layer blocking:** Changed the address bar shield to green for secure HTTPS connections passing security checks, orange for a single issue (such as HTTP-only without HTTPS, mixed content, heavy tracking blocks, or paused tracking protection, while still allowing access), and red when a site fails multiple security inspection layers at once or encounters broken TLS/certificate/HSTS/threat failures (access blocked with no override, site data wiped automatically, and warning popup shown). Now displays the exact failed checks in the popup, block page, and Trust Panel, checks active mixed scripts, certificate expiration/key strength, and URL spoofing/punycode patterns, keeps local network/router pages capped at orange, maintains a session blocklist with domain-wide permissions and history cleanup on Red blocks, and removes dead certificate-override JS helpers.
- **HTTPS-Only orange shield & error page hardening:** Fixed `ERROR_HTTPS_ONLY` displaying a white globe instead of an orange shield by tracking HTTPS-Only warning sessions across navigation and clearing them on secure loads; tightened local-network IPv4 host detection with strict octet parsing; hardened `ErrorPages` query parsing and image-name validation; removed dead certificate-accept JS/HTML elements; and restyled error pages with FragmentedFox's dark/red palette.
- **Download security, private isolation & file handling:** Enforced `RECEIVE_DOWNLOAD_BROADCAST` permission on download broadcasts and receivers; marked private download notifications and group summaries as `VISIBILITY_SECRET` and excluded private downloads from the Downloads list, MediaScanner, and legacy system Downloads database; segregated temporary private downloads into a separate cache folder with sanitized MIME types and chunked cancellable copies; hardened filename sanitization against ASCII control characters, bidi overrides, backslashes, and traversal names; and enforced canonical directory containment on legacy file renames.
- **Release-build keystore encryption & private session/thumbnail isolation:** Enabled Android Keystore encryption (`forceInsecure = false`) for `SecureAbove22Preferences` in release builds alongside thread-safety, error-handling, atomic-migration, key-regeneration, and bounds-check hardening in `Keystore` and `SecureAbove22Preferences`; stopped persisting private tab IDs as `selectedTabId` or reacting to private tab selection in session auto-save; and moved private thumbnails to a bounded 8 MB in-memory `LruCache` while deleting any leftover `private_thumbnails` directory on disk.
- **Networking, fetch clients, intents & `FLAG_SECURE` hardening:** Hardened Digital Asset Links validation, fetch client handling, exported intent guards, and `FLAG_SECURE` protection across core activities.
- **File picker, web prompts & site permissions hardening:** Hardened `FilePicker` URI/MIME validation and camera temporary upload cleanup, strengthened authentication/login/autofill/picker prompt dialogs and site permission storage checks, and isolated WebExtension popups and new-tab overrides to match private browsing mode.
- **Add-ons, Reader View & private PWA shortcut isolation:** Keyed add-on update approvals by add-on ID, version, and permissions hash; unchecked technical telemetry by default in the permissions dialog; URL-encoded add-on identifiers and validated `http:`/`https:` schemes in Reader View; hid "Add to home screen" and skipped saving PWA manifests in private browsing; and replaced raw URLs with SHA-256 hashes in `PwaOnboardingObserver`.
- **WebSockets & Local Network Access (LNA) hardening:** Enabled Local Network Access feature, blocking, and tracker blocking by default in release builds; enforced LNA checks on WebSocket upgrades (`network.lna.websocket.enabled`); blocked insecure public `http://` contexts from probing local/LAN targets (`network.lna.block_insecure_contexts`); capped single WebSocket messages at 64 MB on mobile (down from 2 GB) to prevent tab OOM crashes; and exposed the three LNA toggles in Secret Settings.

### Fixes & Improvements

- **Onboarding & first-run reliability:** Fixed a fallthrough crash path when no onboarding pages are shown, guarded pager page lookups against out-of-bounds access, matched Terms of Service scroll-lock by page type instead of hard-coded index, and made the active pager indicator dot visible.
- **QR scanner & pairing stability:** Fixed coroutine/camera/lock leaks and null-view crashes in the QR scanner, prevented duplicate scanner fragments on activity recreation, handled empty pairing URLs and missing vibrator services safely, and closed camera resources cleanly on configuration changes.
- **Share sheet, context menus & PDF save stability:** Fixed a Fragment reference leak and duplicate click listener in the share sheet, guarded fragment transactions against saved-state crashes, switched `RecentAppsDatabase` and `RecentAppsStorage` to application context, caught stream/FileProvider errors when saving QR codes, kept recent-app tracking updates from being cancelled mid-navigation, and stopped PDF-save error handling from failing on non-`Exception` throwables.
- **Bookmark & password importer reliability:** Used application context and safe dismissal in import dialogs, moved CSV password and HTML bookmark parsing onto an IO dispatcher, waited sequentially before importing passwords while ignoring stale cancel actions, prevented duplicate file picker launches across recreation, and caught missing file-picker activity errors.
- **Debug drawer & Secret Settings fixes:** Stopped re-registering duplicate preference listeners and recreating debug stores on recomposition, guarded tab/tab-group quantity validation against integer overflow, guarded blank origins and storage errors when adding fake logins, attached the debug drawer toggle listener synchronously, reset the debug drawer and root-cert engine setting when resetting defaults, and removed redundant XML re-inflation on reload.
- **Trust Panel site info & Secure connection fix:** Fixed a regression where opening the Trust Panel initialized it with an empty default state, hiding the site favicon/title/URL, site permissions, and certificate issuer, and making tapping "Secure connection" do nothing.
- **Main Browser Menu fixes & private-mode contrast:** Stopped an infinite `WebExtensionsMenuBinding` recomposition loop, kept private mode state reactive (including Custom Tabs), guarded menu dismissal and hardware menu-key navigation, fixed Reader View bookmark/shortcut/Open-in-App URLs, fixed the max-shortcuts dialog button alignment, fixed Custom Tab history back-stack popping, removed a stray `disabled` TalkBack flag on menu toggles, moved QR downloads off the main thread with orphan MediaStore cleanup and an explicit surface background, and restored visible pill/badge contrast in Private mode.
- **Favicon & domain autocomplete stability:** Fixed a `ShareTabsAdapter` compile mismatch, hardened HTTP icon downloading (stream closing, `Content-Length` parsing, bounded reads), prevented ICO integer overflows and recycled-bitmap crashes, fixed `RecyclerView` favicon reuse races and Compose icon-loader leaks, fixed `IconResourceComparator` sorting crashes, closed tippy-top asset streams, added `SupervisorJob` to icon scopes, fixed `www.` regex/empty-query/Unicode slicing/case-insensitive matching in domain autocomplete, and fixed `DomainMatcher` crashes and subdomain stripping (`www.`, `mobile.`, `m.`).
- **Remote Settings, Location & Relay reliability:** Ran `RemoteSettingsSyncWorker` on IO with proper cancellation/logging, preserved app context when switching Remote Settings servers, fixed duplicate radio group listeners and detached-fragment crashes, avoided redundant startup region writes/dispatches, and fixed Firefox Relay thread-safety races, double-tap mask creation, stuck prompts when disabled, Custom Tab URL mismatches, and detached-fragment crashes.
- **Crash recovery, profiler, StrictMode & AI Controls:** Kept `StartupCrashActivity` isolated from initializing browser components and cleared it properly on restart, made `ExceptionHandler` thread-safe and resilient to callback failures, fixed stale crashed-tab IDs/tab counts and layout updates in `CrashContentIntegration`, caught uncaught errors in `ProfilerProvider`, disabled the provider on service destroy, fixed the conflated profiler toast and missing dark theme in the stop dialog, eliminated release-mode StrictMode callback overhead and debug executor leaks, skipped inactive profiler work on startup, guarded history metadata indexing, deferred `TranslationsAIControllableFeatureRegistrar` lazily, and kept `VoiceSearchAIControlFeature` synced with Search settings.
- **Downloads service, rename & dialog reliability:** Reused a shared `serviceIoScope` and dedicated `cleanupScope` in `AbstractFetchDownloadService`, prevented stale notification/progress updates and foreground-service hangs, parsed HTTP 206 `Content-Range` total lengths and clamped download progress to `0..1`, moved rename disk checks onto `Dispatchers.IO`, warned when removing an existing file extension, fixed `DownloadCancelDialogFragment` and `DownloadAppDialog` callback bugs, fixed rapid back-to-back delete races, fixed `OpenAlreadyDownloadedFileUseCase` filename lookup, guarded SAF permission resets with `LaunchedEffect`, guarded negative filter scroll indices, and wired `DeleteDownloadFileDialog` dismissal to `onCancel`.
- **Session storage & thumbnail lifecycle stability:** Skipped unknown JSON keys in `BrowserStateReader`, closed `JsonReader` and always called `failWrite` on unsuccessful `AtomicFile.stream` writes, coalesced concurrent and immediate saves in `AutoSave` on a `SupervisorJob` IO scope, moved `FileEngineSessionStateStorage` onto `Dispatchers.IO`, fixed tab-ID races and scope leaks in `BrowserThumbnails`, `HomepageThumbnails`, `ThumbnailLoader`, and `HomepageThumbnailIntegration`, replaced unsafe `Bitmap.recycle()` in Compose `ThumbnailImage` with cancellable `LaunchedEffect` loading and recycled-bitmap guards, and guarded zero/non-positive dimensions in `TabPreview` and `AndroidImageDecoder`.
- **FragmentedFox branding & theme consistency:** Replaced remaining hardcoded purple/blue colors in the Protection Panel banner, ETP learn-more layout and artwork, progress bar gradient, `TabGroupColors`, `AcornColors`, `SharedTabItemUi`, `RecentTabs`, and XML color tokens with theme tokens and the FragmentedFox red/lavender palette; added `DialogStyleNormal` to light mode and `spinner_selected_item` to night mode; updated `make-android-colors.py`; and renamed Sync Debug quit strings from Firefox to FragmentedFox.
- **Add-ons, WebExtensions & Reader View fixes:** Fixed WebExtension popup lifecycle/async initialization, uninstall/icon cache invalidation, `AddonDialogFragment` icon rendering, `AddonFilePicker` temp-file deletion (using the copied file URI), `AddonInstallationDialogFragment` missing `URLSpan`/button-color guards, `AddonPermissionsDetailsFragment` stale `Addon` state and all-sites check, `AddonPermissionsScreen` duplicate `LazyColumn` keys, `AddonsManagerAdapter` recycled icon filters and rating visibility, `DefaultExtensionsPrompt` seen-flag timing, `ReaderViewFeature` weak-ref leak/state reset/safe JSON parsing, `ReaderViewConfig` enum parsing, `readerview-background.js` 60s cleanup TTL, `readerview-content.js` port null-check, and `DefaultReaderModeController` live private-mode theming; updated Reader View dark theme, link/domain WCAG-AA contrast, hidden-class CSS rules, and add-on/Reader View branding colors.
- **Launcher shortcuts, App Icon Picker, navigation, DataStore & snackbar fixes:** Updated `android:targetPackage` across all 5 `shortcuts.xml` files from Mozilla package names to FragmentedFox application IDs; guarded `WebAppShortcutManager` hardware/nullable bitmap copies and `CreateShortcutFragment` view bindings; fixed double-inverted old/new icon arguments in `AppIconMiddleware`, `AppIconSelectionFragment`, and `AppIconMiddlewareTest`; hardened `changeAppLauncherIcon` to short-circuit same-alias updates, catch package-manager errors, disable stale aliases, filter immutable shortcuts, preserve `intents`, and guard blank labels; hardened `NavController.nav`/`navigateSafe`/`openToBrowser`, `Fragment.nav`, and `AppIconPreference`; added `ReplaceFileCorruptionHandler` and `IOException` read/write guards across DataStore repositories and memoized `TranslationsEnabledSettings` in `MenuDialogFragment`; and fixed `SnackbarBinding`, `FenixSnackbarDelegate`, `StandardSnackbarErrorBinding`, and `SnackbarState` focus checks, replacement races, detached-view crashes, dismissal clearing, and `subMessageTextOverflow`/custom-duration forwarding.
- **Protections Dashboard tracker stats reset fix:** Changed Red Shield's per-site data wipe to clear `AUTH_SESSIONS` and `ALL_SITE_DATA` instead of `Engine.BrowsingData.all()`, preventing Gecko's `CLEAR_ALL` cleaner from wiping the entire `protections.sqlite` tracker database and resetting the weekly count and start date whenever a site is blocked.
- **Site Permissions navigation & settings launch guards:** Switched `SiteSettingsFragment` and `SitePermissionsDetailsExceptionsFragment` to the safe `nav(...)` helper to prevent double-tap navigation crashes, and guarded `SitePermissionsManagePhoneFeatureFragment.openSettings()` against `ActivityNotFoundException`.
- **Custom Native Browser Home Screen:** Replaced the default Firefox Home clutter (Top Sites/Shortcuts, Jump back in, Synced tabs, Recent bookmarks, Recently visited, and Collections) with a phone-style personal home dashboard featuring a 4-column Pinned Apps grid (with favicon tiles, long-press move/edit/remove, tab reuse, and one-tap pinning from the 3-dot browser menu or Bookmarks) plus opt-in live native widgets for Sports Teams (live scores, status, record, and next game via ESPN public API), Weather (manual city search, F/C toggle, current conditions, and 3-day forecast via Open-Meteo), and RSS/Atom feeds (with automatic feed discovery). Widgets fetch anonymously without cookies only while the Home Screen is open.
- **Native Home Dashboard upgrades:** Fixed vertical row overlap inside widget cards, added lifecycle-aware 60-second auto-refresh for live sports games while Home is open, added an "Updated" timestamp with an auto-refresh indicator and refresh spinner in the Widgets header, highlighted the leading/winning team score, added custom tile tint colors for Pinned Apps, and added two local-only widgets (Quick Note and Countdown) with inline edit dialogs and custom accent colors.

### Removed & Cleaned Up

- Removed outdated Mozilla/Firefox/Terms-of-Use onboarding strings from 84 locales (keeping the updated English and Spanish strings), along with dead `FenixOnboarding.config`, Nimbus `onboarding` definitions, `onboardingCompletedTimestamp`, `showAddSearchWidgetPromptIfSupported`, and unused impression hooks.
- Removed the empty Toolbar CFR header in the debug drawer, dead `DefaultLifecycleObserver` wiring in `QrScanFenixFeature`, and dead Secret Settings toggles (`pref_key_nimbus_use_preview`, `pref_key_terms_accepted`, and `pref_key_custom_glean_server_url`).
- Removed the unused `components/browser/menu2` module, `MenuTelemetryMiddleware`, `BrowserMenuFacts`, unused `browser-menu`/`browser-menu2` Gradle dependencies, dead `Mozac.Browser.Menu2` style, unreachable Home extensions submenu branch, and unused `sumoTopic`/`SHARE` menu constants.
- Removed dead `lazyDomainsAutocompleteProvider`, unused `LocationService.dummy()`/`hasRegionCached()`, unused `RelayFeature.fetchEmailMasks()`, 74 dead locale `strings.xml` files and unused Compose/serialization dependencies from `firefox-relay`, unused dependencies from `support/remotesettings`, dead `ProfilerProvider.saveProfileUrl`, and the leftover `messaging` and `termsofuse` stub packages.
- Removed 3 unused legacy error-page assets (`error_page_js.html`, `errorPageScripts.js`, `error_style.css`), dead `ACTION_OPEN` / `COMPAT_DEFAULT_FOREGROUND_ID` in `AbstractFetchDownloadService`, unused `DownloadTelemetryMiddleware` (and its test), unused `feature/downloads` `FileProvider.kt`, unused `ContentSize` value class, dead `SecurePrefsReliabilityExperiment` (and its test), unused `bottomBarBackground` attrs/items and 4 bottom-bar drawables, unused `Header20TextStyle` / `WallpaperOnboardingDialogStyle` / `primary_text_light_theme`, and dead remote-Nimbus prefs (`nimbusExperimentsFetched`, `nimbusUsePreview`, `nimbusLastFetchTime`, `preferences_nimbus_use_preview_collection`, and unused `serverSettings`/`onFetchCallback` wiring in `NimbusSetup.kt`).
- Removed unused `ReaderViewControlsBar` styleable attributes, dead `changeAppLauncherIcon` Nimbus 7-argument overload and helpers, redundant `WebExtensionPromptFeature` state/duplicate helper, and 10 unused `<action>` entries plus 3 unused `<argument>` entries (`installAddonId`, `currentRoot`, `requiresSnackbarPaddingForToolbar`) from `nav_graph.xml`.
- Removed 11 dead old-Home Compose view files (`Bookmarks.kt`, `BookmarksMenuItem.kt`, `Collection.kt`, `CollectionItem.kt`, `Collections.kt`, `RecentSyncedTab.kt`, `RecentTabMenuItem.kt`, `RecentTabs.kt`, `RecentVisitMenuItem.kt`, `RecentlyVisited.kt`, `HomepageCard.kt`) and 5 unused feature wrappers/initializers from `HomeFragment` (`recentTabsListFeature`, `recentSyncedTabFeature`, `bookmarksFeature`, `historyMetadataFeature`, `topSitesBinding`, and `subscribeToTabCollections`).

## v153.8.0-build65 (2026-12-28)

Stable release promoted from `NonStable--test` (`656b60bdf1`, run `52351711943`, bundling builds 64 and 65). Supersedes `v153.8.0-build56` and also includes all changes from pre-release builds 57, 61, and 62 below (Spanish language support, Extensions first-run fix, Private Browsing/App Links/Tabs/Tracking Protection/WebAuthn/Delete Data/Home/Autofill/PWA/HTTPS/DoH/HTML/Media/Sync/Toolbar/Custom Tabs fixes, and the redesigned Settings screen).

### Privacy & Security

- **Stopped unused background list updates and pings:** Turned off Safe Browsing malware, phishing, and harmful-addon list downloads that were still running despite Safe Browsing being disabled (tracker, cryptomining, and fingerprinting protection lists stay enabled). Also turned off daily Mozilla system add-on update pings to `aus5.mozilla.org` (regular extension installs and updates from `addons.mozilla.org` still work normally).
- **Disabled `window.dump()` in release builds:** Turned off the non-standard `browser.dom.window.dump.enabled` API exposed to engine code.
- **Accurate Private Browsing certificate warnings:** Fixed the engine's certificate-override check to use the ASCII hostname and the tab's origin attributes so security-exception status matches Private Browsing and IDN domains accurately.
- **Private tab history & Recently Closed privacy fixes:** Stopped private tab history favicons from being cached to disk or fetched over non-private connections. Fixed multi-select "Open in private tab" and "Open in new tab" in Recently Closed so they open tabs in the mode you actually picked instead of the current mode, and stopped private tab closes from waking the recently closed database.

### Fixes & Improvements

- **Engine bridge leak, race, and crash fixes:** Made coroutine waits on `GeckoResult` properly cancellable, closed unused popup extension sessions when rejected, replaced unsafe non-null assertions in extension management callbacks with proper error handling, prevented hanging autofill fetches on storage errors, cancelled timed-out engine fetch requests, guarded duplicate certificate prompt completions, prevented scroll listener races and leaks on tab switches, and avoided redundant setting listener re-registrations.
- **GeckoView stability fixes:** Fixed an observer leak when opening a new session is denied or fails, guarded null window state when saving a page to PDF, handled missing or failed PDF-save responses cleanly instead of hanging, and guarded null Android content cursors in file pickers.
- **Startup, dark theme & WiFi monitor fixes:** Fixed first launch defaulting to system/light theme instead of dark theme, stopped unnecessary startup and background-pause work when telemetry and remote experiments are off, fixed WiFi monitoring thread-safety races and cross-feature listener wipeouts, clamped history view-time calculations against integer overflow, cancelled overlapping back long-press jobs, and guarded null launch intents during crash restarts.
- **Recently Closed & Tab History reliability:** Serialized recently closed storage writes to prevent race conditions, handled corrupted database recovery safely, fixed list update ordering in Recently Closed, and guarded a nullable dialog cast in Tab History.
- **Sub-settings redesign:** Extended the grouped rounded-card layout, inset dividers, header styling, and navigation chevrons from the main Settings screen across 17 sub-settings screens (Customize, Tabs, Site settings, Tracking Protection, Search, Homepage, Accessibility, Private browsing, Downloads, Delete on quit, Open links in apps, Logins, and Account).
- **Dark mode text contrast in Customize & Accessibility:** Fixed "Select App Icon" and the "Font size" slider title rendering in dark text on dark cards.
- **Home screen polish:** Unified Home cards, collections, shortcut circles, and the Privacy Report pill with flatter borders and matching rounded corners, tightened spacing between sections, improved section header hierarchy, added ripple feedback on shortcut taps, placed the Private Browsing notice in a cleaner card without the Mozilla help link, added spacing between recent tab titles and URLs, and opened the Add Shortcut dialog directly without an extra bottom sheet.
- **Translations fixes:** Fixed translations in Custom Tabs, retrying failed language model downloads (instead of triggering a delete), deleting English when it is the only downloaded model, premature AI-control registration before engine support is known, blank/crashing translation banners on re-show or fullscreen exit, back-button dismissal on translation dialogs, dialog dismissal and Data Saver checkbox state bugs, stale download sizes when switching languages, and safe fragment navigation against double-taps.

### Removed & Cleaned Up

- Removed unused `webpush` and `pageextraction` bridge code and their tests from `engine-gecko` and `concept-engine`.
- Removed leftover Mozilla Glean debug tools (`about:glean`), debug drawer telemetry middleware, unused `TelemetryMiddleware`, `RecordedNimbusContext` / background experiment fetching, unused `SplashScreenManager` startup wrapper, `MarketingNotificationHelper`, unused `Surface` enum, unused `ProfilerService` job, dead `BrowserDirection.FromRecentlyClosed`, and the single-option `AddShortcutBottomSheet`.
- Removed the dead `SetupChecklist` feature and unused `enableHomepageSearchBar` / `BrowserSimpleToolbar` code path (16 files, over 3,300 lines).
- Removed unused AndroidX dependencies (`exifinterface`, `lifecycle-service`, `viewpager2`, unused Compose adaptive/window-size-class libraries), redundant `concept-tabstray` declaration, an unreferenced drawable, and extra JAR metadata files (`DebugProbesKt.bin`, `META-INF/AL2.0`, `META-INF/LGPL2.1`) from APK packaging.

## v153.8.0-build62 (NonStable--test pre-release, 2026-12-27)

Test build published to the rolling `nonstable-latest` pre-release from `NonStable--test` (`7d873b9b75`).

### Privacy & Security

- **Media & recording notification safety:** Restricted camera/microphone recording notification broadcasts to the app itself, stopped leaking broadcast receivers, and fixed Custom Tabs not showing the recording indicator when using the camera or microphone.
- **Sync & Accounts in Private Browsing:** Stopped normal Private Browsing tabs from responding to Firefox Account web-channel requests (preventing signed-in account details and session tokens from leaking into private tabs), made Send Tab URL filtering case-insensitive, and kept logout/delete web commands from closing unrelated tabs or the main browser window.
- **URL highlighting & Find-in-Page privacy:** Fixed domain-highlighting checks so userinfo or non-HTTP(S) URLs cannot mislead the displayed origin, stopped broadcasting raw Find-in-Page search terms, and prevented Android from saving Find-in-Page queries in instance state.
- **Custom Tabs isolation & crash hardening:** Preserved Private Browsing and sandbox mode when a Custom Tab opens a popup window, ignored malformed non-string header extras and broken nested bundles from external apps instead of crashing, and restricted `mayLaunchUrl` warm-up hints to `http`/`https` URLs.

### Fixes & Improvements

- **PiP, fullscreen & audio controls:** Fixed Picture-in-Picture notifying the wrong tab when used in Custom Tabs or PWAs, stopped audio play/pause from clearing screen orientation locks, fixed unplugging headphones pausing the wrong tab after switching media tabs, released media session and audio-focus resources cleanly, and prevented closing the main window from stopping a Custom Tab's media session.
- **Sync & Account settings fixes:** Stopped Settings from losing its coroutine scope after leaving the screen, fixed a parcel crash on unknown account entry points, avoided reporting "just synced" when sync failed before ever succeeding, and cancelled background synced-tab jobs when closing the view.
- **Toolbar, gestures & browser chrome:** Fixed closing the last normal tab navigating twice or showing a private-download prompt, reduced redundant toolbar updates, fixed stale URL overwrites during fast redirects, fixed duplicate tab-collection observers on resume, kept the Tab Strip synced with browsing mode changes, fixed tab-swipe animation races, fixed the vertical swipe distance calculation, and caught cancelled Custom Tab action buttons without crashing.
- **Custom Tabs session cleanup:** Cleaned up closed Custom Tab sessions in the service store so memory does not grow over time.
- **Redesigned Settings screen:** Replaced the long flat list with grouped rounded cards, icons, trailing chevrons, concise row summaries, smaller categories (Browsing, Appearance & language, Passwords & autofill, Privacy and security, Extensions & app, Advanced, and About), and a scrollable quick-jump chip bar at the top. Both English and Spanish labels are included.

### Removed & Cleaned Up

- Removed unused legacy code and helpers across Media (`AudioFocusController`, unused `playing()` helper), Sync & Accounts (unused auth interceptor/redirect parameter, unused onboarding entry point, unused flush cancel helper), Toolbar (`BrowserFragmentStore`, old `ToolbarFeature` stack, unused `navToQuickSettingsSheet`), and Custom Tabs (`PoweredByNotification` and dead menu/TWA/color helpers).

## v153.8.0-build61 (NonStable--test pre-release, 2026-12-27)

Test build published to the rolling `nonstable-latest` pre-release from `NonStable--test` (`dc2e8173fa`).

### Privacy & Security

- **Private browsing & lock screen protection:** Blocked private and locked tab URLs from leaking through Android assist content, closed a bypass that let locked private tabs show up in Tab Search, and kept screen-capture protection enabled across nested private screens, banners, and PIN lock setup.
- **Stop saving unused tracker logs:** Removed a hidden database that recorded blocked tracker hostnames and was never cleared or shown anywhere in the app, and added a startup cleanup to delete any leftover copy on existing phones.
- **Cleaner browsing data wipes:** Fixed a bug that skipped clearing HSTS security state when clearing site data, waited for engine and permission wipes to finish before returning, cleared tab groups, icons, recent history, and recently closed tabs more thoroughly, and deleted tabs first when using Delete on Quit.
- **Stricter Private vs. Normal separation:** Isolated tracking protection exceptions so private-tab entries are never mixed into normal lists, kept private tabs out of shortcuts, PWA onboarding, home-screen actions, and icon caches, and marked copies from private tabs as sensitive on Android 13 and newer.
- **Safer HTTPS & DNS over HTTPS (DoH):** Turned off plaintext HTTP background probes in HTTPS-Only mode, fixed the HTTPS-Only toggle when switching from Private-Only to All Tabs, defaulted DoH to Quad9 while keeping your custom choice, and stopped private bad-certificate exceptions from being saved permanently.
- **Hardened web notifications & passkeys:** Secured internal notification intents with a per-process token and locked-screen redaction so private notification details stay hidden, fixed notification click routing, and enabled WebAuthn / passkeys on FragmentedFox builds instead of restricting them to official Mozilla builds.
- **Safer links, intents & autofill:** Fixed URI injection and spoofable referrer extras on incoming links, blocked authentication bypasses in private sessions, prevented unvalidated PWA launch overrides, stopped trusting unverified app-link origins, protected Address management screens against screenshots, and gated saved credit card management behind your device lock.
- **Safer HTML & Reader View handling:** Updated Reader View's HTML sanitizer to a safe default, removed an unnecessary background request when opening Reader View, escaped URLs and filenames in error pages, privacy-policy dialogs, and download prompts, and disabled an extension telemetry helper in the engine.

### Fixes & Improvements

- **Tabs, groups & collections:** Fixed recycling and callback leaks in Collections, preserved closed state when editing tab groups, cleaned up orphaned group entries, fixed tab search and tab switcher animation races, enabled searching inactive-only tabs, and fixed reorder gestures in the tabs tray.
- **Home screen & widgets:** Fixed default top sites failing to load in builds without Mozilla Location Service, stopped background jobs cleanly when leaving the home screen, ignored blank voice-search results, and prevented observer leaks on Home.
- **Addresses & credit cards:** Extended card expiration year options, allowed spaces and hyphens in card numbers, fixed editor reloads and double-submission races, guarded card saving behind the autofill setting, and fixed several potential crashes.
- **PWAs & content processing:** Kept PWA shortcut updates from overwriting creation dates or adding unpinned sites, improved manifest and cursor cleanup, fixed Reader View scroll tracking and port leaks, fixed certificate transparency settings and cookie policy handling in the engine, fixed crash recovery view inflation, and fixed `data:` URL encoding issues.
- **DoH & Trust Panel polish:** Prevented saving a blank Custom DoH URL on cancel, trimmed and normalized DoH exception hostnames, preserved DoH settings across screen recreation, kept private icons isolated in the Trust Panel, and hid blank certificate issuer labels.

### Removed & Cleaned Up

- Removed unused legacy code, obsolete screens, and dead helpers across Intents, Tabs Tray, Tracking Protection, Delete Browsing Data, Home Screen, Top Sites, Autofill, PWAs, Content Processing, Trust Panel, and HTML Base64 helpers.

## v153.8.0-build57 (NonStable--test pre-release, 2026-12-26)

Test build published to the rolling `nonstable-latest` pre-release from `NonStable--test` (`fae6d7e048`).

### Fixes & Improvements

- **Fixed Extensions infinite loading:** Resolved a bug where opening the Extensions page right after installing extensions during first-run setup could spin forever until the app was force-closed.
- **Spanish language support:** Added Spanish (`es`) language support, including FragmentedFox's own translated strings.

## v153.8.0-build56 (2026-12-25)

Stable release based on Firefox ESR 153.8.0.

### Privacy & Security

- **TLS & HTTPS-Only fixes:** Fixed bugs in the TLS certificate picker, certificate distinguished name parsing, and HTTPS-Only settings.
- **Search & Awesomebar privacy:** Fixed privacy, concurrency, and crash issues in search and the address bar.
- **Logins, passwords & autofill security:** Fixed security and correctness bugs across saved logins, password manager, credit cards, addresses, and autofill.

### Fixes & Improvements

- **Better video playback on mobile:** Fixed the play button overlay staying on screen while videos were already playing, stopped the screen from turning off during inline video playback, and fixed a media notification playback race.
- **Add-ons, bookmarks & history:** Fixed bugs, memory leaks, and removed dead menu code across extensions, bookmarks, and history.

### Removed & Cleaned Up

- **Lighter app:** Removed Mozilla crash report uploaders and UI, cleaned up leftover Mozilla artwork and links, removed the wallpapers feature, and removed dead push and MLS modules.

## v153.8.0-build53 (2026-12-12)

Stable release based on Firefox ESR 153.8.0.

### Privacy & Security

- **Site isolation & stricter defaults:** Enabled high-value Fission site isolation (`ISOLATE_HIGH_VALUE`), turned on Certificate Transparency enforcement, enabled active Bounce Tracking Protection, disabled `navigator.sendBeacon`, and restored `fdlibm` math behavior to reduce fingerprinting differences.
- **Site permissions & prompts:** Fixed bugs across site permissions, permission prompts, file pickers, and quick settings.

### Fixes & Improvements

- **PWAs & caches:** Fixed PWA lifecycle, manifest, and shortcut handling, and fixed disk, memory, thumbnail, and share cache bugs.
- **Cookie banners & sessions:** Fixed cookie banner storage and panel issues, session restore and auto-save behavior, and window handling bugs.
- **Downloads:** Fixed multiple reliability issues in downloads.

### Removed & Cleaned Up

- Removed 17 unused Nimbus feature flags (11 in the engine and 6 in the app), dead tabs-tray and custom-tab toolbar code, and legacy Fennec bookmark shortcut handling.

## v153.8.0-build49 (2026-12-09)

First stable release on Firefox ESR 153.8.0.

### Privacy & Security

- **Upgraded to ESR 153.8.0:** Moved up from ESR 153.6 (and skipped ESR 153.7), picking up upstream security fixes and resolving a page hang triggered after switching tabs from Google Store links.
- **No sponsored or online suggestions:** Removed Contile, Ads Client, Merino, Firefox Suggest, and the cards and crates built on them.
- **No native crash reporter:** Compiled out the native crash reporter to make the browser lighter and avoid sending crash data.

### Fixes & Improvements

- **Memory tuning:** Tuned engine and app memory usage by removing a duplicate memory-pressure listener, capping decoded image memory to 1/8 of RAM, and fixing app memory leaks.
- **Crash & UI fixes:** Fixed crashes involving custom search engines and manifest entries for deleted classes, fixed a PWA delegate bug, and fixed pull-to-refresh in settings search.

### Removed & Cleaned Up

- Left WebDriver out of the engine build, renamed leftover Firefox Suggest labels, and removed "Sent from Firefox", Japan guide cards, Nimbus debug screens, and unused Mozilla CI and developer files.
