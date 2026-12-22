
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
85823c56d00608adbcb0a09f54037fe4cba40a65

Direct link:
https://github.com/Amrrocpark-AI/Monolith/blob/main/.github/workflows/build.yml

The workflow currently:
- Pull-request/manual validation builds assembleDebug with Android's standard debug signer and a fixed non-distributable validation identity.
- Production pushes allocate a unique version identity, build assembleRelease with the established production keystore, and verify its certificate fingerprint.
- Validates APK alignment, signature, package ID, minimum SDK, ABI, native libraries, metadata, and SHA-256.
- Performs clean installation and launch validation without requiring a predecessor APK.
- Direct-upgrade compatibility checks are independent and opt-in; they use only published production releases and never a previous workflow-run artifact or synthetic predecessor.
- Uploads evidence-only artifacts for PR/manual validation; APKs are packaged only after all production release gates pass.
- Publishes a versioned APK, checksum, provenance, attestation, mapping evidence, and ZIP only after preceding production steps succeed.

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

## 16. Architecture-Wide Design Gate

This is a mandatory engineering rule for every proposed feature, subsystem, workflow, and architectural change:

- Never present a software idea as excellent, complete, production-ready, or safe before evaluating it from a comprehensive system-wide perspective.
- Establish the full architectural picture before implementation: components, boundaries, dependencies, data flows, lifecycle states, failure modes, security implications, compatibility, performance, maintainability, operational behavior, and recovery paths.
- Identify assumptions, edge cases, integration risks, and data-loss risks before introducing the design.
- Do not introduce an insufficiently specified design and then conceal its structural weaknesses through a sequence of patches, exceptions, disabled checks, or environment changes.
- Prefer correcting the root cause and improving the architecture over symptom-level workarounds.
- Distinguish a deliberate diagnostic experiment from a permanent engineering solution; never describe the former as a completed fix.
- Define acceptance criteria and the evidence required to prove correctness before implementation.
- Validate the complete affected lifecycle with appropriate tests. A green CI result alone is not proof of product correctness, and a failed CI result alone is not proof of product failure.
- Do not claim quality, completeness, safety, or success without directly verified evidence.
- If the available evidence is insufficient to establish the design or root cause, stop and investigate rather than guessing or modifying unrelated components.

This design gate applies to MONOLITH as a whole, not only to its release and upgrade pipeline.

## 17. Professional Software Engineering References and Review Notes

The following recognized standards and professional engineering references are part of MONOLITH's architectural review guidance. They are reference frameworks, not certifications and not proof that the project complies with them.

### Standards and references

- **ISO/IEC 25010:2023 — Product quality model**
  https://www.iso.org/standard/78176.html
  Use its product-quality characteristics as a structured checklist when defining and evaluating quality requirements across the software lifecycle. Assess relevant qualities such as functional suitability, performance efficiency, compatibility, interaction capability, reliability, security, maintainability, and flexibility as applicable to the product and the current edition's model.

- **ISO/IEC/IEEE 42010:2022 — Architecture description**
  https://www.iso.org/standard/74393.html
  Use it as guidance for describing the system architecture clearly: stakeholders and concerns, architecture viewpoints and views, system boundaries, elements, relationships, and rationale. Architecture documentation must communicate the actual system, not an aspirational diagram disconnected from implementation.

- **ISO/IEC/IEEE 42030:2019 — Architecture evaluation**
  https://www.iso.org/standard/73436.html
  Use it to structure architecture evaluations around stakeholder concerns, fitness for purpose, quality attributes, risks, opportunities, and decision support. Record evidence and trade-offs; do not treat an informal review as a formal conformance assessment.

- **ISO/IEC/IEEE 42020:2019 — Architecture processes**
  https://www.iso.org/obp/ui?_escaped_fragment_=iso%3Astd%3Aiso-iec-ieee%3A42020%3Aed-1%3Av1%3Aen
  Use it as process guidance for architecture activities across the lifecycle, including governance, roles, decision-making, change management, and traceability.

- **IEEE Systems Engineering standards and best-practice references**
  https://ieeesystemscouncil.org/standards/system-engineering-standards
  Relevant references include root-cause analysis (IEC 62740) and system/software/hardware verification and validation (IEEE 1012-2024). Select and apply the relevant practices according to project scope; do not claim compliance merely because a reference is listed.

- **Australian Government Architecture Digital — Software Engineering Standard**
  https://architecture.digital.gov.au/standard/software-engineering-standard
  Apply its practical guidance on critical thinking, validating assumptions, documenting intent and trade-offs, reviewing work, and independently verifying AI-generated artifacts.

- **US CMS — Application Development Technical Reference Architecture**
  https://security.cms.gov/technical-reference-architecture/application-development
  Use as a supporting reference for secure application-development practices, documentation, and threat modeling where relevant.

- **Engineers and Geoscientists BC — Safety-Critical Software Professional Practice Guidelines**
  https://www.egbc.ca/getmedia/78073fda-5a83-4f0f-b12f-0a40dcbbc29d/EGBC-Safety-Critical-Software-V1-0.pdf.aspx#page=21
  Use only as supplementary guidance for traceability, systematic architecture, multiple architectural views, interfaces, and deployment context. MONOLITH must not be described as safety-critical solely because this reference is consulted.

### How MONOLITH should apply these references

1. Start with a system-wide architecture inventory based on the actual repository and runtime behavior.
2. Identify stakeholders, system boundaries, components, interfaces, dependencies, data flows, lifecycle states, and external services.
3. Convert relevant quality needs into measurable requirements and acceptance criteria.
4. Document architecture decisions, their rationale, alternatives, trade-offs, and consequences.
5. Evaluate proposed changes against quality attributes, security, compatibility, performance, maintainability, operational behavior, and recovery.
6. Perform threat modeling and risk analysis for relevant trust boundaries and sensitive data flows.
7. Use root-cause analysis for failures; separate product defects from test-environment failures and insufficient evidence.
8. Define verification and validation evidence before implementation, then test the affected end-to-end lifecycle.
9. Independently review AI-generated code, configuration, tests, and documentation against the actual repository and observed behavior.
10. Record findings, unresolved risks, decisions, and evidence in this context file.

### Mandatory limits

- These references are engineering guidance; they do not automatically make MONOLITH compliant, certified, secure, or production-ready.
- Do not claim formal ISO/IEEE compliance without a defined scope, applicable requirements, documented assessment, and sufficient evidence.
- Do not implement every recommendation blindly. Determine applicability, cost, risk, and architectural impact first.
- The initial action is an evidence-based architecture and quality assessment. No code change is authorized by this note alone.

### 2026-12-22 note

Added the professional standards and engineering references above as persistent review guidance. No application code, build workflow, or runtime behavior was changed by this note.

## 18. Android Production APK Signing Certificate — Observed Evidence (2026-12-22)

The following certificate identity was extracted from the production-variant APK produced by GitHub Actions run [51045163425](https://github.com/Amrrocpark-AI/Monolith/actions/runs/51045163425), built from commit `d438689518fd6497fe2c9a0cadd7ad46c533c0cf`.

- **Certificate subject (DN):** `EMAILADDRESS=igniscoretechnology@gmail.com, C=MA, ST=Oriental, L=Bouarfa, OU=Development, O=Monolith, CN=Ignis.core.amrroc`
- **Certificate SHA-256:** `c46d266242d68dc12282d05f0d5242291b809e2a997d3507665926348fbb9cf6`
- **Certificate SHA-1:** `9bcae512f3db76de93e600e64ae04860bcedc4ad`
- **Public-key algorithm and size:** RSA, 2048 bits.
- **APK signature scheme observed:** v2 = true; v1 = false; v3 = false.
- **Evidence source:** APK signature-verification output in the run's `Build and Verify Android APK` job logs.

### Interpretation and limits

- This is an observed certificate fingerprint for that exact APK/build only. It is a reference value for comparison with APKs from later source revisions.
- A code-only change should not change this certificate fingerprint when the same production keystore and signing identity are used.
- The workflow log shows that release-signing secrets were present for this run, but their secret values and the private keystore are not readable from the repository evidence and must never be recorded here.
- **Signing continuity across different builds is not yet proven** until the SHA-256 certificate fingerprint is extracted from a later production APK and compared with the value above (or a documented Android signing-certificate lineage is verified).
- This run did **not** prove a successful upgrade: its emulator validation job failed later. Certificate extraction/signature verification is not equivalent to a successful Android update installation.

This section records evidence only; it does not change signing configuration, secrets, application code, or release behavior.

## 19. First Green Build and Natural Build Progression — 2026-12-22

### Core release principle

- The immediate milestone is to obtain the **first fully green, fully validated build**. That build becomes MONOLITH's first trusted baseline (version 1 for the project's release sequence).
- Do not treat "update" as a separate operation that must be manually invented, scheduled, or triggered just to create a newer APK.
- A later qualifying repository change produces a new source revision. When the repository workflow is configured to run for that change, GitHub Actions builds a new APK from that revision. The new APK is the natural result of the change; it is not a special update build.
- Therefore, do not create artificial or meaningless code edits solely to demonstrate that an update can be generated. Real product and engineering changes are the reason for subsequent builds.

### Conditions that make the newer APK install as an update

For Android to accept a later APK over the installed baseline, the release identity must remain compatible:

1. Keep `applicationId` stable (`com.monolith`).
2. Keep the same signing identity/private keystore across builds, or use a valid Android-supported signing-certificate rotation lineage where applicable.
3. Ensure each newer APK has a strictly greater `versionCode`.
4. Keep version metadata progression deterministic and traceable.
5. Install the newer APK over the existing installation (without uninstalling) when validating the update path; verify app data preservation.

These are compatibility requirements for the APKs produced by real repository changes, not a separate mechanism for generating updates.

### Baseline-first execution order

1. Finish current engineering repairs and required quality gates.
2. Obtain the first fully green build with all mandatory checks actually executed and passed. Record its source commit, workflow run, APK SHA-256, package identity, version metadata, and signing-certificate fingerprint. This is the first trusted baseline.
3. Preserve that baseline and its evidence as a recovery/reference point.
4. For every subsequent meaningful repository change, let the normal configured workflow build the new revision and assign the next valid version code.
5. Verify installation-over-existing-app and data preservation as part of the release validation policy; do not confuse this validation with the act of generating the new build.

### Explicit prohibitions

- Do not postpone the first green baseline in favor of artificial update demonstrations.
- Do not generate dummy commits or meaningless edits just to obtain a second APK.
- Do not imply that an update can be forced independently of repository changes; a newer build is produced from a newer source revision through the configured workflow.
- Do not claim that every arbitrary repository edit triggers a build unless the actual workflow event/path filters prove it. Confirm the workflow trigger configuration.
- Do not call the first green build a proven stable release unless its required runtime, installation, and functional acceptance criteria have passed.
- Do not weaken signing, package identity, version monotonicity, or release gates to make a build appear green.

This note records the owner's release model and the required engineering sequence. It does not change application code, signing secrets, version configuration, or workflow behavior.


## 20. Official MONOLITH Identity and Authenticity — 2026-12-22

### Required product identity

- MONOLITH must have one stable official Android application identity: the production `applicationId` (`com.monolith`) together with its official production signing identity.
- The first trusted, fully validated production release is the original baseline installation. Every later official release must remain part of that same application lineage so Android recognizes it as an update to the installed original app.
- A normal source change—small or large—may produce the next official build. The size or visual nature of the change does not create a different application identity.
- Official releases must preserve the stable package identity, signing identity (or a valid Android signing-certificate rotation lineage), and strictly increasing `versionCode`.
- MONOLITH must identify its official publisher/build identity and reject or disable operation when its installed package is signed by an unauthorized certificate. Unofficial repackaged, re-signed, or counterfeit builds must not be treated as authentic MONOLITH releases.
- The official baseline is the authority for the release lineage; a build is not official merely because it has a high build number, a familiar app name/icon, or was uploaded as a GitHub Artifact.

### Required implementation and verification

1. Establish and protect the production signing key as the root of trust. Never commit the private keystore, passwords, aliases, or other signing secrets to the repository or documentation.
2. Record the approved production certificate SHA-256 fingerprint in controlled release metadata and verify it against every production APK before publication.
3. Add an application-side signing-certificate verification gate so a package signed by an unapproved identity is detected and denied access to protected MONOLITH functionality. Design this check for supported Android signing schemes and any formally approved certificate-rotation lineage.
4. Keep the release workflow limited to the official production signing path for distributable Release APKs. Debug/test APKs must be clearly separated and must never be presented as official production releases.
5. Verify both sides of the lifecycle: a clean install of the first official baseline, then installation of each newer official APK over the existing app without uninstalling it, with app data preserved.
6. Test that an APK signed with an unauthorized certificate is rejected by the release verification gate, and that an authentic later APK is accepted as an update to the original installation.
7. Attach provenance to every distributable build: source commit, workflow run, build number, `applicationId`, `versionCode`, `versionName`, APK SHA-256, signing-certificate fingerprint, build variant, and verification outcome.

### Security boundary — no false guarantees

- Android's package installer enforces signing compatibility when updating an installed package. MONOLITH's own certificate check is an additional runtime defense; it is not a substitute for Android's package/signature enforcement.
- A client-only check cannot make a modified APK mathematically impossible to patch or bypass. Do not promise absolute counterfeit prevention from an embedded fingerprint alone. Stronger remote authenticity decisions may later use a trusted verification service and Android Play Integrity where product distribution and connectivity support them.
- Do not embed private signing material in the APK. The app may contain only public verification material, such as the approved certificate fingerprint/public certificate.
- Do not rotate or replace the production signing identity casually. Any rotation must be planned, supported by Android's signing lineage, and tested against the actual minimum supported Android versions and installed baseline.
- A matching package name or certificate fingerprint alone does not prove that a build passed MONOLITH's quality gates; authenticity, provenance, and build validation are separate checks.

This section records the required official identity, authenticity, and baseline-lineage policy. It does not itself implement certificate pinning, alter signing configuration, or claim that counterfeit-build rejection has already been tested.

## 21. One Continuous Application Lineage — Authoritative Rule (2026-12-22)

This section is the authoritative correction to any wording in earlier notes that could imply separate numbered application identities or a special repository-level "first version" requirement.

### One application, many successive builds

- There is only one official MONOLITH Android application identity. Build numbers and version numbers describe the age/order of builds of that same application; they do not identify different applications, products, parents, or lineages.
- All official production builds must descend from the same repository/application origin and preserve the same application identity and production signing lineage from the outset.
- There is no special "version 1", "version 2", or "version 3" architecture. They are simply successive releases of one application: for example, builds 1 through 10 are ten ages of MONOLITH, not ten separate identities.
- A user may choose any available, valid official production build as the build to install on a device. The repository must not require a specially designated first build or a previously installed release in order to produce a new valid production build.
- If build 4 is installed, a later build 10 must be accepted by Android as an in-place update, provided the package identity and signing lineage are compatible and build 10 has a strictly higher `versionCode`. The same rule applies to any older-to-newer pair in the supported release sequence; it is not limited to a designated baseline.
- Updating must not require uninstalling the older app, and required application data must be preserved.

### Invariants for every official production build

1. Stable `applicationId=com.monolith`.
2. The same protected production signing identity, or a deliberately managed Android-supported signing-certificate rotation lineage.
3. A strictly increasing, collision-free `versionCode` across official production builds. It must not reset when a branch, workflow, or release label changes.
4. A clear, deterministic `versionName` for human-readable release identification. `versionName` is not a substitute for Android's update-order check; `versionCode` governs that ordering.
5. The same official Release build/signing path and required release validation policy.
6. Debug, instrumentation, and other test variants remain distinct from distributable official production APKs.
7. Each production artifact has traceable provenance: source commit, workflow run, build identifiers, package/version metadata, APK SHA-256, signing-certificate fingerprint, variant, and validation outcome.

### Build generation versus update installation

- A new production build is generated from a newer source revision by the configured repository workflow. No artificial "second build" or dummy change is required.
- Whether a particular repository event triggers that workflow is determined by the actual workflow triggers and path filters; do not assume every edit triggers it without checking.
- Producing a build does not require an older APK to be installed anywhere. An older installation is needed only when testing the in-place upgrade behavior on a device or emulator.
- A build number or GitHub Actions run number is traceability metadata unless the actual version configuration explicitly maps it to `versionCode`; never confuse it with `versionName` or application identity.
- A successful update from any older official build to a newer one must be demonstrated by installation testing without uninstalling, with data-preservation checks. Do not claim every possible pair has been tested unless evidence covers those pairs or a justified compatibility test strategy.

### Explicit correction to earlier wording

Any earlier reference in Sections 19 or 20 to a "first green build", "first trusted baseline", or "original baseline installation" must be read only as a possible evidence/recovery checkpoint—not as a special application identity, mandatory starting version, or prerequisite for producing later builds. The user-selected installed build can be any valid official production build. All official builds belong to the same continuous application lineage.

This is a permanent architectural requirement. It records the intended invariant; it does not claim that the current workflow already satisfies every item or that all upgrade paths have already passed testing. The actual repository configuration and build evidence must be checked before declaring implementation complete.


## 22. Build-Owned Release Identity and Monotonic Allocation — Authoritative Policy

The build system is the sole owner of Android release identity. No person, branch, workflow file, or manually edited version file chooses a starting number, ending number, or next number.

### Generated identity

- Production `versionCode` is allocated automatically by the serialized production allocator.
- Production `versionName` is generated from that allocation as `MONOLITH-<versionCode>`; it is never manually supplied or fixed in Gradle.
- GitHub Actions run number and run ID are provenance fields only. They are never used as Android version numbers.
- PR/manual validation builds use the fixed non-distributable identity `MONOLITH-VALIDATION` with `versionCode=1`, Android's standard debug signing configuration, and no downloadable APK. They do not use generated temporary signing keys or production version identities.
- The repository must not contain active `VERSION` or `VERSION_CODE` input files.

### Non-reuse and concurrency

- Before compiling a production APK, the allocator reserves a unique tag `monolith-release-code-<versionCode>`.
- Allocation is serialized through one GitHub Actions concurrency group. Each successful reservation is permanent, including when later build, test, or publication stages fail.
- The next identity is greater than every reserved identity and every published production identity.
- The allocator fails closed on malformed historical provenance, duplicate identities, or exhaustion of Android's supported version-code range. If no legacy version record, reservation tag, or published production release exists, it bootstraps the empty ledger from a build-generated UTC calendar seed (`YYYYMMDD`), permanently reserves that seed, and allocates the next code. This is not a fixed version floor and does not require downloading or inspecting a predecessor APK.
- The reservation-tag namespace must be protected by a GitHub repository ruleset that blocks tag updates and deletions. Without that external protection, repository administrators could erase allocation evidence; therefore global non-reuse is not fully guaranteed until the ruleset is configured and verified.
- Production compilation may run concurrently after each independent identity has been reserved. Builds do not depend on another build finishing or on the user downloading an earlier APK.

### One-time migration from historical project evidence

- The initial ledger migration derives the previously consumed production identity from the last historical `VERSION_CODE` record in Git history when one exists. If that history is absent, the allocator uses the dynamic UTC calendar bootstrap (`YYYYMMDD`) described above.
- The historical value itself is treated as consumed, because prior validation APKs embedded it; the next code is generated strictly above it.
- After migration, no active build reads either legacy version file. The immutable reservation tags and validated production provenance become the audit trail.
- Historical release tags with unrelated naming and GitHub run numbers are not reinterpreted as Android version numbers.

### Production acceptance gate

- Production APKs must preserve `applicationId=com.monolith` and the approved production signing certificate.
- The APK's embedded version metadata must exactly match the allocator output.
- A production run must perform a real in-place upgrade over a compatible earlier production-signed APK using `adb install -r`, then verify launch and preservation of app-private data.
- If no genuine predecessor is available, the production release fails closed. A clean install must never be reported as an upgrade.
- PR/manual debug validation may pass its own clean-install and test checks, but its artifact must not contain a downloadable APK or be presented as production-update evidence.
- A candidate with a lower or equal code is rejected; any higher code is eligible regardless of the numerical gap, subject to package identity, signer compatibility, Android constraints, and application data-migration support.
- Android limits `versionCode` to the supported positive integer range; the sequence is continuous within that platform limit, not mathematically infinite.

### Evidence and status discipline

- Every production artifact records source commit, allocator reservation tag, run identity, application ID, generated version identity, APK SHA-256, signing-certificate fingerprint, build variant, and validation results.
- A green clean-install result does not prove upgrade compatibility.
- A successful APK build does not prove publication, installability, or data preservation.
- No release is called verified until all required gates actually execute and pass.
- The existing cloth flag engine remains outside this work: do not alter it or add, run, or require flag-engine tests.

## 23. Cloth Flag Engine — Permanent No-Test Boundary (2026-12-22)

- The cloth flag engine is already functioning in the application and is not part of the current release-pipeline repair.
- Do not create, retain, run, or require automated or manual tests for the cloth flag engine, its SVG artwork, country coverage, rendering, canvas, mesh, animation, motion, or lighting.
- Do not change the existing cloth flag engine implementation or its original visual/motion behavior as part of release-pipeline work.
- Activity-card flags are illustrative/demo visuals only. They are not real user nationality, location, identity, or account data, and must not be connected to such data.
- This is a scope boundary, not a claim that every possible flag or country has been validated.


## 24. Android Direct-Upgrade Compatibility Contract — Official Platform Rules (2026-12-22)

This section makes the direct-upgrade requirement explicit and ties it to Android's published platform rules. It supplements Section 21; it does not replace the one-continuous-application-lineage rule.

### Binding platform rules

Android's official documentation establishes the following update conditions:

- **Application identity:** an update must retain the same application ID. Changing `applicationId` makes Android/Google Play treat the package as a different application.
- **Signing identity:** an update must be signed by the same accepted signing identity, or by a valid Android-supported signing-certificate rotation lineage. A different unrelated certificate is not an update-compatible replacement.
- **Version ordering:** the candidate APK must have a `versionCode` greater than the installed APK's `versionCode`. Android blocks a lower code as a downgrade. Equal codes are not a valid new release progression.
- **Human-readable label:** `versionName` is descriptive metadata generated by the build allocator; it does not control Android's update-order decision.
- **Direct transition:** Android does not require the user to install every intermediate version. The new APK can be installed directly over an older compatible installation when the identity, signer lineage, and version-order conditions are satisfied.

Official Android references:
1. App updates and package identity: https://developer.android.com/build/configure-app-module#change-application-id
2. Version codes, version names, and downgrade protection: https://developer.android.com/studio/publish/versioning
3. APK signing and release preparation: https://developer.android.com/studio/publish/preparing

### MONOLITH's non-negotiable update contract

1. A user may update directly from **any previously published official MONOLITH production APK** that belongs to the same `com.monolith` application and accepted production signing lineage, subject only to the documented Android OS compatibility and the application's explicitly supported data-migration range.
2. The installed APK does **not** have to be the newest build, the latest successful CI run, the latest published release, or a specially designated baseline.
3. No intermediate MONOLITH versions are required. The update must be in-place; uninstall/reinstall is not an acceptable substitute.
4. Every new official production APK must have a globally higher `versionCode` than every previously consumed production identity in that application/signing lineage. The allocator must not reset across branches, workflow changes, failed builds, or CI run-number changes.
5. `versionName` is generated automatically from the allocated production identity. No manually selected or fixed version label is permitted. It must never be used as a substitute for `versionCode`.
6. Debug APKs, pull-request APKs, temporary CI signing identities, and unrelated package identities are not valid production upgrade predecessors.
7. The production signing key must remain stable, or any rotation must follow Android's supported signing-lineage process. A keystore/certificate mismatch must fail the upgrade gate rather than being hidden by uninstalling the old app.
8. Application data compatibility is a separate MONOLITH responsibility: database, preferences, files, and other persisted state must migrate directly from every still-supported historical production schema to the candidate schema. Android's package manager accepting an APK update does not by itself prove that MONOLITH's data migration is correct.
9. No implicit "latest build only" or "first green build only" rule may be introduced as a prerequisite for update eligibility. If the project ever changes its historical data-migration support range, that change requires an explicit documented decision and migration/recovery plan; it must not silently strand older official installations.

### Required verification strategy

- Exercise a real in-place update using a production-signed APK from the **oldest still-supported official release** and install the candidate directly over it with `adb install -r`; verify package identity, signer compatibility, installed `versionCode`, successful launch, and preservation/migration of representative application data.
- Also exercise the newest prior official production release as a near-neighbor transition.
- Where historical releases contain materially different database or persisted-data schema generations, include a representative predecessor for each migration generation; the test set must be derived from actual schema history, not guessed.
- Validate the version-order rule independently: lower and equal candidate codes must be rejected; a higher code with a large gap must be accepted by the version policy.
- Record the exact predecessor APK SHA-256, its package/version metadata, signing-certificate fingerprint, candidate APK SHA-256, device/API level, install output, launch result, and data-migration result.
- Never report "all historical versions verified" from a single latest-predecessor test. A test against the oldest supported predecessor plus schema-generation coverage is the required evidence strategy; any untested historical versions remain explicitly unverified.

### Current implementation boundary at the time of this decision

The production-release validation path can optionally enumerate published, non-draft, non-prerelease releases containing `app-release.apk`, require valid provenance, reject duplicate historical version codes, and test oldest/newest published production predecessors with checksum, package, version, signer, in-place update, launch, and data-marker checks. This optional upgrade test never uses a previous workflow-run artifact or a synthetic predecessor. If no published production predecessor exists, the production build still performs its required clean-install and launch validation and may be published; upgrade status is reported as NOT_RUN rather than misrepresented as a pass.

PR and manual workflow candidates are Debug-signed, not production-signed. They therefore perform clean-install validation rather than attempting an invalid Debug-over-Release signing transition. Production predecessor compatibility is tested only on the production-release path. The existing `AppDatabaseInstrumentationTest.upgradingFromVersion12To13PreservesExistingMessages` separately exercises the actual application database migration from schema 12 to 13 and verifies preserved message data.

This is a concrete improvement over latest-only predecessor selection, but it does **not** prove every historical APK/schema generation individually. The production workflow must pass against the oldest and newest available official releases, and historical database schema coverage must be expanded if repository history contains additional supported schema generations. Do not claim end-to-end completion before those production workflow results exist.

### Decision status

- **Architecture rule:** adopted for MONOLITH.
- **Official Android basis:** documented above.
- **Current code compliance:** pending the build-owned allocator and release-gate changes described in Section 22.
- **End-to-end proof:** not yet established.
- **Main branch:** unchanged by this decision until the associated PR is merged.



## 25. GitHub Actions Run Artifacts — Build-to-Build Upgrade Experiments (2026-12-22)

This section defines the distinction between a GitHub Actions workflow run and the Android application version. It is an operational rule for inspecting and testing artifacts; it does not redefine the build-owned allocator in Section 22.

### Run identity is not application version identity

- A GitHub Actions run number (for example, `2824`) identifies a workflow execution in the repository. Its run ID is a separate unique identifier for that execution.
- Each run may publish one or more downloadable workflow artifacts. An artifact can contain an APK and supporting validation/evidence files. The APK must be inspected; the run number alone does not establish its Android `versionCode`, `versionName`, signing identity, build variant, or update compatibility.
- The Actions run list is therefore a collection/index of build executions and their attached artifacts—not a list of Android app versions and not a fixed count of application releases.
- Never describe run 2824, 2825, 2830, or any other run number as an Android version unless the APK metadata independently proves that value. Do not infer that the next run number must exist, that a particular run is already available, or that the user has selected a fixed endpoint for an experiment.

### User-directed artifact-to-artifact upgrade experiment

- The user may download an APK artifact from any selected earlier workflow run, install it, and retain that installation as the predecessor for a later experiment.
- After a later workflow run actually completes and its artifact is available, the user may download that later APK and attempt an in-place update over the retained earlier installation. The selected run numbers and the number of runs involved are entirely user-directed; there is no fixed target such as 2825 or 2830.
- Do not uninstall the predecessor or clear application data when the purpose is to test an update. An uninstall/reinstall is a clean-install test, not an in-place upgrade test.
- Before interpreting the result, inspect both APKs' actual metadata and signing evidence. Confirm the same `applicationId`, compatible signing certificate/lineage, and a strictly higher candidate `versionCode`. The GitHub run number is not a substitute for any of these checks.
- A successful package installation is not, by itself, proof that application data survived. Verify representative pre-existing data after the update, and record the exact predecessor and candidate run IDs/numbers, artifact names, APK SHA-256 values, package/version metadata, signing fingerprints, installation output, launch result, and data-preservation result.
- An artifact from a PR, Debug build, failed workflow, or other non-production run is not automatically a valid production predecessor. Its actual build variant and signing identity determine what it can validly test. Never claim production upgrade compatibility from a Debug-to-Debug experiment.
- If a candidate run or artifact does not exist yet, say so plainly. Do not invent its run number, APK, or test result.

### Permanent interpretation rule

When discussing GitHub Actions build history, always keep these separate:
1. **Run number / run ID:** identifies the workflow execution.
2. **Artifact:** downloadable output attached to that execution.
3. **Android `versionName` / `versionCode`:** metadata embedded in the APK, with `versionCode` governing Android update ordering.
4. **Upgrade experiment:** an explicitly selected predecessor APK and a later compatible candidate APK installed in place, with data preservation verified.

This note records the intended interpretation and test discipline. It does not claim that any unperformed artifact-to-artifact upgrade has passed.

## 26. Build-Owned Release Identity — Implementation Gate

Section 22 is the active release-numbering authority. Legacy version files are removed from the active tree. The historical value is consulted only through Git history during the one-time migration and is then represented by a permanent allocation reservation.

A production build requires:
- a unique serialized allocation;
- a permanent reservation tag created before compilation;
- the generated production identity injected into Gradle;
- the established production keystore and verified certificate fingerprint;
- APK package/version/signature/metadata and checksum verification;
- clean installation and successful launch validation;
- verified provenance and release packaging.

A predecessor APK is not a prerequisite for producing or publishing a production APK. Direct-upgrade compatibility is a separate opt-in test; when no published production predecessor exists, it is reported as NOT_RUN and does not block release. A clean-install result is never described as an upgrade result.

PR/manual validation artifacts contain evidence only. Their debug APK is not packaged or published as a downloadable application version.

The allocator reservation namespace is protected by the active repository ruleset `MONOLITH release reservation immutability` (ID `30237659`). Its tag pattern is `refs/tags/monolith-release-code-*`; it blocks deletion, non-fast-forward changes, and updates, with no bypass actors. This was read directly from the repository ruleset endpoint on 2026-12-22.

The release-pipeline change is not complete until the current-head CI, MAQIS, Android instrumentation tests, APK metadata/signature checks, production clean-install/launch, artifact integrity, attestation, and publication pass. Direct-upgrade proof is reported separately and only after an actual predecessor APK is installed and updated in place. Do not test or modify the functioning cloth flag engine.

## 27. Historical PR APK Signing and Upgrade Failure — Verified Evidence

The following are historical PR validation builds, not production releases:

| Run | Run ID | Event | Embedded versionCode | Temporary signer SHA-256 |
|---|---:|---|---:|---|
| 2824 | 51092427322 | pull_request | 2767 | `4e093a7cf8dac478fb81e59c4aa6ff9ae4cea53f51b63ccd662056e814e95c90` |
| 2825 | 51099470370 | pull_request | 2767 | `1b91a730e66eb83fbc07e47d12c46ff68139d0d653e3648f4406ff956e09f038` |

Verified from each run's own Build and Verify Android APK job logs:
- The production identity allocator was skipped because both were pull-request events.
- Both APKs embedded the same `versionCode`.
- Each run generated a new random temporary CI keystore and used the signer subject `CN=MONOLITH Temporary CI`.
- The signer fingerprints differ, so the two APKs do not share Android update-signing identity.
- Both emulator summaries explicitly reported `UPGRADE: NOT_RUN`; their green result was clean installation and launch only, not upgrade compatibility.
- The temporary keystore was removed at the end of each job and was not included in the uploaded validation artifact.

Consequences:
- The historical PR APKs are not valid production predecessors and must never be distributed as installable MONOLITH releases.
- The historical APKs are temporary-signed PR validation builds, not production predecessors. Their embedded low legacy codes remain below the dynamically generated empty-ledger seed; the production allocator never treats GitHub run IDs or run numbers as Android version identities.
- If one of these temporary-signed APKs is currently installed, a future production-signed APK cannot update it in place without the exact original private signing key. The old CI keystore is not present in the repository or artifacts; do not claim that this installed copy can be upgraded.
- Do not instruct the owner to uninstall or clear application data as a workaround. Preserve the installed state until a deliberate data-recovery decision is made.
- Historical PR APKs used temporary CI signers and are not production predecessors. The current workflow no longer generates those temporary signing keys: validation uses the Android Gradle Plugin's standard debug signing configuration, and PR/manual artifacts contain evidence only. Only production APKs that pass the full release gate are packaged for distribution.



## 28. Release Pipeline Source Snapshot — 2026-12-22

The following source blobs were fetched directly from the active PR branch after the release-pipeline corrections:

| File | Verified blob SHA-1 |
|---|---|
| `app/build.gradle` | `d4c610dee46eb9f30008801c301d2977e13b757d` |
| `.github/workflows/build.yml` | `080855c3d6a77915076c86e7c1549e29d76db125` |
| `.github/scripts/android-validation.sh` | `f66649163c6bd4b7c315a0a291c39486d24f8074` |
| `tools/maqis/maqis.py` | `3c125b1c15df688bcbed0d9ccf458c4b7eb7cfcd` |
| `tools/maqis/test_maqis.py` | `b236c4b486f10ab6e8661d5267479b923c86d7ab` |

Current design boundaries:
- Production signing has no dummy-keystore fallback and fails configuration if the production keystore, password, or alias is missing.
- Debug validation uses the Android Gradle Plugin's normal debug signing configuration; it does not generate a random temporary keystore.
- PR/manual validation identity is fixed and explicitly non-distributable; its APK is not copied into downloadable artifacts.
- The validation script has no fallback to a prior workflow-run APK or synthetic predecessor.
- Production release identity remains allocated by the serialized, permanently reserved version-code ledger.
- A production release requires clean-install and launch verification, not an existing predecessor APK.
- Direct-upgrade testing remains separate and can only use actual published production releases.

These source hashes are checkpoints, not proof that the current CI or production release has passed. Replace them whenever the corresponding file changes.


## 29. Owner Device Installation State — 2026-12-22

The repository owner explicitly confirmed on 2026-12-22 that MONOLITH is **not installed on their phone** and that they currently have no installed MONOLITH application. Treat this as the current device state unless the owner explicitly reports a change.

Required engineering consequences:
- Do not assume an installed MONOLITH package exists on the owner's phone.
- Do not describe the immediate goal as updating an installed copy or ask the owner to test an in-place upgrade from a package that is not installed.
- The immediate delivery gate is a newly produced, independently installable production APK whose package identity, production signing certificate, integrity, and clean-install/launch evidence are verified.
- Upgrade/data-preservation testing is a separate future test and must only be reported when a real installed predecessor is actually available. It must not block producing the standalone APK.
- Do not tell the owner to uninstall, clear data, or perform any device cleanup; there is currently no installed MONOLITH app to remove.
- Do not claim the APK is ready or provide a download link until a production artifact has actually been built, verified, and published.
