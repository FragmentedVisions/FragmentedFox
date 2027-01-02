# Build status

What has been built, checked on a phone, and what is waiting. Update this page whenever a build runs or `Stable-Main` moves; the README and the other pages link here instead of repeating build numbers. The other pages say "Compiled in build N" or "Not compiled yet" on each change; this page is the summary.

## Branches

| Branch | Purpose |
| --- | --- |
| `Stable-Main` | The default branch. Only moves forward after a `NonStable--test` build succeeds and the app has been checked on a phone, and only when the owner says so. Currently the state of build 65 (ESR 153.8.0, commit `656b60bdf1`, run 52351711943; later commits are documentation only), moved there on 2026-12-28 after the owner tested build 65 on a phone. The stable APK for others to use is build 65 (`v153.8.0-build65`), promoted from the signed `nonstable-latest` pre-release APK. |
| `NonStable--test` | Where all work happens and builds are started from. On ESR 153.9.0 since build 76 (`5308a0302b`, run 53198194777). |

Kept for now: `Stable-153.6-build43` (the previous `Stable-Main`, build 43 on ESR 153.6), `NonStable-153.6-backup` (the previous `NonStable--test`, build 44), `upgrade-153-8` (the branch build 45 was made from), `nonstable-153-8` (last ESR 153.8.0 `NonStable--test` commit `4665891cd9`, build 75) and `upgrade-153-9` (the ESR 153.9.0 upgrade branch, `5308a0302b`). The 153.7.0 upgrade (build 38) was dropped because of the Google Store hang; 153.8.0 fixed it. See [upgrading](./upgrading.md).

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
| 46 | 47575487682 | `03e15cd7f5` | Passed (about 95 minutes). The first compile of the sponsored and online suggestion removal (Contile, Ads Client, Merino, Firefox Suggest and the cards built on them), the `ads-client`, `merino` and `suggest` crates out of the megazord, unused classes, the Nimbus debug screens, small leftovers and the Mozilla CI and developer file deletions. Covered by the phone test of build 48, which contains it. |
| 47 | 47831578526 | `eaf4c4d57e` | Passed (about 2 hours; the engine recompiled in 94 minutes because the mozconfig changed). Adds the native crash reporter compiled out, the Firefox Suggest labels renamed, the two crash fixes (custom search engines, manifest entries for deleted classes), the "Sent from Firefox" and Japan guide removals and small leftovers. Built with `engine_pgo` off, so the PGO choice itself is still untested. Covered by the phone test of build 48, which contains it. |
| 48 | 48120360882 | `14ba3c93f2` | Passed (about 2 hours 5 minutes; the engine recompiled in 95 minutes because WebDriver was left out). First compile of the app memory fixes and code only its tests used (`79c1e6097c`), the engine memory changes (second memory-pressure listener removed, WebDriver left out, decoded images capped at 1/8 of RAM, `2c98a94af4`), the PWA delegate fix (`4b8f3d3c05`) and pull to refresh in settings search with the unused resources deleted (`3e30ced70b`). Built with `engine_pgo` off. Tested on a phone by the owner; was `Stable-Main`. |
| 49 | 48236873964 | `761d86a85d` | The stable APK for others to use: the build 48 code (plus documentation commits) built from `Stable-Main` with `shrink` on and `engine_pgo` off. Passed (about 93 minutes), signed with the release key. Published as the public GitHub Release `v153.8.0-build49` (and mirrored to `FragmentedVisions/FragmentedFox-Android`). |
| 50 | 48494651410 | `a24ac0ca2b` | Passed on `NonStable--test`. First compile of `dom.ipc.processCount = 4` (`f3d621eb99`), PWA lifecycle/manifest/shortcut fixes and dead PWA cleanup (`f3bef398d9`), disk/memory/thumbnail/share cache fixes (`7f50d73aba`), Bounce Tracking Protection active mode and `navigator.sendBeacon` off (`7ccb2b3dde`), and cookie banner storage/panel fixes (`1eb45bb3b8`). |
| 51 | 48757553225 | `79f92c3b32` | Failed in `:components:feature-customtabs:compileReleaseKotlin` because `CustomTabConfigHelper.kt` still imported `sendWithUrl` from deleted `CustomTabMenuCandidates.kt`. Fixed in `5462cbb5d9`. |
| 52 | 48808285362 | `5462cbb5d9` | Passed on `NonStable--test` (on re-run after a transient Gradle plugin resolution error). First compile of Fission site isolation (`ISOLATE_HIGH_VALUE`, `b088fd8e38`), restored `fdlibm` math + Certificate Transparency enforcement + 11 dead engine Nimbus features removed (`d076a84e99`), session restore/auto-save/window fixes + dead `tabstray`/`CustomTabsToolbarFeature` removed (`38172a3ee4`), legacy `FennecBookmarkShortcutsIntentProcessor` + 6 dead Nimbus features removed (`2673924978`), downloads fixes (`cd01d1a22b`), site permissions/prompts/file picker/quick settings fixes (`79f92c3b32`), and the `CustomTabConfigHelper.sendWithUrl` fix (`5462cbb5d9`). Tested on a phone by the owner; was `Stable-Main`. |
| 53 | 48971166405 | `b32b00943e` | The stable APK for others to use: the build 52 code (plus documentation commit) built from `Stable-Main` with `shrink` on and `engine_pgo` off. Passed, signed with the release key. Published as the public GitHub Release `v153.8.0-build53` and mirrored to `FragmentedVisions/FragmentedFox-Android`. |
| 54 | 49039831040 | `091341cb27` | Passed on `NonStable--test` (~49 minutes). First compile of TLS/HTTPS-Only fixes, crash reporting uploaders/Data collection removal, leftover Mozilla artwork/links cleanup, wallpapers removal, and dead push/MLS module removal. Tested on a phone by the owner. |
| 55 | 50705853522 | `227d275ddb` | Failed in `:fenix:compileReleaseKotlin` due to unresolved `AppAction` reference in `AwesomeBarComposable.kt`. Fixed in `a3f474791d`. |
| 56 | 50713582141 | `a3f474791d` | Passed on `NonStable--test` and published to rolling `nonstable-latest` pre-release. First compile of Add-ons/Extensions fixes (`8d7d62cefb`), Bookmarks & History fixes (`836503059d`), Logins/Autofill security & bug fixes (`f20c73c524`), Search & Awesomebar privacy/concurrency/crash fixes (`2dc559b48b`, `a3f474791d`), and YouTube/media playback fixes (`a067efd1e9`, `5c060c7506`). Tested on a phone by the owner; promoted to `Stable-Main` and published as `v153.8.0-build56` (mirrored to `FragmentedVisions/FragmentedFox-Android`). |
| 57 | 51987897084 | `fae6d7e048` | Passed on `NonStable--test` and published to rolling `nonstable-latest` pre-release. First compile of the Extensions first-run infinite-loading fix (`decca29e80`) and Spanish (`es`) language support (`fae6d7e048`). |
| 58 | 52067854705 | `f1ec3cdcbd` | Failed in `:components:feature-intent:compileReleaseKotlin` because `TabIntentProcessor.kt` called the `internal` `EngineSession.LoadUrlFlags` constructor. Fixed in `34a5e67237`. |
| 59 | 52071190256 | `34a5e67237` | Failed in `:components:browser-engine-gecko:compileReleaseKotlin` due to a duplicate `privateMode` property in `GeckoEngineSession.kt`. Fixed in `668f768f1c`. |
| 60 | 52132533178 | `668f768f1c` | Failed in `:fenix:compileReleaseKotlin` (`TrackingProtectionPolicyFactory.kt`, `AbstractPrivateNotificationService.kt`, `TrustPanelFragment.kt`, `TabManagerController.kt`). Fixed in `dc2e8173fa`. |
| 61 | 52140433030 | `dc2e8173fa` | Passed on `NonStable--test` and published to rolling `nonstable-latest` pre-release. First compile of the 12 privacy/bug/cleanup batches (`6938a1eb88`, `48525604ee`, `b6f04c4db7`, `995c196400`, `05e78e190b`, `88c8d314c6`, `8fbac50c50`, `04c765ec44`, `6aa48da1f5`, `b0799f4e37`, `24818ff3fa`, `346d786999`), `CHANGELOG.md` + release note automation (`f1ec3cdcbd`), and compile fixes (`34a5e67237`, `668f768f1c`, `dc2e8173fa`). |
| 62 | 52183191625 | `7d873b9b75` | Passed on `NonStable--test` and published to rolling `nonstable-latest` pre-release. First compile of Media/PiP/Fullscreen (`f3083c302f`), Sync & Accounts (`dd02689b99`), Toolbar/Browser Chrome/Find-in-Page (`242547f58f`), Custom Tabs (`3d430aec9a`), and the redesigned Settings screen (`7d873b9b75`). Tested on a phone by the owner. |
| 63 | 52300411936 | `4971a12bb5` | Failed in `:fenix:compileReleaseKotlin` due to a missing `Modifier.height` import in `RecentTabs.kt`. Fixed in `26dfe5244e`. |
| 64 | 52306778233 | `26dfe5244e` | Passed on `NonStable--test` and published to rolling `nonstable-latest` pre-release. First compile of Engine-Gecko bridge fixes (`8e7906430b`), engine prefs cleanup (`ee9021fd1a`), GeckoView Java/JS glue fixes (`1940572b8d`), leftover Mozilla feature cleanup (`bbbdfba699`), startup/lifecycle/WiFi monitor fixes (`4fc9c748b5`), Recently Closed & Tab History fixes (`78cb82bf15`), sub-settings grouped card redesign (`97a2bad7d9`), Home screen polish (`d2eac46e77`, `26dfe5244e`), Translations fixes (`bce5014441`), dead `SetupChecklist`/`enableHomepageSearchBar` removal (`6e494a649f`), and unused Gradle dependencies/drawable cleanup (`093841cb1e`). Tested on a phone by the owner; superseded by build 65 with the dark mode text contrast fix. |
| 65 | 52351711943 | `656b60bdf1` | Passed on `NonStable--test` and published to rolling `nonstable-latest` pre-release. Includes all build 64 changes plus the dark mode text color fix for `AppIconPreference` and `FontSizeSlider` (`0138a25e0c`). Tested on a phone by the owner; promoted to `Stable-Main` and published as `v153.8.0-build65`. |
| 66 | — | — | Failed on `NonStable--test`. |
| 67 | 52579813473 | `3ee29737e7` | Passed on `NonStable--test`. Includes onboarding, share/QR, importers/debug, Trust Panel fix, Main Menu, favicons/autocomplete, Remote Settings/Relay, crash/profiler, multi-layer site security shield, downloads, Keystore encryption, and dead package cleanup. |
| 68–73 | — | — | Failed on `NonStable--test` while landing Native Home dashboard and follow-up fixes. |
| 74 | 52818348003 | `285595571a` | Passed on `NonStable--test`. First passing compile with Native Home dashboard. |
| 75 | 53181568902 | `4665891cd9` | Passed on `NonStable--test` (last ESR 153.8.0 build; backed up as `nonstable-153-8`). |
| 76 | 53198194777 | `5308a0302b` | Passed on `NonStable--test`. ESR 153.9.0 upgrade (`FIREFOX_153_9_0esr_RELEASE`, `mfsa2026-138`). |
| 77 | 53218932893 | `fec75ae8b3` | Failed in `:fenix:compileReleaseKotlin` due to a stray `/**` comment in `Settings.kt`, missing `isAuthenticatorAvailable` import in `PrivateBrowsingLockFeature.kt`, and deleted `R.id.recycler_view` reference in `SettingsFragment.kt`. Fixed in `52a1f62317`. |
| 78 | 53223498063 | `88bd92769e` | Passed on `NonStable--test` and published to rolling `nonstable-latest` pre-release. First compile of the post-76 UI polish, hardening, dead old-home removal, and Home Dashboard upgrades. |

## On `NonStable--test` but not built yet

- `5d7e5aaaa7`: Fix Compose crash when opening tracker category details from the Trust Panel (removed nested `.verticalScroll(rememberScrollState())` in `TrackerCategoryDetailsPanel.kt` inside `MenuScaffold`, which already provides vertical scrolling).
- `22974b04d2`: Show a dedicated amber "Multiple trackers detected" banner in the Trust Panel instead of "Your connection is not secure." when only heavy tracker blocking fires on a secure HTTPS site (plus EN/ES strings and a blocked-site banner state).

The `engine_pgo` workflow choice (PGO, or PGO with LTO, using Mozilla's 153.0.4 Android profile) is on the branch since `eaf4c4d57e` but has never been run with `pgo` or `pgo-lto`; see [PGO and LTO](./building.md#pgo-and-lto) for what to check.

## Phone checks still to do

- Build 76 (ESR 153.9.0) and the post-76 UI/hardening commits need a phone check once built. (`Stable-Main` stays on build 65 / ESR 153.8.0 until then.)

## Still to do by hand

- Delete the backup branches `Stable-153.6-build43`, `NonStable-153.6-backup`, `upgrade-153-8`, `nonstable-153-8` and `upgrade-153-9` once 153.9.0 has run fine for a while.
- `Stable-Main` moves again only after a later build passes a phone check and only when the owner asks.
