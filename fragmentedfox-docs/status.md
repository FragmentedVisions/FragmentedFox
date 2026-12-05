# Build status

What has been built, checked on a phone, and what is waiting. Update this page whenever a build runs or `Stable-Main` moves; the README and the other pages link here instead of repeating build numbers.

## Branches

| Branch | Purpose |
| --- | --- |
| `Stable-Main` | The default branch. Only moves forward after a `NonStable--test` build succeeds and the app has been checked on a phone, and only when the owner says so. Currently the state of build 45 (ESR 153.8.0, commit `5af6a152c5`, Android build run 47100358528); later commits on it are documentation only. The previous Stable-Main (build 43, ESR 153.6) is kept as branch `Stable-153.6-build43`. |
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

## On `NonStable--test` but not built yet

- Sponsored and online suggestion code deleted (Contile, Mozilla Ads Client, Merino manifest and client, Firefox Suggest, stocks, sports and flights cards, the Add shortcut sheet's popular sites list). See [removed](./removed.md). Written without a local compile, so the first build after it may show a compile error.
- Small leftovers removed (see [maintenance](./maintenance.md)): an unused constant, a Mozilla link, three unused drawables. Mozilla CI and developer files, the benchmark module, the broken-site reporter and the What's new bookkeeping deleted (see [maintenance](./maintenance.md) and [removed](./removed.md)); this changes Gradle project setup, so the next build confirms it.

## Still to do by hand

- Delete the remote branches `upgrade-153-7` and `upgrade-153-7-cachetest` on GitHub.
- Check build 45 on a phone beyond the Google Store repro (done, passed): first run shows only the welcome and default-browser cards with the FragmentedFox fox, the tab tray tracker count matches the privacy report.
- Delete the backup branches `Stable-153.6-build43`, `NonStable-153.6-backup` and `upgrade-153-8` once 153.8 has run fine for a while.
- `Stable-Main` is already build 45. It moves again only after a later build passes a phone check and only when asked.
