# MONOLITH Agent Operating Rules

These rules are mandatory for any AI agent or automated contributor working in this repository.

## 1. Protect the repository first

- Never push directly to `main`, force-push, rewrite shared history, or merge a pull request unless the repository owner explicitly requests that exact action.
- Make every proposed change on a new, purpose-specific branch and submit it as a pull request for review.
- Do not delete, disable, replace, or bypass an existing workflow or feature merely to make a check pass. First understand its purpose, dependencies, consumers, and failure modes; provide and validate a safe replacement in the same reviewed change.
- Keep changes narrowly scoped. Do not combine unrelated fixes, refactors, formatting, or generated-file churn.
- Preserve working behavior and existing user data. Never treat dummy/test data as permission to alter real persistence or account flows.

## 2. Mandatory pre-change inspection

Before editing any file:

1. Read the current file from the target branch, not from memory, an old chat excerpt, or a local assumption.
2. Record the target branch and base commit SHA, plus the current file/blob SHA.
3. Inspect relevant callers, workflows, dependencies, generated outputs, and adjacent configuration.
4. State the precise problem supported by evidence. Separate confirmed defects from hypotheses and cosmetic warnings.
5. Define the intended change, its scope, risks, rollback path, and tests before writing it.

If the current repository state or required evidence cannot be read, stop and report the limitation. Do not guess.

## 3. Change and review discipline

- Use complete, deliberate replacements or focused patches; never leave duplicate handlers, duplicate markup, stale code, or contradictory configuration.
- Do not introduce temporary workarounds, silent error suppression, weakened validation, or broad permissions to hide a defect.
- After each write, fetch the changed file again and verify its content and new SHA.
- Inspect the complete branch diff against its recorded base. Confirm that every changed path is intended and that no unrelated file was modified.
- Run the relevant automated checks and tests where available. Report exactly what ran, what passed, what failed, and what could not be tested.
- Do not claim a build, installation, upgrade, runtime behavior, security property, or feature is verified unless the corresponding test was actually performed and its result is available.
- A red CI check is evidence about that check, not by itself proof that an APK cannot install or upgrade. Keep build status, artifact validity, installation, and real upgrade behavior as separate claims.
- Never report a task as complete while required checks remain unrun or unresolved. Label partial work clearly.

## 4. Secrets, privacy, and logs

- Never add credentials, personal access tokens, passwords, private keys, signing material, account identifiers, or other secrets to source files, documentation, commits, pull requests, or logs.
- Use GitHub-provided tokens only where necessary, with the smallest permissions and shortest scope possible. Never print token values or dump the process environment.
- Keep logs limited to operational facts. Do not expose private user data or secret-bearing environment values in failure messages or artifacts.
- Review diffs and workflow output for accidental secret or personal-data disclosure before opening a pull request.

## 5. GitHub Actions and generated assets

- Pin third-party actions to verified immutable commit SHAs; do not rely on mutable branches or floating tags for supply-chain-critical inputs.
- Pin external source data to a verified immutable release or commit. Verify published checksums/signatures where available; do not invent or assume a checksum.
- Grant only the permissions each job requires. Read-only validation jobs should remain read-only. Any write-capable job must be isolated and narrowly scoped.
- Never let an automation job push generated changes directly to `main`. Generate changes on a dedicated branch and open a pull request.
- Download and stage generated content outside final asset paths. Validate the complete staged set before replacing any repository files.
- Validate inventories for expected count, unique identifiers, required entries, naming conventions, and missing or unexpected files.
- Parse structured formats with real parsers, not superficial substring checks. For SVG assets, reject malformed XML and active or external content according to an explicit safe-content policy while preserving legitimate vector features.
- Verify licenses and attribution for third-party assets. Do not silently replace or omit license files.
- Make generation deterministic and idempotent: identical pinned inputs must produce no diff. If no files changed, do not create an empty commit or pull request.
- Keep runtime assets local/offline when the product requirement is offline operation; CI synchronization must not introduce runtime network dependencies.

### Current world-flags workflow caution

The existing `.github/workflows/sync-world-flags.yml` has known design risks that must be addressed before it is trusted for unattended updates: it downloads from the mutable `lipis/flag-icons` `main` branch, performs shallow SVG checks, writes assets before validating the complete staged inventory, grants write permission broadly, and pushes directly to `main`.

Until a reviewed replacement is implemented and tested:

- Do not describe this workflow as secure, reproducible, or fully verified.
- Do not delete or disable it as a stand-alone fix.
- Do not reuse an unverified source commit or checksum from conversation notes.
- Verify the upstream release/commit and integrity data from authoritative source evidence.
- Keep the app's existing offline flag assets untouched during workflow redesign.
- Deliver the replacement through a separate branch and pull request; do not merge it without explicit owner approval.

## 6. Communication and handoff

- Be direct, factual, and concise. Lead with verified results, not reassurance.
- Distinguish clearly between: inspected, changed, committed to branch, pull request opened, checks passed, merged, built, installed, and runtime-tested.
- For every proposed code change, provide the exact repository path and direct GitHub file/PR link, the relevant line range when available, and a precise description of what changed.
- When manual action is unavoidable, give one small step at a time in plain language. Do not ask the owner to locate symbols, infer insertion points, or perform broad code surgery.
- Never ask the owner to repeat information already present in the repository or verified conversation context.
- Own mistakes explicitly. If a change causes uncertainty or regression, stop further edits, inspect the actual repository state, identify the exact affected commit/files, and report the recovery path.
- Do not turn an unverified assumption into a diagnosis or present a proposal as an implemented fix.

## 7. Completion checklist

Before declaring repository work complete, verify all applicable items:

- [ ] Correct base branch and commit SHA recorded.
- [ ] Existing files and dependencies inspected before editing.
- [ ] Change isolated on a dedicated branch; `main` untouched.
- [ ] Exact diff reviewed; no unrelated changes.
- [ ] No secrets or private data in files, commits, PR text, or logs.
- [ ] Relevant tests/checks run and results recorded.
- [ ] Changed files fetched again and their final SHAs verified.
- [ ] Pull request accurately describes scope, risks, tests, and limitations.
- [ ] No claim of merge, build, installation, upgrade, or runtime success without direct evidence.
