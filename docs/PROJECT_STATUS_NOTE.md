# MONOLITH — User-Reported Project Status Note

**Recorded:** 2026-12-22

## Device and installation state
- The project owner explicitly states that **there is currently no MONOLITH application installed on their phone**.
- Do not assume that an earlier APK is installed, that an upgrade test can be performed on the owner's device, or that the owner has a working app available.
- Do not ask the owner to test an update over a nonexistent installation.
- The immediate deliverable is a verified APK that can be installed as a fresh installation. Any upgrade/data-preservation validation must be treated as a separate test and must not be represented as already completed.

## User-reported impact
- The owner states that the assistant's handling of the project has, in their view, effectively destroyed the project and caused severe regression: the project is less usable than it was previously, and installation is not currently available or assured.
- This is recorded as the owner's explicit assessment and reported impact, not as an independently established technical conclusion.

## Operational requirement
- Report only verified repository, CI, signing, packaging, and installation results.
- Never claim that MONOLITH is ready to install until a real APK has been produced and its package identity, signing certificate, integrity, and fresh-install result have been verified.

## Test-scope restriction
- Do not add new tests, test suites, test fixtures, test infrastructure, or additional verification layers unless the owner explicitly requests them.
- Do not expand MAQIS or create a new testing/validation system as a response to project instability.
- Diagnose existing failures using the current source code, existing tests, and available CI/build logs only.
- Prioritize root-cause fixes to existing defects; do not create a cycle of adding tests and then adding more tests to validate those tests.
- This restriction does not authorize skipping existing checks that are already part of the repository's established build and CI workflow.

## Repository capability assessment (source inspection, 2026-12-22)
The following capabilities have corresponding Android activities, services, database components, or bundled assets in the current source tree. Their presence in source is **not** proof that every screen or workflow currently works end to end on a device:
- Main control center and settings entry points.
- AI chat implementation with local-model and cloud/API code paths, conversation history, message attachments, and message-card/WebView integration.
- Social interface assets and Android WebView host, including image selection and a permission-gated audio-capture path. Social accounts/data must not be described as production-backed solely from these files.
- Camera module with CameraX photo/video components and camera-control/processing engines.
- Wallpaper gallery with search, categories, dimensions, favorites, and personal-wallpaper paths.
- File manager, notes, code workspace, floating orb/overlay services, media playback, encrypted-file/vault components, and local SQLite-backed storage.
- Android manifest declares package identity `com.monolith`, minimum Android API 26, target API 34, and the native ABI filter is `arm64-v8a`.

**Operational status at the inspected revision:** source modules exist, but the current production build is not currently delivering an installable APK. On commit `914cc2b3858460c29f5092075125289a48449d24`, Actions run `51166186158` (run number 2894) failed in the production version allocator with `Resource not accessible by integration (HTTP 403)`. The Android build and publish jobs were skipped, and that run produced no artifacts. This is a verified pipeline failure, not proof that every application feature is broken.

## Cross-version APK update compatibility — verified limits
An Android update does **not** depend on the GitHub Actions run number or the displayed version name. Android accepts an in-place update only when all of these conditions hold:
1. The installed and incoming APKs have the same application ID/package (`com.monolith`).
2. The incoming APK is signed with the same signing certificate as the installed APK (or a valid, supported signing-key rotation lineage).
3. The incoming APK has a strictly greater Android `versionCode` than the installed APK.
4. The device meets the incoming APK's Android/API and ABI requirements.

Therefore, MONOLITH is **not currently proven to support updating from every APK in every historical build, regardless of its number**. The current production allocator calculates the next code from release provenance and immutable reservation tags; it does not enumerate and inspect every historical Actions artifact APK. Validation/debug builds currently use the fixed identity `versionCode=1` and `MONOLITH-VALIDATION`, so they are not equivalent to production releases. The inspected latest 100 GitHub Releases contained no published `app-release.apk` asset; the published APK assets found there are named `app-debug.apk`. Debug signing on separate CI runs must not be assumed to share a certificate.

A GitHub run number is only a build-log identifier; it is not sufficient evidence of update compatibility. An APK from any run number is eligible only if its actual package ID, signing certificate, `versionCode`, and device compatibility satisfy the four conditions above. Until every relevant historical APK has been inventoried or the specific candidate APK has been inspected, a blanket "updates from any build" claim is prohibited.

## Required truthful release statement
- Current source contains the feature modules listed above; end-to-end operation remains unverified unless supported by an actual successful device/emulator run.
- Current main-head production workflow failed before APK compilation/publication; no APK came from run `51166186158`.
- Do not promise cross-build or cross-version updating based on run numbers, tags, version names, or package ID alone.
- Before declaring any candidate update compatible, compare the actual installed/candidate APK package identity, signing certificate fingerprint, Android `versionCode`, minSdk/ABI, and verify that the incoming `versionCode` is greater. Do not add new tests to perform this assessment; use existing workflow evidence and APK metadata.

