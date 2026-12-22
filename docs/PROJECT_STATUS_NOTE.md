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
