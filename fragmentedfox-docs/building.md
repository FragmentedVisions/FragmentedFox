# Building

Builds run on GitHub Actions. Each workflow is started by hand: open the repository's **Actions** tab, choose the workflow, tap **Run workflow** and pick the branch.

| Workflow | File | Output |
| --- | --- | --- |
| Build FragmentedFox (Android) | `.github/workflows/build-android.yml` | `fragmentedfox-android` artifact with the APK |
| Build FragmentedFox (Linux) | `.github/workflows/build-linux.yml` | `fragmentedfox-linux-x86_64` artifact with a tarball |
| Check FragmentedFox | `.github/workflows/checks.yml` | Runs the quick guard on its own, see Checks below |
| Create Android signing key | `.github/workflows/create-signing-key.yml` | One-time job, see [signing](./signing.md) |

## Android

The job bootstraps the Android toolchain, compiles GeckoView from source on all 4 cores with debug symbols off (`--disable-debug-symbols`), WebRTC, the JPEG XL decoder, the native crash reporter and WebDriver left out (`--disable-webrtc`, `--disable-jxl`, `--disable-crashreporter`, `--disable-webdriver`) and only Fenix configured in Gradle (`--enable-android-subproject=fenix`), then builds the app with `./mach gradle fenix:assembleRelease`. The C and C++ compile output is cached between runs with ccache (saved even when a build fails), so a rerun after a small fix reuses most of it. Rust code is not cached. The toolchain download is not cached: caching the tools folder made bootstrap fail, because the Android NDK installer tried to unzip over the restored copy.

The `shrink` choice (default `on`) shrinks code and resources for a smaller app. Choose `off` to add `-PdisableOptimization` if shrinking fails. The job adds 8 GB of swap, uploads the build logs and a size breakdown of the APK, and prints disk and memory details if a step fails.

The `engine_pgo` choice (default `off`) is experimental: builds 47 and later ran with it off, and `pgo` or `pgo-lto` is left selectable if you ever want to test it. See [PGO and LTO](#pgo-and-lto) below.

Build notes:

- Full builds pass. Build 46 took about 95 minutes and build 47 about 2 hours, of which the engine took 94 minutes (a mozconfig change makes most of the compile cache miss) and the app 21 minutes. With a warm cache and no engine changes the engine compile has taken as little as 20 minutes; a cold compile takes about 87 to 97 minutes. Android lint is skipped (`-x :fenix:lintVitalRelease`); it used to take 25 minutes of the app build. The APK is signed with the release key: the `apksigner` check prints the certificate SHA-256 shown in [signing](./signing.md). Gradle output goes to `obj-android/gradle/build/mobile/android/fenix/app/outputs/apk/release/`, and only the `arm64-v8a` APK is a complete phone build, since only the arm64 engine is compiled.
- The earliest runs lost their runner without a log (about 13 minutes in with 4 jobs and debug symbols, twice, and about 26 minutes in with 2 jobs). Memory pressure during the heavy Rust compile is the likely cause. Turning debug symbols off and leaving WebRTC out fixed it, and the engine compile then finished (about 87 minutes cold). A build without WebRTC is a supported configuration, but Mozilla ships Android with WebRTC, so a new failure after an upgrade is possible.
- A cold full compile on 4 cores can approach GitHub's 6 hour job limit, so keep the compile cache.
- Mozilla's prebuilt engine (artifact builds) cannot be used: the lookup checked 150 upstream revisions and found no built Android artifacts for this base.

To install the APK on a phone, download the artifact. It always arrives as a zip, even if the file is renamed `.apk`, and Android then says "Can't install app". Rename it to `.zip`, decompress it, and open the APK inside. Android asks to allow installs from your browser or file manager the first time. Builds signed with the release key update over an installed copy.

The workflow runs on the branch you pick. Build from `NonStable--test` to test new changes. Build from `Stable-Main` only to rebuild the last known good version.

### Public releases

APKs for other people go out as GitHub Releases, so they download a plain `.apk` instead of the Actions zip. After `Stable-Main` has moved to a phone-tested build, run `Build FragmentedFox (Android)` on `Stable-Main`, then run `Publish FragmentedFox release (Android)` with that run's id and a tag such as `v153.8.0-build49`. The publish workflow refuses runs that did not succeed or were not built from `Stable-Main`, checks the APK carries the release certificate from [signing](./signing.md), and attaches the APK and its SHA-256 to a release on the build's commit, marked latest.

### JDK and Java4Shell

The Android build runs Gradle on Eclipse Temurin JDK 17.0.18+8, which Mozilla's `mach bootstrap` downloads (`JAVA_VERSION_*` in `python/mozboot/mozboot/android.py`). In November 2026 the AVX-512 Base64 decoder in OpenJDK 17.0.6 and later, 21 and 25 was reported as a remote code execution flaw (Java4Shell, CVE-2026-114938). The app is not affected (it runs on Android's runtime, not this JVM), only the build is. `build-android.yml` sets `JAVA_TOOL_OPTIONS` to `-XX:-UseBASE64Intrinsics`, which switches that decoder off for every JVM in the build; `-XX:+IgnoreUnrecognizedVMOptions` is there so a JDK that lacks the flag still starts. Every build since build 45 has run with it. Once Temurin ships a fixed 17 release, raise the three version constants in `android.py` (a Mozilla file, merged on ESR upgrades) and the flag can be removed.

## Linux desktop

The job uses a `mozconfig` with the updater, tests and debug code off, then runs `./mach build` and `./mach package`. It prints the version, vendor and name from `application.ini` as a check.

## Limits

GitHub's free runners have 4 cores, 16 GB of memory and a 6 hour job limit. A full Firefox build uses most of that, so a run can fail from time or memory limits rather than a code error. Read the failing step's log first.

## Checks

`.github/scripts/check-fork.py` is a quick guard that runs in seconds. The Android build runs it before the long compile, and the `Check FragmentedFox` workflow runs it on its own. It checks that:

- every `org.mozilla.fenix` import points at something that still exists, and every string and drawable used in code exists (this catches code that still points at something deleted, which would otherwise fail 90 minutes into a build);
- every GitHub Action in `.github` is pinned to a full commit SHA (the version is in a trailing comment), so a moved tag in someone else's repository cannot run new code in the build that holds the signing key. To update one, look up the tag's commit with `git ls-remote https://github.com/OWNER/REPO refs/tags/TAG` (an annotated tag needs its `^{}` line) and change both the SHA and the comment;
- nothing from `fragmentedfox-docs/removed.json` (the removed SDKs and features) has come back;
- the prefs in `expected-prefs.json` and the Android defaults in `expected-settings.json` and the Nimbus defaults in `expected-nimbus.json` still have the values FragmentedFox sets (an ESR upgrade can silently change them);
- cleartext traffic is still refused, DuckDuckGo is still the preferred default search engine, and the Android defaults flipped by FragmentedFox (expanded toolbar and others) have not changed back;
- string, drawable and raw resources used by the unit tests exist as well, so removing a resource from the app cannot leave a test pointing at it (the instrumentation tests in `androidTest` were deleted);
- every Glean metric and ping the app code records is defined in `metrics.yaml` and `pings.yaml`, and every `FxNimbus.features` flag exists in the FML files (these are generated classes, so a metric or flag removed while code still uses it only fails deep in the compile);
- every activity, service, receiver and provider in the app manifest and every fragment and dialog in the navigation graphs names an `org.mozilla.fenix` class that still exists (a missing one builds fine and crashes when Android starts it);
- every top level `projectDir` in `settings.gradle` points at a folder that exists, and every `::function` reference in the app points at a function that still exists (both only failed minutes or an hour into a build before);
- the Glean pings, YAML and XML files are consistent;
- Nimbus gets no Remote Settings service and no bundled experiments, Safe Browsing stays off, query parameter stripping stays on, the Data choices screen shows only crash reports, every ping that ignores the collection setting has been reviewed (see [telemetry](./telemetry.md)), the libraries screen still gets its licence list, every translated string still exists in English, and the target SDK is the same in both places it is set (see [maintenance](./maintenance.md));
- the 23 alternative launcher aliases are still in the manifest and the install permission removal has not come back (see [known gaps](./known-gaps.md)); the dark theme is the default and the Fragmented Visions colours are applied; and no android-components module refers to a palette colour it cannot see.

The `Check FragmentedFox` workflow has options besides the guard, all started by hand:

- `run_id` (and `compare_run_id`) inspect the APK of a finished build without building anything: signature, alignment, manifest, permissions, launcher aliases, and every resource file the resource table points to. A second run id compares two builds.
- `emulator` installs both builds on an Android emulator to see the exact install error.
- `traffic_run_id` runs the build from that run on an Android emulator for about six minutes (one minute of the emulator alone, then a fresh start, a page load and the app in the background) and records every server it contacts. The report lists hosts the app contacted that the bare emulator did not, and fails if one of them is on the forbidden list in `expected-hosts.json` (Mozilla domains and known tracking services) and not on its allowed list. The capture shows server names and addresses only, not what was sent. It needs an emulator that can run arm64 apps and stops early if it cannot. It was run three times on build 28 and the capture was blind each time: it recorded only the emulator's own start-up traffic and nothing after the app started, not even the page the script opens, so it has not shown what the app contacts. The report fails in that case. The cause is not found; the recorder may stop early (its last packet came 130 seconds in, on a run of 364 seconds). The first run passed before that check existed, so disregard it.
- `backup_key` exports an encrypted backup of the signing key, see [signing](./signing.md).

The scripts in `.github/scripts` that rewrite Mozilla's files are meant to be run again after an upgrade: `make-android-icons.py` (logo and picker icons) and `make-android-colors.py` (the Fragmented Visions palette).

`check-baseline.txt` lists older findings that are false alarms (generated code and other modules), so only new problems fail. Run `python3 .github/scripts/check-fork.py` locally before pushing. After adding a deliberate change, add its entry to the matching JSON file.

## Size analysis

Every Android build also runs `.github/scripts/size-analysis.py` (it runs from both branches) and uploads `size-analysis.txt` as the `size-analysis` artifact. It lists the APK by folder and file, the engine's built-in JavaScript (`omni.ja`) by folder, app code by package, and the largest compiled symbols in `libxul.so` and `libmegazord.so` grouped by namespace. Use it to pick what to trim. The step never fails the build.

In the last report that was read (from before the latest removals), the arm64 app's compressed parts add up to roughly 98 MB: native libraries about 73 MB, built-in assets about 12 MB, app code about 8 MB and resources about 4 MB. The engine library `libxul.so` is 143.6 MB uncompressed and the Rust services library `libmegazord.so` is 21 MB, both unchanged by the app removals. The built-in JavaScript is about 36 MB uncompressed, of which DevTools is 5.8 MB, the PDF viewer 4.8 MB and the remote automation agent 2 MB (left out since `--disable-webdriver`, not in that report yet). App code was about 1.2 MB (6%) smaller after the SDK removals. The biggest size cuts would come from the engine, not the app.

## Speed and size options checked

Read from the build files, not measured on a phone.

- Already on: R8 code shrinking and resource shrinking in release (only `-PdisableOptimization` turns them off), English and Spanish strings (`fragmentedfox.locales`, default `en,es`), one APK per ABI, WebRTC, the JPEG XL decoder, the native crash reporter and WebDriver compiled out, no debug symbols. The engine also builds in release mode without asking for it: `--enable-release` defaults on because `config/milestone.txt` is a release number (153.8.0), so identical code folding, `-ffunction-sections` and `--gc-sections` are on and the C++ and Rust optimization levels (`-O2`, opt-level 2) match Mozilla's.
- No baseline profile. The `profileinstaller` library is included and `build.gradle` can take a profile through `-PbaselineProfilePath`, but no profile file exists in the repository, so Android compiles the app's hot paths after install. Making one needs a macrobenchmark run on a device or emulator, which the workflow does not have. Expected gain is modest and mostly on first launches after an install or update. Not done.
- By default the engine builds with `--enable-optimize` only. Mozilla's own builds add profile-guided optimization (PGO) and cross-language link-time optimization (LTO); the `engine_pgo` choice tries both, see [PGO and LTO](#pgo-and-lto). LTO can be turned on with `ac_add_options --enable-lto=cross` (thin LTO for C++ and Rust together); in `build/moz.configure/lto-pgo.configure` plain `--enable-lto` or `cross` picks thin LTO with clang. The cost is a longer and more memory-hungry link of `libxul.so` on the 355-minute runner. Off by default until a `pgo-lto` build has been checked on a phone.
- Engine features checked and left in, from reading `toolkit/moz.configure`, `mobile/android/installer/package-manifest.in` and Mozilla's Android build configs on 153.8.0: RLBox wasm sandboxing of graphite, ogg, hunspell, expat, woff2 and soundtouch (`--without-wasm-sandboxed-libraries` would be a little faster and smaller but removes a security boundary); printing and Save as PDF (Fenix menu items need them) and the Web Speech API (sites get speech synthesis through Android text-to-speech); HLS through ExoPlayer (`MOZ_ANDROID_HLS_SUPPORT`, needed by sites that stream HLS without MSE); DevTools (Android already packages only the server); GeckoView "lite" mode (it only changes how Glean is packaged). The native crash reporter and WebDriver, first reviewed here, are now off (see [defaults](./defaults.md)).

## PGO and LTO

Profile-guided optimization (PGO) means the compiler is told which code a real browser session runs most, so it makes that code faster and keeps rarely used code small. The profile comes from a recording Mozilla makes for each Android release by running a trained-up build in an emulator (start-up and page loads such as Speedometer). Link-time optimization (LTO) lets the compiler optimize across the whole engine, C++ and Rust together, when the final `libxul.so` is linked. Mozilla ships its Android engine with both, plus a recorded file order for the built-in JavaScript archive (`--with-pgo-jarlog`) so start-up reads it in one pass.

The Android workflow's `engine_pgo` choice:

- `off` (default): the engine builds as before.
- `pgo`: downloads Mozilla's profile and adds `--enable-profile-use=cross`, `--with-pgo-profile-path` and `--with-pgo-jarlog`.
- `pgo-lto`: the same plus `--enable-lto=cross`. This matches Mozilla's own Android builds (`build/mozconfig.common`).

Where the profile comes from: Mozilla does not build Android on ESR branches at all (`target_tasks_mozilla_esr` in `taskcluster/gecko_taskgraph/target_tasks.py` skips every Android task), so there is no profile for 153.8.0esr. The workflow uses the profile from the last Android release of the same major version, `FIREFOX-ANDROID_153_0_4_RELEASE` (variable `PGO_PROFILE_TAG` in the workflow). It looks the tag up in Mozilla's public Git repository and fetches `profdata.tar.xz` (holding `merged.profdata` and `en-US.log`) from Mozilla's Taskcluster index (`gecko.v2.mozilla-release.shippable.revision.<revision>.mobile.android-aarch64-profile`), trying the Git commit and then the Mercurial revision. Taskcluster keeps release artifacts for about a year, so this profile will expire. Taskcluster and hg.mozilla.org are not reachable from cloud Claude sessions, so this has only been checked from the source, not by downloading.

ESR 153.8 has months of security fixes on top of 153.0.4 and FragmentedFox leaves out WebRTC, JPEG XL, the crash reporter and WebDriver, so part of the profile will not match. The compiler skips functions whose code changed (a warning, not an error) and builds them as it would without PGO. The workflow's "PGO profile match" step counts those warnings.

For PGO builds the workflow also switches Rust to the version Mozilla uses for Android (read from `taskcluster/kinds/toolchain/rust.yml` by `.github/scripts/android-rust-version.py`, 1.94.1 on 153.8). Cross-language PGO and LTO need Rust's LLVM to match the bootstrapped clang; the newest stable Rust that bootstrap installs otherwise can use a newer LLVM and break the link. PGO builds keep their own compile cache (`ccache-pgo-android-` and `ccache-pgo-lto-android-`), so the first one compiles everything from scratch and does not disturb the normal cache.

Never run with `pgo` or `pgo-lto` yet. Things to check on the first run:

- The download step finds the profile. If both index lookups fail, the profile has expired or is filed under another name; run with `off`.
- The Rust step prints Rust 1.94.1 and an LLVM major version equal to clang's, and `llvm-profdata` can read the profile.
- The engine compile and link. A cold compile took about 87 to 97 minutes without PGO. PGO adds some compile time; LTO adds a long, memory-hungry link of `libxul.so`, which may run out of memory or time on the 4-core runner with 16 GB and 8 GB swap. If `pgo-lto` fails that way, try `pgo` alone.
- The match counts. A few hundred mismatched functions is expected; if almost every file reports out-of-date data, the gain will be small.
- On the phone: everything works as before, then compare start-up time and a benchmark (for example Speedometer 3) against an `off` build on the same phone. Note the size of `libxul.so` in the size report: PGO usually makes it a little smaller, LTO can change it either way.

Only once a `pgo` or `pgo-lto` build has been checked on a phone should it become the default.
