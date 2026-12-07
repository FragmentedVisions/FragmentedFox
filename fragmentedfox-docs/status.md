# Build status

What has been built, checked on a phone, and what is waiting. Update this page whenever a build runs or `Stable-Main` moves; the README and the other pages link here instead of repeating build numbers.

## Branches

| Branch | Purpose |
| --- | --- |
| `Stable-Main` | The default branch. Only moves forward after a `NonStable--test` build succeeds and the app has been checked on a phone, and only when the owner says so. Currently the state of build 46 (ESR 153.8.0, commit `03e15cd7f5`, Android build run 47575487682), moved there at the owner's request before the phone check. The previous Stable-Main (build 43, ESR 153.6) is kept as branch `Stable-153.6-build43`. |
| `NonStable--test` | Where all work happens and builds are started from. On the 153.8.0 base since build 45. The previous line (153.6, build 44) is kept as branch `NonStable-153.6-backup`. |

`Stable-Main` and `NonStable--test` are on ESR 153.8.0 (build 45). The 153.7.0 upgrade (build 38) was dropped because of the Google Store hang; 153.8.0 fixed it. See [upgrading](./upgrading.md). The branch `upgrade-153-8` is the same code and can be deleted.

## Builds

| Build | Run | Commit | Result |
| --- | --- | --- | --- |
| 37 | 43492714687 | `cbd89e5d79` | Passed, installed and checked on a phone. Was `Stable-Main` until build 43. Known minor bug: see [known gaps](./known-gaps.md). |
| 38 | 43894514143 | `73fc64c766` | ESR 153.7.0 upgrade. Built, but dropped (pages got stuck after a Google Store tab change). |
| 40 | 44285769439 | `2c79351500` | ESR 153.6 with Safe Browsing off, no look-ahead connections, no DNS prefetch, no battery API and the Base64 fixes. Passed; waiting for a phone check. |
| 41 | 44304046692 | `9be010b72a` | Adds the Terms of Use prompt removal, a two-part backport of Mozilla's cache fix (bug 2052908), removal of the first-run "Manage settings" dialog, unused Glean metrics and baseline entries, and GitHub Actions pinned to commit SHAs. Passed. The Google Store repro on a phone is the check for the cache backport. |
| 42 | 44364545520 | `350c23a9bf` | Failed twice (two attempts) in "Build the app" after about 47 minutes: "The hosted runner lost communication with the server", with no logs kept. The engine step passed both times. The commit only deletes code, so it is likely memory starvation on the runner, not a compile error. The workflow now caps Gradle workers and the Kotlin daemon and prints memory every minute. |
| 43 | 44507615003 | `f4eee4d61f` | Passed, with Gradle capped at 3 workers and the Kotlin daemon at 3 GB. Contains everything listed under builds 40 and 41 plus the Lens and Labs removal, the Actions upgrades, the catalog cleanup, the IP Protection removal, the blank OHTTP URLs, Wi-Fi tickle off and the intermediate certificate preload off. This is `Stable-Main`. |
| 44 | 46192706217 | `af3589c817` | Passed, on ESR 153.6. Adds the JPEG XL decoder left out of the engine, the tracker count fix, the FragmentedFox fox on the welcome card, and the deleted onboarding cards, toolbar choice store and continuous onboarding. Build 45 contains all of it, so the phone check on build 45 covers these too. |
| 45 | 47100358528 | `5af6a152c5` | ESR 153.8.0 on branch `upgrade-153-8`, with Mozilla's own cache fix instead of our backport. Passed on the second attempt (the first failed resolving a Gradle plugin, a transient fault). The Google Store repro on a phone passed: the hang is gone. |
| 46 | 47575487682 | `03e15cd7f5` | Passed, on ESR 153.8. The first compile of the removal work: sponsored and online suggestion code (Contile, Ads Client, Merino, Firefox Suggest and the cards built on them), the `ads-client`, `merino` and `suggest` crates out of the megazord, unused classes, the Nimbus debug screens, the small leftovers and the Mozilla CI and developer file deletions. Phone check still to do. |

## On `NonStable--test` but not built yet

- The `engine_pgo` workflow choice (PGO, or PGO with LTO, using Mozilla's 153.0.4 Android profile). Off by default, so normal builds are unchanged. Never run yet; see [PGO and LTO](./building.md#pgo-and-lto) for what to check.
- Firefox Suggest labels renamed and two unused isolated-process Glean metrics removed (see [removed](./removed.md)). Not compiled yet.
- Two crash fixes: custom search engines with a broken file or icon, and manifest entries for deleted message notification classes (see [maintenance](./maintenance.md)). Not compiled yet.
- Dead code cleanup: the hidden "Sent from Firefox" WhatsApp link feature, the Japan guide shortcut and small unused leftovers (see [removed](./removed.md)). Not compiled yet. Phone check: sharing a link to another app sends the plain link, Settings opens and has no "Link sharing" entry, the homepage shortcuts look as before.
- Native crash reporter compiled out (`--disable-crashreporter`, see [defaults](./defaults.md)). Phone check: the app starts, no `:crashhelper` process appears, and a crashed tab (open `about:crashcontent`) still shows the tab-crashed screen and reloads.
- App memory fixes (file streams closed, telemetry-only startup work skipped, unchanged session state not saved again, see [memory](./memory.md)) and about 3,800 lines of code only its own tests used deleted (see [removed](./removed.md)). Not compiled yet. Phone check: tabs are restored after the app is killed in the background, the homepage wallpaper shows, the tab counter and toolbar work.
- Engine memory changes (see [memory](./memory.md#engine-side-changes-december-2026)): the second memory-pressure listener removed from `GeckoRuntime`, WebDriver left out of the engine (`--disable-webdriver`) and decoded images capped at 1/8 of RAM (`image.mem.surfacecache.size_factor` 8). Not compiled yet. Phone check: image-heavy pages scroll and show their images and the app recovers after being in the background with many tabs.

## Still to do by hand

- Delete the remote branches `upgrade-153-7` and `upgrade-153-7-cachetest` on GitHub.
- Check build 45 on a phone beyond the Google Store repro (done, passed): first run shows only the welcome and default-browser cards with the FragmentedFox fox, the tab tray tracker count matches the privacy report.
- Delete the backup branches `Stable-153.6-build43`, `NonStable-153.6-backup` and `upgrade-153-8` once 153.8 has run fine for a while.
- Phone check build 46: homepage with no sponsored tiles, Add shortcut offers only "Add website", address bar suggests history and bookmarks only, Settings has no Contile, ads or Nimbus Experiments entries, crash recovery and Customize home still work.
- `Stable-Main` is build 46 at the user's request, before the phone check. It moves again only after a later build passes a phone check and only when asked.
