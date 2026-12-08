# Build status

What has been built, checked on a phone, and what is waiting. Update this page whenever a build runs or `Stable-Main` moves; the README and the other pages link here instead of repeating build numbers. The other pages say "Compiled in build N" or "Not compiled yet" on each change; this page is the summary.

## Branches

| Branch | Purpose |
| --- | --- |
| `Stable-Main` | The default branch. Only moves forward after a `NonStable--test` build succeeds and the app has been checked on a phone, and only when the owner says so. Currently the state of build 46 (ESR 153.8.0, commit `03e15cd7f5`, run 47575487682), moved there at the owner's request before the phone check. |
| `NonStable--test` | Where all work happens and builds are started from. On ESR 153.8.0 since build 45. |

Kept for now: `Stable-153.6-build43` (the previous `Stable-Main`, build 43 on ESR 153.6), `NonStable-153.6-backup` (the previous `NonStable--test`, build 44) and `upgrade-153-8` (the branch build 45 was made from, same code). The 153.7.0 upgrade (build 38) was dropped because of the Google Store hang; 153.8.0 fixed it. See [upgrading](./upgrading.md).

## Builds

| Build | Run | Commit | Result |
| --- | --- | --- | --- |
| 37 | 43492714687 | `cbd89e5d79` | Passed, installed and checked on a phone. |
| 38 | 43894514143 | `73fc64c766` | ESR 153.7.0 upgrade. Built, but dropped (pages got stuck after a Google Store tab change). |
| 40 | 44285769439 | `2c79351500` | ESR 153.6 with Safe Browsing off, no look-ahead connections, no DNS prefetch, no battery API and the Base64 fixes. Passed. |
| 41 | 44304046692 | `9be010b72a` | Adds the Terms of Use prompt removal, a backport of Mozilla's cache fix (bug 2052908), removal of the first-run "Manage settings" dialog, unused Glean metrics and baseline entries, and GitHub Actions pinned to commit SHAs. Passed. |
| 42 | 44364545520 | `350c23a9bf` | Failed twice in "Build the app" after about 47 minutes: "The hosted runner lost communication with the server", with no logs kept. Likely memory starvation on the runner, not a compile error. The workflow now caps Gradle workers and the Kotlin daemon and prints memory every minute. |
| 43 | 44507615003 | `f4eee4d61f` | Passed, with Gradle capped at 3 workers and the Kotlin daemon at 3 GB. Adds the Lens and Labs removal, the Actions upgrades, the catalog cleanup, the IP Protection removal, the blank OHTTP URLs, Wi-Fi tickle off and the intermediate certificate preload off. Kept as branch `Stable-153.6-build43`. |
| 44 | 46192706217 | `af3589c817` | Passed, on ESR 153.6. Adds the JPEG XL decoder left out of the engine, the tracker count fix, the FragmentedFox fox on the welcome card, and the deleted onboarding cards, toolbar choice store and continuous onboarding. |
| 45 | 47100358528 | `5af6a152c5` | ESR 153.8.0 on branch `upgrade-153-8`, with Mozilla's own cache fix instead of our backport. Passed on the second attempt (the first failed resolving a Gradle plugin, a transient fault). The Google Store repro on a phone passed: the hang is gone. |
| 46 | 47575487682 | `03e15cd7f5` | Passed (about 95 minutes). The first compile of the sponsored and online suggestion removal (Contile, Ads Client, Merino, Firefox Suggest and the cards built on them), the `ads-client`, `merino` and `suggest` crates out of the megazord, unused classes, the Nimbus debug screens, small leftovers and the Mozilla CI and developer file deletions. This is `Stable-Main`. Phone check still to do. |
| 47 | 47831578526 | `eaf4c4d57e` | Passed (about 2 hours; the engine recompiled in 94 minutes because the mozconfig changed). Adds the native crash reporter compiled out, the Firefox Suggest labels renamed, the two crash fixes (custom search engines, manifest entries for deleted classes), the "Sent from Firefox" and Japan guide removals and small leftovers. Built with `engine_pgo` off, so the PGO choice itself is still untested. Phone check still to do. |

## On `NonStable--test` but not built yet

| Commit | Change | Phone check |
| --- | --- | --- |
| `79c1e6097c` | App memory fixes (file streams closed, telemetry-only startup work skipped, unchanged session state not saved again, see [memory](./memory.md#app-side-fixes-december-2026)) and code only its own tests used deleted (see [removed](./removed.md)) | Tabs are restored after the app is killed in the background, the homepage wallpaper shows, the tab counter and toolbar work |
| `2c98a94af4` | Engine memory: the second memory-pressure listener removed from `GeckoRuntime`, WebDriver left out (`--disable-webdriver`), decoded images capped at 1/8 of RAM (see [memory](./memory.md#engine-side-changes-december-2026)) | Image-heavy pages scroll and show their images, the app recovers after being in the background with many tabs |
| `4b8f3d3c05` | A closing PWA no longer removes the browser's service worker, screen orientation and WebAuthn delegates (see [maintenance](./maintenance.md)) | Open an installed web app, switch back to the browser and close the web app: typing stays fast, passkey sign-in works and a site notification that opens a page still opens a tab |
| `3e30ced70b` | Pull to refresh findable in settings search, and unused resources deleted (see [removed](./removed.md)) | Searching Settings for "pull" finds Pull to refresh |

The `engine_pgo` workflow choice (PGO, or PGO with LTO, using Mozilla's 153.0.4 Android profile) is on the branch since `eaf4c4d57e` but has never been run with `pgo` or `pgo-lto`; see [PGO and LTO](./building.md#pgo-and-lto) for what to check.

## Phone checks still to do

- Build 46: homepage with no sponsored tiles, Add shortcut offers only "Add website", address bar suggests history and bookmarks only, Settings has no Contile, ads or Nimbus Experiments entries, crash recovery and Customize home still work. First run shows only the welcome and default-browser cards with the FragmentedFox fox, and the tab tray tracker count matches the privacy report (from build 44).
- Build 47: the app starts and no `:crashhelper` process appears; a crashed tab (open `about:crashcontent`) still shows the tab-crashed screen and reloads; sharing a link to another app sends the plain link; Settings has no "Link sharing" entry and shows "Address bar suggestions"; the homepage shortcuts look as before.

## Still to do by hand

- Delete the backup branches `Stable-153.6-build43`, `NonStable-153.6-backup` and `upgrade-153-8` once 153.8 has run fine for a while.
- `Stable-Main` moves again only after a later build passes a phone check and only when the owner asks.
