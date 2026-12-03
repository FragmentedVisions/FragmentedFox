# Build status

What has been built, checked on a phone, and what is waiting. Update this page whenever a build runs or `Stable-Main` moves; the README and the other pages link here instead of repeating build numbers.

## Branches

| Branch | Purpose |
| --- | --- |
| `Stable-Main` | The default branch. Only moves forward after a `NonStable--test` build succeeds and the app has been checked on a phone, and only when the owner says so. Currently the state of build 45 (ESR 153.8.0, commit `5af6a152c5`, Android build run 47100358528); later commits on it are documentation only. The previous Stable-Main (build 43, ESR 153.6) is kept as branch `Stable-153.6-build43`. |
| `NonStable--test` | Where all work happens and builds are started from. |

`Stable-Main` and `NonStable--test` are on ESR 153.6.0. An upgrade to 153.7.0 was tried (build 38) and dropped. An upgrade to 153.8.0 is prepared on the branch `upgrade-153-8` and is waiting for a build and the Google Store repro; see [upgrading](./upgrading.md).

## Builds

| Build | Run | Commit | Result |
| --- | --- | --- | --- |
| 37 | 43492714687 | `cbd89e5d79` | Passed, installed and checked on a phone. Was `Stable-Main` until build 43. Known minor bug: see [known gaps](./known-gaps.md). |
| 38 | 43894514143 | `73fc64c766` | ESR 153.7.0 upgrade. Built, but dropped (pages got stuck after a Google Store tab change). |
| 40 | 44285769439 | `2c79351500` | ESR 153.6 with Safe Browsing off, no look-ahead connections, no DNS prefetch, no battery API and the Base64 fixes. Passed; waiting for a phone check. |
| 41 | 44304046692 | `9be010b72a` | Adds the Terms of Use prompt removal, a two-part backport of Mozilla's cache fix (bug 2052908), removal of the first-run "Manage settings" dialog, unused Glean metrics and baseline entries, and GitHub Actions pinned to commit SHAs. Passed. The Google Store repro on a phone is the check for the cache backport. |
| 42 | 44364545520 | `350c23a9bf` | Failed twice (two attempts) in "Build the app" after about 47 minutes: "The hosted runner lost communication with the server", with no logs kept. The engine step passed both times. The commit only deletes code, so it is likely memory starvation on the runner, not a compile error. The workflow now caps Gradle workers and the Kotlin daemon and prints memory every minute. |
| 43 | 44507615003 | `f4eee4d61f` | Passed, with Gradle capped at 3 workers and the Kotlin daemon at 3 GB. Contains everything listed under builds 40 and 41 plus the Lens and Labs removal, the Actions upgrades, the catalog cleanup, the IP Protection removal, the blank OHTTP URLs, Wi-Fi tickle off and the intermediate certificate preload off. This is `Stable-Main`. |
| 44 | 46192706217 | `af3589c817` | Passed. Adds the JPEG XL decoder left out of the engine, the tracker count fix, the FragmentedFox fox on the welcome card, and the deleted onboarding cards, toolbar choice store and continuous onboarding. Waiting for a phone check. |
| 45 | 47100358528 | `5af6a152c5` | ESR 153.8.0 on branch `upgrade-153-8`, with Mozilla's own cache fix instead of our backport. Passed on the second attempt (the first failed resolving a Gradle plugin, a transient fault). The Google Store repro on a phone passed: the hang is gone. |

## On `NonStable--test` but not built yet

- Small leftovers removed (see [maintenance](./maintenance.md)): an unused constant, a Mozilla link, three unused drawables.

## Still to do by hand

- Delete the remote branches `upgrade-153-7` and `upgrade-153-7-cachetest` on GitHub.
- Check the cache backport with the Google Store repro on a phone (build 44 is still on 153.6 with our backport).
- Build 45 (153.8) passed the Google Store repro, so 153.8 is kept. Next: make `upgrade-153-8` the new `NonStable--test`, then build and check it before `Stable-Main` moves.
- Check build 44 on a phone: first run shows only the welcome and default-browser cards with the FragmentedFox fox, the tab tray tracker count matches the privacy report, and JPEG XL images behave as before (the decoder was already off).
- Move `Stable-Main` to build 44 only after that check and only when asked.
