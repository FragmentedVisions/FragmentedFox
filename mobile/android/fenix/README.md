# FragmentedFox for Android

This folder is FragmentedFox's own Android app, based on Mozilla's Fenix. It is not merged with Mozilla's changes on upgrades, so it can be changed or deleted freely.

- Builds run on GitHub Actions (`.github/workflows/build-android.yml`), not locally. See [the docs index](../../../fragmentedfox-docs/README.md) and [build status](../../../fragmentedfox-docs/status.md).
- What differs from Mozilla's app: [changes](../../../fragmentedfox-docs/changes.md), [defaults](../../../fragmentedfox-docs/defaults.md), [removed](../../../fragmentedfox-docs/removed.md).
- Before pushing, run `python3 .github/scripts/check-fork.py` from the repository root.

Source files are under the Mozilla Public License 2.0; see the top-level `LICENSE`.
