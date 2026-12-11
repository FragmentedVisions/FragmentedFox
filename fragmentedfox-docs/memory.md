# Memory and RAM

How the Android app uses memory and what FragmentedFox changes. Nothing here has been measured on a phone yet; the settings are chosen from reading the code.

## Processes

The app is several Android processes: the main one (Fenix UI and the Gecko parent), `:gpu`, `:socket`, `:rdd`, `:utility`, `:media`, `:gmplugin`, and content processes `:tab0` to `:tab39` (`--num-content-services`, default 40, only declared slots; Android starts one when Gecko needs it). Web pages run in content processes. `dom.ipc.processCount` is 4 in FragmentedFox (Mozilla's GeckoView default is 2): `modules/libpref/init/all.js` says 8, but GeckoView passes every `Pref` of `GeckoRuntimeSettings` (including `dom.ipc.processCount`) to Gecko as `MOZ_DEFAULT_PREFS`, which is read after `all.js` (`Preferences.cpp`), and nothing in Fenix overrides it. Raising it from 2 to 4 gives PWAs (which run as custom tabs and are not suspended by `BackgroundTabsLimitMiddleware`) and the active browser tabs room to run in separate content processes. Ordinary pages share up to 4 content processes, plus one each for file, extension and `webIsolated` (1 on Android) pages. Found by reading the code, not measured; to confirm, open `about:support` or `about:processes` on a build.

Fission site isolation uses `ISOLATE_HIGH_VALUE` (2), set on `GeckoRuntimeSettings` before `GeckoRuntime.create` (in `GeckoProvider.kt`) and in `Core.kt`, so high-value sites (saved logins, logged-in sessions, COOP headers) run in their own `webIsolated` process while ordinary sites share the 4 content processes. Previously `Core.kt` ignored `shouldUseNimbus` and overrode `fission.webContentIsolationStrategy` to 0 (`ISOLATE_NOTHING`) in release builds after Gecko had already started.

## What happens under memory pressure

- Android calls `FenixApplication.onTrimMemory`. It clears the icon cache (memory cache up to 25 MB) at the background trim level and above.
- GeckoView's `MemoryController` (one per process, registered by `GeckoThread`) turns trim levels into Gecko's `memory-pressure` notification, which makes the engine drop caches. GeckoView also sends one 10 seconds after a session goes inactive.
- Android 14 and later no longer send several trim levels, so on new phones the engine mostly relies on the 10 second signal and the settings below.
- Fenix used to have a middleware that suspended tabs on low memory. It was never installed and was removed (`TrimMemoryMiddleware`, `SystemAction.LowMemoryAction`).

## What the fork sets

| Setting | Value | Effect |
|---|---|---|
| `BackgroundTabsLimitMiddleware` | on by default | Only the selected tab and the most recent other tab stay active; the rest are suspended and reload when opened. Skips tabs with form data, loading tabs, and (by setting) tabs playing media. |
| `browser.sessionhistory.max_total_viewers` | 0 | Back/forward cache off. Back and Forward reload the page. |
| `image.mem.surfacecache.min_expiration_ms` | 15000 | Off-screen decoded images are freed after about 15 seconds (Mozilla: 60). Scrolling back re-decodes them. |
| `image.mem.surfacecache.size_factor` | 8 | Decoded images use at most 1/8 of device memory per process (Mozilla: 1/4). Compiled in build 48. |
| `dom.ipc.processCount` | 4 | Up to 4 content processes for ordinary pages (Mozilla GeckoView default: 2), giving active PWAs and browser tabs room to stay in separate processes. |
| `media.autoplay.blocking_policy` | 1 | With the Settings default of blocking all autoplay, a video only starts within 5 seconds of a tap. |

## App-side fixes (December 2026)

Found by reading the code, not measured. Compiled in build 48:

- Files left open: the wallpaper loader and downloader, the crash telemetry file reader and writer, and the Socorro crash upload each opened a file stream without closing it, so the file handle stayed open until garbage collection. They now close it.
- Startup work for telemetry only: `setStartupMetrics` (default browser, notification, autofill, logins and search engine lookups, including opening the logins and autofill databases) and the storage size query ran on every start although `TELEMETRY` is off and Glean throws the values away. Both now run only when `TELEMETRY` is on. The one migration inside, `migrateSearchWidgetInstalledPrefIfNeeded`, still runs.
- Session saving: the 30 second save while the app is open wrote the whole tab list again even when nothing had changed. It now skips the write when the state is the same object as the last one saved successfully (kept by weak reference, so it holds no old state in memory). Saves on going to the background and on tab changes are unchanged.
- The homepage wallpaper no longer wraps its bitmap again on every recomposition.

Looked at and left alone: the icon memory cache (25 MB cap, cleared at the background trim level, which Android 14 and later still send); tab thumbnails (decoded at the size shown and freed when the item leaves the screen; capturing them at a smaller size needs a GeckoView change); fragment views and listeners in the browser and home screens (released in `onDestroyView`); `BackgroundTabsLimitMiddleware`.

## Engine-side changes (December 2026)

Found by reading the code, not measured. Compiled in build 48:

- **Memory-pressure signal sent twice:** GeckoView registered two `MemoryController`s in the app's main process, one in `GeckoRuntime.create` and one in `GeckoThread` (which also covers the content processes). Each Android trim signal therefore reached the engine twice, and since each controller keeps its own timer, both sent a full `low-memory` purge, defeating the rule that a second signal within 10 seconds only sends the lighter `low-memory-ongoing`. The one in `GeckoRuntime` is removed (`GeckoRuntime.java`, 5 lines). The one left also respects GeckoView's low-memory detection setting, which the removed one ignored.
- **WebDriver left out** (`--disable-webdriver`): two automation modules no longer load at every start. See [defaults](./defaults.md).
- **Decoded image cap** at 1/8 of device memory per process (`image.mem.surfacecache.size_factor` 8). See [defaults](./defaults.md).

Looked at and left alone: the spare content process kept ready by `dom.ipc.processPrelaunch.enabled` (turning it off saves one idle process but makes opening pages in a new process slower); `browser.sessionhistory.max_entries` (50 back/forward entries per tab; lowering it would shrink saved tab state but cut Back history); the JavaScript garbage collector settings (tuned by Mozilla for speed, a change needs measuring); the memory cache (sized from RAM, about 27 MB on a 3 GB device); PHC (already off on ESR builds). Leak hunting in the engine's C++ was not done: it needs memory tooling on a running build, and edits there conflict with every ESR upgrade.

## Tested on low-memory hardware

A build on ESR 153.7.0 (build 38, since dropped) was installed on an 8 inch Onn tablet with Android 14 and 3 GB of RAM and works there. No measurements were taken; this only says the app runs on a device of that size.

## Not done

A timed memory-pressure signal for a long-running tab, compressing page data over time (the engine has no such feature), and going from 2 to 1 content process (`dom.ipc.processCount`) were considered and not made. See [defaults](./defaults.md) for details of what was changed and what is untested.
