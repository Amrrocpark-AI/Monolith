# MONOLITH Quality and Regression Prevention Policy

**Status:** Engineering policy  
**Applies to:** Every feature, module, workflow, release, and maintenance change in MONOLITH.

## 1. Non-regression is a release requirement

A feature that has been implemented and verified is considered accepted behavior. Later work must preserve that behavior unless an explicitly approved change request replaces it.

- Do not reopen or redesign an accepted feature merely because an unrelated workflow or test fails.
- Reopen an accepted feature only when reproducible evidence demonstrates a defect, a security issue, or an explicitly approved requirement change.
- Record the evidence, affected scope, root cause, and intended correction before changing accepted behavior.

## 2. Establish a known-good baseline before editing

Before every change:

1. Identify the exact base commit and inspect the current source files and their blob SHAs.
2. Identify the latest relevant known-good commit or release; do not assume the newest commit is the best baseline.
3. Review the affected feature's tests, dependencies, callers, data contracts, and runtime behavior.
4. State the smallest intended change and list what must remain unchanged.
5. Keep unrelated fixes out of the same change.

Historical CI failures must not automatically be treated as proof that an APK was unusable. Build/test status, successful installation, successful in-place upgrade, signing compatibility, and data preservation are separate facts and must be recorded separately.

## 3. Protect accepted behavior with regression tests

Every accepted critical feature should have repeatable automated coverage that captures its externally observable behavior.

- Add or retain regression tests for the bug being fixed.
- Keep tests for already accepted behavior when changing shared code or dependencies.
- Prefer behavior-level tests over tests that merely assert implementation details.
- For visual/WebView features, verify actual rendered output and meaningful content, not only that a page loaded or a canvas object exists.
- For data and upgrade paths, verify reads, writes, schema migration, and preservation of existing data.
- For release paths, verify application identity, version monotonicity, signing-certificate continuity, installation over a prior version, and data preservation.

A test must fail when the protected behavior regresses. A test that cannot detect the known failure is not adequate protection.

## 4. Isolate failures and changes

Classify each failure by its actual subsystem (for example: UI/rendering, flags, database, Android instrumentation, signing, versioning, packaging, or emulator infrastructure).

- Do not attribute a failure to a feature without a failing assertion or reproducible evidence tied to that feature.
- Do not modify unrelated modules to make a failing workflow appear green.
- Keep fixes minimal in scope but complete at the root cause.
- Shared utilities require impact analysis because one change can affect multiple accepted features.

## 5. Required verification before declaring completion

A change is not complete merely because code was committed or an APK was produced.

The author must report:

- Exact commit SHA and changed paths.
- Tests executed and their results.
- Relevant regression tests and what behavior they protect.
- Any tests not run, blocked, flaky, or inconclusive.
- For Android upgrades: source and candidate APK identities, signing-certificate comparison, actual in-place installation result, and data-preservation result.

Never claim a build, test, upgrade, or release succeeded without corresponding evidence. A green CI run is useful evidence, but it does not replace an actual upgrade test when upgrade compatibility is the requirement.

## 6. Change control for accepted features

Any change that can affect an accepted feature must identify that feature in its impact analysis and run its protection tests. If a required test fails, the change must not be treated as release-ready until the failure is explained and resolved or explicitly accepted with documented risk.

Changes must be reviewed against both:
- the immediate parent commit, to understand what changed; and
- the known-good baseline, to detect regressions introduced since the accepted behavior.

Do not silently update the baseline to a regressed commit.

## 7. Definition of done

A change is complete only when all of the following are true:

1. The root cause is understood and addressed, not hidden by a workaround.
2. The intended behavior is verified.
3. Existing accepted behavior in the affected dependency surface remains verified.
4. No unrelated behavior or data contract was changed.
5. Test evidence and remaining limitations are documented.
6. The change is isolated on a reviewable branch until approved for integration.

**Engineering principle:** MONOLITH must become more reliable with every accepted change. Completing a feature is not permission to forget it; it creates an obligation to protect it.

## 8. Distribution scope and release authorization

The current project phase is **GitHub-only engineering preparation**. The objective is to make MONOLITH technically ready for a possible future distribution through Google Play or another platform; readiness work does not authorize an actual publication.

- Use GitHub branches, pull requests, Actions, versioned source, and release artifacts as the current engineering workspace and evidence trail.
- Do not publish, submit, upload, or distribute MONOLITH through Google Play or any other external app store or distribution platform during this phase.
- Do not create a public production release or trigger an external distribution/publishing workflow unless the owner explicitly requests that action.
- Do not merge a development branch into `main` without the owner's explicit authorization.
- Continue implementation, code review, CI validation, signing-configuration checks, upgrade-compatibility tests, and documentation on the designated development branch without asking for separate approval for each ordinary engineering step.
- Treat future store-readiness checks (packaging, signing, versioning, privacy/compliance documentation, and platform requirements) as preparation only. Passing them must never be described as store approval or publication.
- Any later transition from GitHub-only preparation to external distribution requires a separate, explicit decision by the owner.

**Current boundary:** Prepare professionally; keep the work on GitHub; do not publish.
