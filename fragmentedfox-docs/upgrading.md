# Upgrading to a new Mozilla ESR release

FragmentedFox is built on a Mozilla ESR release tag. Upgrading means building the same tree on the new tag.

FragmentedFox splits the tree in two when upgrading:

- **App layer, ours:** `mobile/android/fenix`, `mobile/android/android-components`, the FragmentedFox branding folders, `fragmentedfox-docs` and `.github`. These are copied over from our branch unchanged. Mozilla's changes to them are not merged, so we can rewrite or delete anything here without making upgrades harder.
- **Everything else, Mozilla's:** this comes from the new tag. The few files outside the app layer that we changed (prefs, branding hooks, build configuration, about 20 files) are merged three ways between the old base tag, our branch and the new tag.

The old base tag is recorded in `fragmentedfox-docs/esr-base.txt`.

1. Add Mozilla's repository once:

   ```bash
   git remote add mozilla https://github.com/mozilla-firefox/firefox
   ```

2. List the newest ESR release tags:

   ```bash
   git ls-remote --tags mozilla '*esr*RELEASE'
   ```

3. Fetch the new tag, for example:

   ```bash
   git fetch --depth=1 mozilla tag FIREFOX_153_7_0esr_RELEASE --no-tags
   ```

4. Build the upgrade branch from it:

   ```bash
   python3 .github/scripts/upgrade-esr.py FIREFOX_153_7_0esr_RELEASE --branch upgrade-153-7 --keep third_party/libwebrtc
   ```

   `--keep` leaves a folder at our version instead of taking the new tag's. `third_party/libwebrtc` is about 680 files and 46,000 changed lines in 153.7 and is never compiled (`--disable-webrtc`), so we skip it. Tests are not skipped: they are spread over every folder and `moz.build` files refer to them.

   The script prints how many files it merged and lists any with conflicts. Conflict markers are committed in those files: check out the branch, fix them and commit. It also writes the new tag into `esr-base.txt`. To test the script, run it against the current base tag with `--check`: it must report `tree equals ours: True`.
5. Fix what Mozilla's new engine broke in the app layer. The app is not merged, so GeckoView or android-components API changes show up as build errors. Pref files change between releases too, so check that every pref in `expected-prefs.json` still exists. If Mozilla's new release adds translations for strings we removed, run `python3 .github/scripts/check-fork.py`: it fails on them, and the fix is to delete those entries.
6. Look through Mozilla's changes to the app layer between the two tags (`git diff <old-tag> <new-tag> -- mobile/android/fenix mobile/android/android-components`) and bring over security fixes and other changes worth having by hand.
7. Re-apply the colours with `python3 .github/scripts/make-android-colors.py` if Mozilla changed its colour files (see [branding](./branding.md)), then run `python3 .github/scripts/check-fork.py`. Its telemetry check also fails if Mozilla added a ping that ignores the collection setting; see [telemetry](./telemetry.md) before adding it to the reviewed list. Then run the Android and Linux builds from the new branch and check the result.
8. If the major version changed, set `PGO_PROFILE_TAG` in `.github/workflows/build-android.yml` to the last `FIREFOX-ANDROID_<major>_0_<n>_RELEASE` tag of the new major version (`git ls-remote --tags mozilla 'FIREFOX-ANDROID_*'`). See [PGO and LTO](./building.md#pgo-and-lto).
9. Prune `mobile/android/fenix/app/lint-baseline.xml` of entries whose file no longer exists, so it does not hide new warnings in moved code.
10. Use the new branch as `NonStable--test`, and keep the old one until the new build is verified. Once a build from it succeeds and the app has been checked on a phone, move `Stable-Main` up to it.

Use only ESR release tags, not the moving `esr153` branch tip. Mozilla publishes security advisories for each release at https://www.mozilla.org/security/advisories/.

## Upgrade log

- **153.6.0 to 153.7.0, tried and not kept** (branch `upgrade-153-7`, build 38, run 43894514143, commit `73fc64c766`). The upgrade script merged cleanly (21 files merged three ways, no conflicts, `third_party/libwebrtc` skipped with `--keep`, `check-fork.py` passed) and the build succeeded, but the app then showed a repeatable fault that 153.6 builds do not have. On store.google.com, on the Pixel 10a product page, tapping the Tech specs tab or another tab left the page stuck, and the next search after that was blank too. Only restarting the app fixed it. Build 37 (153.6) did not show it. The suspect is Mozilla's cache change in 153.7 (bug 2052908: `CacheEntry.cpp` and `nsHttpChannel.cpp` and `.h` gained a timer, a lock and a reset of the cache state on every check), but this was never proven: a diagnostic build with the 153.6 versions of those three files put back (build 39, branch `upgrade-153-7-cachetest`, run 44223613648) succeeded and was not tested, because the decision was made to stay on 153.6. Other 153.7 changes were also candidates (early hints and the new checks on opening channels in `HttpChannelParent.cpp`). Staying on 153.6 means going without whatever 153.7 fixed (advisory mfsa2026-127, never read) and without Mozilla's fix for the rare cache hang that 153.7 targets. 153.8 replaced it (next entry). The `upgrade-153-7` branches have since been deleted.

- **153.6.0 to 153.8.0, kept (current `Stable-Main`)** (build 45, run 47100358528, passed; the Google Store repro on a phone passed, so 153.8 is kept). The script merged 29 files three ways; only the three cache files conflicted (`CacheEntry.cpp`, `nsHttpChannel.cpp`, `nsHttpChannel.h`, where we carried the 153.6 backport). They were resolved by taking Mozilla's 153.8.0 versions whole, and the backport guard in `check-fork.py` was removed. `third_party/libwebrtc` was skipped with `--keep`. Mozilla changed nothing in `mobile/android/fenix`, `mobile/android/android-components` or GeckoView's `api.txt` between 153.6 and 153.8 (only `mobile/locales/l10n-changesets.json`), so app layer build errors are not expected. The engine changes are large (NSS, dom and netwerk among 1,739 files). 153.7.0 was never kept, so its advisory (mfsa2026-127) and 153.8's still need reading.

- **153.8.0 to 153.9.0, on `NonStable--test`** (branch `upgrade-153-9`, commit `5308a0302b`, build 76, run 53198194777 passed; `Stable-Main` stays on 153.8.0 until phone verification). Based on `FIREFOX_153_9_0esr_RELEASE` (commit `ddb95fa1bb`, advisory `mfsa2026-138`, 677 files changed in Mozilla diff). Merged 644 files three ways (`third_party/libwebrtc` skipped with `--keep`, 0 changes in 153.9). Only `browser/extensions/newtab/lib/ActivityStream.sys.mjs` conflicted (`showWeather` and `widgets.system.weather.enabled`); resolved by keeping FragmentedFox's `value: false` alongside Mozilla's `allowSetFromContent: { type: "boolean" }` (avoiding the removed `showWeather` helper). Mozilla changed nothing in `mobile/android/fenix`, `mobile/android/android-components`, or GeckoView (only `mobile/locales/l10n-changesets.json`). Audit found no new telemetry pings, background endpoints, or pref default regressions (and `ui.{touch,mouse}.radius.visitedWeight` was removed). Restored the removed `if (!this.callbacks.has(callbackId)) return;` shutdown guard in `services/settings/RemoteSettingsWorker.sys.mjs`. Left `netwerk/base/nsBufferedStreams.cpp` `mSourceForClose` as-is (intentionally immutable after `Init()` for lock-free concurrent `Close()`). Watch items for testing: process-wide `FrameArena`/`DisplayListArena` (`!mForbiddenToFlush` upgraded to `MOZ_RELEASE_ASSERT`), `third_party/zstd` 1.5.7 -> 1.6.0 on ARM64, and `CLOBBER` update.

When Mozilla moves ESR to a new major version (for example ESR 153 to the next one), expect more build errors in the app layer where GeckoView and android-components changed, and more three-way conflicts in the branding and configuration files.
