
# MONOLITH — Permanent Engineering Context

> This file is the persistent source of truth for project decisions, engineering state, verified evidence, and continuation instructions.
> Update it after every meaningful change. Never replace verified facts with assumptions.

## 1. Project Mission

MONOLITH is intended to become a high-quality Android application with:
- One unified product experience across weak, medium, and powerful Android devices.
- No feature removal, hidden functionality, or degraded alternative interface based on device class.
- Responsive layouts are allowed, but the product identity and full functionality must remain.
- Internal optimization must focus on memory, CPU, rendering, caching, asynchronous work, asset loading, data integrity, and responsiveness.
- Compatibility claims must be supported by actual tests. Never claim support for every Android device without evidence.

## 2. User Workflow — Mandatory

The project owner has zero programming experience.

Therefore:
- Give exactly one implementation step at a time.
- Prefer complete old-code / complete replacement-code instructions.
- Show the exact file, exact line range, and direct GitHub link.
- Fetch the actual current file and SHA immediately before every proposed edit.
- Never ask the owner to search manually for functions, variables, or code fragments.
- Never say "put this in the appropriate place".
- Wait for the owner's "تم تحقق" before proceeding.
- After confirmation, fetch the file again and verify the actual change and new SHA.
- Never claim a change, build, test, installation, or release succeeded without evidence.
- Do not change unrelated files or expand the current task without justification.

## 3. Android Device and Compatibility Facts

Previously confirmed test device:
- Device: Xiaomi Redmi 14C
- Model: 2409BRN2CY
- RAM: 4 GB
- Processor: MediaTek Helio G81-Ultra
- Android: 14
- HyperOS: 1.0.7.0
- Storage: approximately 128 GB

Important:
- Do not confuse this device with Redmi Note 14.
- The application must preserve the same complete feature set on weak, medium, and powerful devices.
- Do not promise equal performance on devices with different hardware.
- Previously inspected APK metadata:
  - Application ID: com.monolith
  - minSdk: 26 (Android 8.0)
  - targetSdk: 34
  - Native ABI observed: arm64-v8a only
- 32-bit-only devices are not covered by the observed APK ABI.
- Do not change ABI configuration without inspecting native dependencies and testing the result.

## 4. Architecture and Quality Principles

- Separate responsibilities and keep component boundaries explicit.
- Avoid temporary patches and tightly coupled components.
- Protect user data and preserve data across application updates.
- Treat performance, security, accessibility, maintainability, and compatibility as engineering requirements.
- Preserve the complete product experience while optimizing implementation.
- Every new subsystem must have explicit inputs, outputs, failure behavior, and test coverage.
- Arabic labels and references must be meaningful and verified against the actual application, not blindly copied from previews or reference interfaces.

## 5. Stability and Recovery Policy

The following concepts must remain separate:

1. Last known buildable source.
2. Last APK that passed structural validation.
3. Last APK that passed actual installation.
4. Last APK that passed update-over-previous-version testing.
5. Last application version that passed runtime and required functional tests.
6. Last proven stable release.

Build success alone does not establish stability.

A release must not be called stable unless required installation, update, launch, data-preservation, and functional tests have actually passed.

Keep a recoverable source checkpoint separate from a proven stable release.

Recovery must eventually be tested, including application data and signing configuration.

Never delete or overwrite the last proven stable reference without an independently verified replacement.

## 6. Test Classification

Every test result must be classified as one of:

- PASS: test actually ran and passed.
- PRODUCT_FAILURE: application or APK behavior failed.
- TEST_ENVIRONMENT_FAILURE: test infrastructure failed before a valid product test.
- BLOCKED: required dependency or prerequisite prevented the test.
- NOT_RUN: test was not executed.
- INCONCLUSIVE: evidence is insufficient to decide.

A failed emulator startup is not proof that the APK is invalid.

A successful APK build is not proof that Android can install or update it.

## 7. Build and Installation Pipeline

The pipeline should ultimately validate:

- Source integrity.
- Reproducible and traceable build inputs.
- APK existence and non-zero size.
- APK package identity.
- Minimum Android version.
- Native library presence and ABI compatibility.
- APK signature and signing certificate continuity.
- APK alignment.
- Version code progression.
- Installation on a real Android test environment.
- Update installation over the previous version.
- Preservation of application-private data.
- Application launch and runtime health.
- Required functional tests.
- Release gate and evidence retention.

The release must fail when a mandatory product test fails.

An infrastructure failure must be reported distinctly and must not be misrepresented as an APK failure.

## 8. Diagnostics and Reports

The quality system should produce structured, retained evidence.

Planned outputs:
- report.md
- report.json
- diagnostics.zip
- Optional HTML report.

Reports should contain:
- Stable error code.
- Pipeline phase.
- Failure category.
- Relevant logs and evidence.
- Confidence level.
- Tests not executed.
- Corrective action.
- Source commit and APK SHA-256 where available.

Diagnostics must also be collected when the emulator fails before the test script starts.

Never expose signing passwords, keystore contents, tokens, or other secrets in logs or artifacts.

## 9. Security Requirements

- Use least-privilege GitHub Actions permissions.
- Give write permissions only to jobs that need them.
- Protect signing secrets.
- Pin third-party GitHub Actions to verified full commit SHAs as a hardening task.
- Never print secrets.
- Never publish an APK before mandatory release gates pass.

## 10. Verified Repository State — 2026-11-30

Repository:
https://github.com/Amrrocpark-AI/Monolith

Primary branch: main

### Recovery checkpoint

Branch:
safety/pre-quality-system-20261130

Verified branch head:
4976c3ffb475d73465f21b153618cb3dc8ef53c0

This is a source recovery checkpoint, NOT a proven stable release.

The checkpoint was verified to exist and point to the stated commit.

### Build workflow

File:
.github/workflows/build.yml

Latest inspected file SHA:
a11a543a642b3ebc98015f1e60113008416c254a

Direct link:
https://github.com/Amrrocpark-AI/Monolith/blob/main/.github/workflows/build.yml

The workflow currently:
- Builds assembleDebug.
- Validates APK alignment and signature.
- Checks package ID, minimum SDK, ABI, and native libraries.
- Attempts to install the previous published APK.
- Attempts an update installation using adb install -r.
- Checks version progression and signing certificate continuity.
- Checks preservation of a private application data marker.
- Collects emulator failure diagnostics outside the emulator action.
- Uploads installation diagnostics on failure.
- Publishes a release only after preceding steps succeed.

The diagnostics collection step was added after the emulator failed before its script could execute.

### Current diagnostic change

The workflow contains:
- Collect Emulator Failure Diagnostics
- Upload Installation Diagnostics

The diagnostic collector attempts to capture:
- Runner date and operating system.
- Kernel information.
- Disk and memory status.
- CPU count.
- ADB version and connected devices.
- Emulator and QEMU processes.
- Emulator version.
- Available AVD logs and configuration.
- ADB logcat output.

This modification has been inspected on main at the SHA above.

It has NOT yet been proven by a subsequent successful workflow run.

## 11. Historical Build Evidence

### Build #1880

Run ID:
46441329020

Commit:
198a3e65901e0dc4796252e67b6df1a107e3f573

Observed results:
- Build succeeded.
- APK validation passed.
- V2 signature verification passed.
- Alignment passed.

APK size:
43,517,366 bytes

APK SHA-256:
810fe11e09d654fdebbf2d3ef2b1b7b2602fed9bc00308d5b35bd1bf6df31a9c

Signing certificate SHA-256:
c46d266242d68dc12282d05f0d5242291b809e2a997d3507665926348fbb9cf6

The same signing certificate fingerprint was observed in build #1874.

A physical phone previously displayed the Arabic installation error:
"الحزمة تبدو غير صالحة"

The exact root cause was not established.

### Build #1881

Run ID:
46447067960

Commit:
4976c3ffb475d73465f21b153618cb3dc8ef53c0

Job ID:
141947217460

Observed:
- APK build succeeded.
- APK validation succeeded.
- Emulator startup failed before the test script ran.
- ADB repeatedly reported emulator-5554 not found.
- Emulator boot timed out.
- Connection to port 5554 was refused.

Therefore:
- Previous APK installation was NOT executed.
- New APK update installation was NOT executed.
- Data-preservation test was NOT executed.

Classification:
TEST_ENVIRONMENT_FAILURE

This run does not prove that the APK is invalid or that the update mechanism failed.

## 12. Known Risks and Unresolved Questions

- The original cause of emulator startup failure remains unconfirmed.
- The x86_64 emulator and ARM64-only APK test arrangement needs validation.
- The emulator must support the APK's required ABI before installation testing is considered valid.
- The physical-device installation error still needs a precise diagnosis.
- The current pipeline builds and publishes a debug APK. A separate production release build and test path is still required.
- GitHub Actions permissions currently need least-privilege review.
- Third-party Actions pinning needs a verified security-hardening pass.
- No release should be declared stable based only on the historical evidence above.

## 13. Required Continuation Procedure

Before every code change:

1. Read the actual current file from GitHub.
2. Record its current SHA.
3. Inspect surrounding code and dependencies.
4. Identify the exact problem and the evidence supporting it.
5. Provide one complete replacement step.
6. Wait for user verification.
7. Fetch the file again.
8. Verify the new content and SHA.
9. Record the change and test evidence in this file.

Do not assume a previous conversation summary is more authoritative than the actual repository.

If repository state conflicts with this document, inspect the repository and update this document with the verified facts.

## 14. Change Log

### 2026-11-30
- Confirmed recovery branch safety/pre-quality-system-20261130.
- Confirmed its head is 4976c3ffb475d73465f21b153618cb3dc8ef53c0.
- Added emulator failure diagnostics to the build workflow.
- Verified the workflow contains the diagnostic collector and artifact upload step.
- Workflow SHA after the change: a11a543a642b3ebc98015f1e60113008416c254a.
- Awaiting a new workflow run to verify diagnostic collection in practice.

## 15. Next Engineering Objective

Run the updated workflow and inspect its actual result and diagnostic artifact.

Then determine the emulator startup root cause from evidence.

Do not change emulator architecture, ABI configuration, or product code based on guesses.

After resolving the environment issue, complete real installation and update testing, then proceed to the broader quality and stability system.

## 16. Permanent Update Integrity Policy — 2026-12-21

This policy is mandatory for every future MONOLITH update. It supersedes shortcuts that weaken update safety.

### 16.1 Non-negotiable update invariants

- Keep the Android application ID permanently stable as `com.monolith`, unless a formally approved migration plan explicitly addresses installation identity and user data.
- Use one persistent production signing identity for every installable update. Never generate a random or temporary signing key for an APK presented as an upgrade.
- Never rotate, replace, regenerate, or overwrite the production keystore merely to make a build pass.
- Treat signing-certificate continuity as a release-blocking invariant. Verify the candidate APK certificate against the known installed/release identity before distributing it as an update.
- Increase `versionCode` monotonically for every distributed build. Never reuse or decrease it.
- Keep the user-facing `versionName` sequence deliberate and consistent with the product owner's convention (for example: 2.8 → 2.9 → 2.10). Do not silently substitute unrelated tag or workflow numbering.
- A candidate update must install over the previous signed version without uninstalling it.
- Verify that application-private user data survives the update. Never require uninstall/reinstall as the normal update procedure.
- A release candidate is not approved until build, signature continuity, version progression, install-over-existing, data preservation, launch, and required functional checks pass.
- Preserve the last proven stable APK and its evidence until a replacement has independently passed the required gates.

### 16.2 Forbidden patching and workarounds

The following are prohibited as ways to claim an issue fixed:

- Generating a fresh random keystore or temporary signing identity for an upgrade candidate.
- Asking the owner to uninstall the current app to bypass a signature or version conflict.
- Changing the application ID/package name to bypass installation conflicts.
- Lowering or resetting `versionCode` to force installation.
- Disabling signature, integrity, installation, data-preservation, or release checks to obtain a green workflow.
- Marking emulator/environment failures as product passes, or treating an unexecuted test as passed.
- Retrying every build failure indiscriminately; retries are limited to identified transient dependency/network failures and must preserve the original failure evidence.
- Suppressing, masking, or relabeling real errors as warnings without a documented engineering justification.
- Publishing an APK from a failed, incomplete, unverified, or mismatched workflow run.
- Calling a workaround, one-off manual operation, or temporary bypass a permanent fix.

A change that violates these rules must not be merged or released.

### 16.3 Required automated release gates

The CI pipeline must verify, and retain evidence for:

1. Exact source commit and build provenance.
2. Stable package/application identity.
3. Production signing certificate fingerprint continuity.
4. Strictly increasing versionCode and intentional versionName.
5. APK structural integrity and required native ABI/libraries.
6. Installation over the previous production APK using update semantics (without uninstall).
7. Preservation of a test marker in application-private data across the update.
8. Successful app launch and required smoke/functional tests.
9. Clear classification of PASS, PRODUCT_FAILURE, TEST_ENVIRONMENT_FAILURE, BLOCKED, NOT_RUN, or INCONCLUSIVE.
10. Publication only after every mandatory gate passes.

Where the test environment cannot validly execute a gate, the release remains blocked; the missing test must never be silently treated as success.

### 16.4 Dependency reliability

- Use the configured Gradle dependency cache and pinned toolchain.
- Retry only recognized transient repository/network failures such as HTTP 429 and selected 5xx responses, with a small bounded retry count and backoff.
- Preserve logs from every attempt.
- Fail immediately for source, compilation, configuration, test, signing, or validation errors.
- Do not claim dependency reliability is fixed solely because retries were added; verify it through subsequent workflow runs.

### 16.5 Change control

- Read the current file and SHA before each edit.
- Make the smallest root-cause correction; no unrelated cleanup.
- One implementation step at a time.
- Verify the resulting file and SHA after each edit.
- Run the relevant workflow and inspect job logs/artifacts.
- Record exact commit, run ID, artifact identity, APK SHA-256, signing fingerprint, and test outcomes.
- Never claim completion without actual evidence.

### 16.6 Current implementation status

This policy is a permanent requirement, not a claim that every gate is already implemented or passing.

As of this entry:
- A bounded retry for identified Gradle repository throttling was added to the workflow on the maintenance branch.
- That retry has not yet been proven by a subsequent successful run.
- The earlier PR build used a temporary debug signing key and is not an acceptable upgrade candidate.
- The manual release path uses repository signing secrets, but certificate equality with the owner's currently installed APK has not been proven.
- A real install-over-existing and data-preservation test has not yet passed for the current candidate.
- Therefore, no current candidate may be described as a verified safe upgrade.

