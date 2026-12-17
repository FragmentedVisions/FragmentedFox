# Build status

What has been built, checked on a phone, and what is waiting. Update this page whenever a build runs or `Stable-Main` moves; the README and the other pages link here instead of repeating build numbers. The other pages say "Compiled in build N" or "Not compiled yet" on each change; this page is the summary.

## Branches

| Branch | Purpose |
| --- | --- |
| `Stable-Main` | The default branch. Only moves forward after a `NonStable--test` build succeeds and the app has been checked on a phone, and only when the owner says so. Currently the state of build 52 (ESR 153.8.0, commit `5462cbb5d9`, run 48808285362; later commits are documentation only), moved there on 2026-12-12 after the owner tested build 52 on a phone. The stable APK for others to use is build 53 (`v153.8.0-build53`), built from `Stable-Main` and mirrored to `FragmentedVisions/FragmentedFox-Android`. |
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
| 46 | 47575487682 | `03e15cd7f5` | Passed (about 95 minutes). The first compile of the sponsored and online suggestion removal (Contile, Ads Client, Merino, Firefox Suggest and the cards built on them), the `ads-client`, `merino` and `suggest` crates out of the megazord, unused classes, the Nimbus debug screens, small leftovers and the Mozilla CI and developer file deletions. Covered by the phone test of build 48, which contains it. |
| 47 | 47831578526 | `eaf4c4d57e` | Passed (about 2 hours; the engine recompiled in 94 minutes because the mozconfig changed). Adds the native crash reporter compiled out, the Firefox Suggest labels renamed, the two crash fixes (custom search engines, manifest entries for deleted classes), the "Sent from Firefox" and Japan guide removals and small leftovers. Built with `engine_pgo` off, so the PGO choice itself is still untested. Covered by the phone test of build 48, which contains it. |
| 48 | 48120360882 | `14ba3c93f2` | Passed (about 2 hours 5 minutes; the engine recompiled in 95 minutes because WebDriver was left out). First compile of the app memory fixes and code only its tests used (`79c1e6097c`), the engine memory changes (second memory-pressure listener removed, WebDriver left out, decoded images capped at 1/8 of RAM, `2c98a94af4`), the PWA delegate fix (`4b8f3d3c05`) and pull to refresh in settings search with the unused resources deleted (`3e30ced70b`). Built with `engine_pgo` off. Tested on a phone by the owner; was `Stable-Main`. |
| 49 | 48236873964 | `761d86a85d` | The stable APK for others to use: the build 48 code (plus documentation commits) built from `Stable-Main` with `shrink` on and `engine_pgo` off. Passed (about 93 minutes), signed with the release key. Published as the public GitHub Release `v153.8.0-build49` (and mirrored to `FragmentedVisions/FragmentedFox-Android`). |
| 50 | 48494651410 | `a24ac0ca2b` | Passed on `NonStable--test`. First compile of `dom.ipc.processCount = 4` (`f3d621eb99`), PWA lifecycle/manifest/shortcut fixes and dead PWA cleanup (`f3bef398d9`), disk/memory/thumbnail/share cache fixes (`7f50d73aba`), Bounce Tracking Protection active mode and `navigator.sendBeacon` off (`7ccb2b3dde`), and cookie banner storage/panel fixes (`1eb45bb3b8`). |
| 51 | 48757553225 | `79f92c3b32` | Failed in `:components:feature-customtabs:compileReleaseKotlin` because `CustomTabConfigHelper.kt` still imported `sendWithUrl` from deleted `CustomTabMenuCandidates.kt`. Fixed in `5462cbb5d9`. |
| 52 | 48808285362 | `5462cbb5d9` | Passed on `NonStable--test` (on re-run after a transient Gradle plugin resolution error). First compile of Fission site isolation (`ISOLATE_HIGH_VALUE`, `b088fd8e38`), restored `fdlibm` math + Certificate Transparency enforcement + 11 dead engine Nimbus features removed (`d076a84e99`), session restore/auto-save/window fixes + dead `tabstray`/`CustomTabsToolbarFeature` removed (`38172a3ee4`), legacy `FennecBookmarkShortcutsIntentProcessor` + 6 dead Nimbus features removed (`2673924978`), downloads fixes (`cd01d1a22b`), site permissions/prompts/file picker/quick settings fixes (`79f92c3b32`), and the `CustomTabConfigHelper.sendWithUrl` fix (`5462cbb5d9`). Tested on a phone by the owner; now `Stable-Main`. |
| 53 | 48971166405 | `b32b00943e` | The stable APK for others to use: the build 52 code (plus documentation commit) built from `Stable-Main` with `shrink` on and `engine_pgo` off. Passed, signed with the release key. Published as the public GitHub Release `v153.8.0-build53` and mirrored to `FragmentedVisions/FragmentedFox-Android`. |
| 54 | 49039831040 | `091341cb27` | Passed on `NonStable--test` (~49 minutes). First compile of TLS/HTTPS-Only fixes, crash reporting uploaders/Data collection removal, leftover Mozilla artwork/links cleanup, wallpapers removal, and dead push/MLS module removal. Tested on a phone by the owner. |

## On `NonStable--test` but not built yet

- Add-ons / Extensions fixes and dead code cleanup: fixed permanent `HandlerThread` leak, dead timeout fallback, and `CancellationException` swallowing in `AddonManager`; fixed null-bitmap `ConcurrentHashMap` crash in `AMOAddonsProvider`; fixed `NotificationHandlerService` never stopping in `AddonUpdater`; fixed `SupportedAddonsWorker` returning `Result.success()` on error; fixed recycled ViewHolder visibility, `excludedAddonIDs`, `@ColorRes` divider color, and `DifferCallback` in `AddonsManagerAdapter`; fixed broken description link clicks (`AddonDetailsBindingDelegate`), download permission routing (`AddonPopupBaseFragment`), infinite switch-error retry loop (`InstalledAddonDetailsFragment`), wrong back-stack pop callback (`NotYetSupportedAddonFragment`), `navigateSafe` (`AddonsManagementView`), async context guards, dropped Compose modifier (`AddonPermissionsScreen`), and deleted dead `feature/addons/menu/` candidates.
- Bookmarks & History fixes and dead code cleanup: fixed single-item MultiSelect delete never deleting from storage (`BookmarksMiddleware`); fixed duplicate Flow collectors on `ViewAppeared` (`BookmarksMiddleware`, `BookmarksSyncMiddleware`); fixed stale `viewLifecycleOwner` scope captured in ViewModel-backed `fragmentStore` (`BookmarkFragment`, `HistoryFragment`); fixed `SelectAll` selecting desktop folders (`BookmarksReducer`), blank search placeholder (`SelectFolderScreen`), `EditBookmarkFragment` share destination ID, and `ImportBookmarksDialogFragment` `dismissAllowingStateLoss` + `importCount`; fixed `HistoryFragment` `searchLayout` leak/broken search after back navigation and unmanaged `CoroutineScope` in `showDeleteSnackbar`; fixed `HistoryView` pull-to-refresh finishing before `syncNow()` and negative `notifyItemRangeChanged` index; removed dead `BookmarkNodeWithDepth`/`flatNodeList` and `HistoryView.adapterItemCount`.

The `engine_pgo` workflow choice (PGO, or PGO with LTO, using Mozilla's 153.0.4 Android profile) is on the branch since `eaf4c4d57e` but has never been run with `pgo` or `pgo-lto`; see [PGO and LTO](./building.md#pgo-and-lto) for what to check.

## Phone checks still to do

None. The owner tested build 52 on a phone (2026-12-12); it contains builds 50 and 52.

## Still to do by hand

- Delete the backup branches `Stable-153.6-build43`, `NonStable-153.6-backup` and `upgrade-153-8` once 153.8 has run fine for a while.
- `Stable-Main` moves again only after a later build passes a phone check and only when the owner asks.
