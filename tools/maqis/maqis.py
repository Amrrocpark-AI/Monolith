
#!/usr/bin/env python3
"""
MONOLITH Adversarial Quality & Integrity System (MAQIS)
Source-integrity checks — Python standard library only.
"""

from __future__ import annotations

import json
import re
import subprocess
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
REPORT_DIR = ROOT / "build" / "reports" / "maqis"
EXPECTED_APPLICATION_ID = "com.monolith"
VERSION = "0.3.0"

results = []


def record(code, status, message, evidence=None):
    results.append({
        "code": code,
        "status": status,
        "message": message,
        "evidence": evidence or []
    })


def git_blob_sha(path):
    try:
        return subprocess.check_output(
            ["git", "hash-object", str(path)],
            cwd=ROOT,
            text=True,
            stderr=subprocess.DEVNULL
        ).strip()
    except (OSError, subprocess.CalledProcessError):
        return None


def check_required_files():
    required = [
        ".github/workflows/build.yml",
        "MONOLITH_CONTEXT.md",
        "app/build.gradle",
        "app/src/main/AndroidManifest.xml",
    ]

    missing = [
        item for item in required
        if not (ROOT / item).is_file()
    ]

    if missing:
        record(
            "MAQIS-SRC-001",
            "FAIL",
            "Required project files are missing.",
            missing
        )
    else:
        record(
            "MAQIS-SRC-001",
            "PASS",
            "Required project files exist."
        )


def check_context_sha():
    context = ROOT / "MONOLITH_CONTEXT.md"
    workflow = ROOT / ".github/workflows/build.yml"

    if not context.is_file() or not workflow.is_file():
        record(
            "MAQIS-SRC-002",
            "BLOCKED",
            "Cannot compare context and workflow."
        )
        return

    actual = git_blob_sha(workflow)

    if not actual:
        record(
            "MAQIS-SRC-002",
            "BLOCKED",
            "Git could not calculate workflow blob SHA."
        )
        return

    try:
        content = context.read_text(encoding="utf-8")
    except (OSError, UnicodeError) as exc:
        record(
            "MAQIS-SRC-002",
            "BLOCKED",
            "Cannot read project context.",
            [str(exc)]
        )
        return

    section_match = re.search(
        r"(?ms)^### Build workflow\s*\n(.*?)(?=^### |\Z)",
        content
    )

    if not section_match:
        record(
            "MAQIS-SRC-002",
            "WARN",
            "Build workflow section is missing from project context.",
            [f"Actual workflow SHA: {actual}"]
        )
        return

    sha_match = re.search(
        r"(?m)^Latest inspected file SHA:[ \t]*(?:\r?\n[ \t]*)?([0-9a-f]{40})[ \t]*$",
        section_match.group(1),
        re.IGNORECASE
    )

    if not sha_match:
        record(
            "MAQIS-SRC-002",
            "WARN",
            "Workflow SHA is missing from its context section.",
            [f"Actual workflow SHA: {actual}"]
        )
    elif sha_match.group(1).lower() != actual.lower():
        record(
            "MAQIS-SRC-002",
            "WARN",
            "Context workflow SHA is stale.",
            [
                f"Recorded: {sha_match.group(1)}",
                f"Actual: {actual}",
                "This is a context-integrity warning, not proof of a build failure."
            ]
        )
    else:
        record(
            "MAQIS-SRC-002",
            "PASS",
            "Context workflow SHA matches the current file.",
            [actual]
        )


def check_manifest():
    manifest = ROOT / "app/src/main/AndroidManifest.xml"

    if not manifest.is_file():
        record(
            "MAQIS-AND-001",
            "BLOCKED",
            "Manifest is missing; XML validation cannot run."
        )
        return

    try:
        root = ET.parse(manifest).getroot()
    except (ET.ParseError, OSError) as exc:
        record(
            "MAQIS-AND-001",
            "FAIL",
            "AndroidManifest.xml could not be parsed.",
            [str(exc)]
        )
        return

    if root.tag != "manifest":
        record(
            "MAQIS-AND-001",
            "FAIL",
            "Manifest root element is invalid.",
            [f"Found root: {root.tag}"]
        )
        return

    record(
        "MAQIS-AND-001",
        "PASS",
        "AndroidManifest.xml is valid XML."
    )

    android = "{http://schemas.android.com/apk/res/android}"
    component_tags = {
        "activity",
        "activity-alias",
        "service",
        "receiver",
        "provider",
    }

    declarations = []

    for element in root.iter():
        if element.tag not in component_tags:
            continue

        name = element.attrib.get(android + "name")
        if name:
            declarations.append((element.tag, name))

    seen = set()
    duplicates = set()

    for component_type, name in declarations:
        key = (component_type, name)
        if key in seen:
            duplicates.add(f"{component_type}: {name}")
        seen.add(key)

    if duplicates:
        record(
            "MAQIS-AND-002",
            "FAIL",
            "Repeated declarations of the same component type and name were found.",
            sorted(duplicates)
        )
    else:
        record(
            "MAQIS-AND-002",
            "PASS",
            "No repeated component declarations were detected."
        )

    launchers = set()
    invalid_exported = []

    for activity in root.iter():
        if activity.tag not in ("activity", "activity-alias"):
            continue

        for intent in activity.findall("intent-filter"):
            actions = {
                item.attrib.get(android + "name")
                for item in intent.findall("action")
            }
            categories = {
                item.attrib.get(android + "name")
                for item in intent.findall("category")
            }

            if (
                "android.intent.action.MAIN" in actions
                and "android.intent.category.LAUNCHER" in categories
            ):
                name = activity.attrib.get(android + "name")
                if name:
                    launchers.add(name)

                if activity.attrib.get(android + "exported") != "true":
                    invalid_exported.append(name or "<unnamed>")

    if not launchers:
        record(
            "MAQIS-AND-003",
            "FAIL",
            "No MAIN/LAUNCHER activity or alias was found."
        )
    else:
        record(
            "MAQIS-AND-003",
            "PASS",
            "At least one launcher component was found.",
            sorted(launchers)
        )

        if len(launchers) > 1:
            record(
                "MAQIS-AND-004",
                "WARN",
                "Multiple launcher components exist; this is not automatically invalid.",
                sorted(launchers)
            )
        else:
            record(
                "MAQIS-AND-004",
                "PASS",
                "Exactly one launcher component was found."
            )

    if invalid_exported:
        record(
            "MAQIS-AND-005",
            "FAIL",
            "Launcher components must explicitly declare android:exported=true.",
            invalid_exported
        )
    elif launchers:
        record(
            "MAQIS-AND-005",
            "PASS",
            "Launcher components explicitly declare android:exported=true."
        )


def check_test_coverage_presence():
    candidates = [
        ROOT / "app/src/test",
        ROOT / "app/src/androidTest",
    ]

    found = [
        str(path.relative_to(ROOT))
        for path in candidates
        if path.is_dir()
    ]

    if found:
        record(
            "MAQIS-TST-001",
            "WARN",
            "Test directories exist, but their contents and execution are not verified.",
            found
        )
    else:
        record(
            "MAQIS-TST-001",
            "WARN",
            "No unit or instrumentation test directories were found."
        )


def check_gradle_identity():
    gradle = ROOT / "app/build.gradle"

    if not gradle.is_file():
        record(
            "MAQIS-GRADLE-001",
            "BLOCKED",
            "Gradle configuration is missing."
        )
        return

    try:
        content = gradle.read_text(encoding="utf-8")
    except (OSError, UnicodeError) as exc:
        record(
            "MAQIS-GRADLE-001",
            "BLOCKED",
            "Cannot read Gradle configuration.",
            [str(exc)]
        )
        return

    application_id = re.search(
        r'applicationId\s+["\']([^"\']+)["\']',
        content
    )
    namespace = re.search(
        r'namespace\s+["\']([^"\']+)["\']',
        content
    )

    if not application_id:
        record(
            "MAQIS-GRADLE-001",
            "BLOCKED",
            "Could not reliably read applicationId."
        )
        return

    actual_id = application_id.group(1)

    if actual_id != EXPECTED_APPLICATION_ID:
        record(
            "MAQIS-GRADLE-001",
            "FAIL",
            "Application ID differs from the project's established identity.",
            [
                f"Expected: {EXPECTED_APPLICATION_ID}",
                f"Actual: {actual_id}"
            ]
        )
    else:
        record(
            "MAQIS-GRADLE-001",
            "PASS",
            "Application ID matches the established project identity.",
            [actual_id]
        )

    if not namespace:
        record(
            "MAQIS-GRADLE-002",
            "WARN",
            "Could not reliably read namespace."
        )
    else:
        record(
            "MAQIS-GRADLE-002",
            "PASS",
            "Namespace was read successfully.",
            [namespace.group(1)]
        )



def check_release_version_architecture():
    workflow = ROOT / ".github/workflows/build.yml"
    gradle = ROOT / "app/build.gradle"
    validation = ROOT / ".github/scripts/android-validation.sh"
    legacy_files = [ROOT / "VERSION", ROOT / "VERSION_CODE"]

    if any(path.exists() for path in legacy_files):
        record(
            "MAQIS-REL-001",
            "FAIL",
            "Manual version input files must not exist.",
            [str(path.relative_to(ROOT)) for path in legacy_files if path.exists()]
        )
        return

    try:
        workflow_text = workflow.read_text(encoding="utf-8")
        gradle_text = gradle.read_text(encoding="utf-8")
        validation_text = validation.read_text(encoding="utf-8")
    except (OSError, UnicodeError) as exc:
        record(
            "MAQIS-REL-001",
            "BLOCKED",
            "Release identity sources could not be read.",
            [str(exc)]
        )
        return

    combined = workflow_text + gradle_text + validation_text
    required = {
        "production versionCode comes directly from the workflow run number": 'VERSION_CODE="${GITHUB_RUN_NUMBER:?GITHUB_RUN_NUMBER is required for production builds}"',
        "production versionName is generated from versionCode": 'VERSION_NAME="MONOLITH-$VERSION_CODE"',
        "Gradle consumes the generated versionCode": "MONOLITH_VERSION_CODE",
        "Gradle consumes the generated versionName": "MONOLITH_VERSION_NAME",
        "production signing configuration guard": "MONOLITH_RELEASE_SIGNING_CONFIGURATION_MISSING",
        "production keystore file guard": "MONOLITH_RELEASE_KEYSTORE_FILE_NOT_FOUND",
        "production certificate fingerprint pin": "c46d266242d68dc12282d05f0d5242291b809e2a997d3507665926348fbb9cf6",
        "historical predecessors are downloaded from Actions artifacts": "gh run download",
        "production upgrade validation cannot be disabled by an environment flag": "# Mandatory production upgrade validation: no workflow flag may skip this gate.",
        "workflow grants read access to Actions artifacts": "actions: read",
        "artifact preserves every APK output that was actually produced": "if [ -s \"$APK_PATH\" ]; then",
        "only structurally validated APKs may pass the distribution gate": 'if [ "$APK_STRUCTURALLY_VALIDATED" != "true" ]; then',
        "validated APKs are retained after structural validation": 'if [ -n "${VALIDATED_APK_SHA256:-}" ]; then',
        "non-production validation APKs are explicitly labeled": 'APK_PRESERVATION_REASON="NON_PRODUCTION_VALIDATION_APK_PRESERVED"',
        "artifact APK checksum is rechecked": "APK_CHANGED_AFTER_STRUCTURAL_VALIDATION",
        "artifact APK checksum mismatch is rejected": "PACKAGED_APK_CHECKSUM_MISMATCH",
        "distribution remains gated": 'if [ "$RELEASE_READY" = "true" ]; then',
        "validation artifacts are non-distributable": "DISTRIBUTABLE_APK=NO",
    }
    missing = [name for name, token in required.items() if token not in combined]

    forbidden = []
    if re.search(r"^  allocate-version:", workflow_text, re.M):
        forbidden.append("separate release allocator job remains")
    if re.search(r"^  publish:", workflow_text, re.M):
        forbidden.append("GitHub Release publishing job remains")
    for token, label in [
        ("needs.allocate-version", "build or publish still depends on allocator outputs"),
        ("matching-refs/tags", "workflow still scans all Git tags for version reservation"),
        ("git/refs", "workflow still creates Git refs for version reservation"),
        ("monolith-production-version-allocation", "serialized reservation concurrency remains"),
        ("releases?per_page=100", "workflow still scans the complete release history"),
        ("published-release-tags.txt", "workflow still materializes all published release tags"),
        ("monolith-release-code-", "workflow still uses reserved release tags"),
        ("gh release create", "workflow still publishes GitHub Releases"),
        ("gh release view", "workflow still checks reserved GitHub Releases"),
        ("RELEASE_TAG", "workflow still carries release-tag metadata"),
    ]:
        if token in workflow_text:
            forbidden.append(label)

    forbidden_tokens = {
        "MONOLITH Temporary CI": "temporary CI signing identity",
        "openssl rand": "random temporary keystore generation",
        "dummy.keystore": "dummy signing keystore fallback",
        "force_self_seeded_baseline": "synthetic predecessor controls",
        "baseline_version_code": "manual predecessor version input",
        "previous-main-runs.tsv": "previous-run APK fallback",
        "main-run-": "temporary previous-run baseline",
        'VERSION_CODE="$(date -u +%s)"': "timestamp-based validation identity",
        'VERSION_NAME="MONOLITH-CI-$VERSION_CODE"': "legacy CI label as an APK identity",
    }
    for token, label in forbidden_tokens.items():
        if token in combined:
            forbidden.append(label)

    publish_start = workflow_text.find("  publish:")
    for match in re.finditer(r"contents:\s*write", workflow_text):
        if publish_start < 0 or match.start() < publish_start:
            forbidden.append("write permission is requested outside the publishing job")
            break

    if 'applicationId "com.monolith"' not in gradle_text:
        forbidden.append("established Android applicationId changed")
    if "signingConfig signingConfigs.release" not in gradle_text:
        forbidden.append("production release signing configuration is missing")
    if re.search(r"versionName\s+['\"]2\.8['\"]", gradle_text):
        forbidden.append("fixed versionName remains in Gradle")
    if 'file("${rootDir}/VERSION")' in gradle_text or 'file("${rootDir}/VERSION_CODE")' in gradle_text:
        forbidden.append("Gradle still reads a manual version file")
    if re.search(r"validate_version_transition\s+[0-9]+\s+[0-9]+", validation_text):
        forbidden.append("version-transition self-test uses fixed sample versions")

    build_types_match = re.search(r"buildTypes\s*\{(.*?)\n    \}", gradle_text, re.S)
    if build_types_match and re.search(
        r"debug\s*\{[^}]*signingConfig\s+signingConfigs\.release",
        build_types_match.group(1),
        re.S
    ):
        forbidden.append("debug build type reuses production signing configuration")

    if missing or forbidden:
        record(
            "MAQIS-REL-001",
            "FAIL",
            "Direct workflow-run identity and production artifact boundaries are incomplete.",
            [*(f"Missing: {item}" for item in missing), *forbidden]
        )
    else:
        record(
            "MAQIS-REL-001",
            "PASS",
            "Direct run-number identity, original signing, and artifact boundaries are enforced.",
            [
                "No separate version allocator, reservation refs, or GitHub Release publishing job",
                "Production versionCode equals GITHUB_RUN_NUMBER",
                "Production versionName is generated automatically",
                "Original production signing certificate is pinned",
                "Structurally validated APK is retained independently of later gates",
                "Official distribution still requires release readiness"
            ]
        )

def write_reports():
    REPORT_DIR.mkdir(parents=True, exist_ok=True)

    statuses = ("PASS", "WARN", "FAIL", "BLOCKED")

    summary = {
        "system": "MONOLITH Adversarial Quality & Integrity System",
        "version": VERSION,
        "checks": len(results),
        "counts": {
            status: sum(
                1 for item in results
                if item["status"] == status
            )
            for status in statuses
        },
        "results": results
    }

    (REPORT_DIR / "report.json").write_text(
        json.dumps(summary, indent=2, ensure_ascii=False),
        encoding="utf-8"
    )

    lines = [
        "# MONOLITH MAQIS Report",
        "",
        f"- Version: {VERSION}",
        f"- Checks: {summary['checks']}",
    ]

    for status in statuses:
        lines.append(f"- {status}: {summary['counts'][status]}")

    lines.append("")

    for item in results:
        lines.extend([
            f"## {item['status']} — {item['code']}",
            item["message"],
        ])
        lines.extend(
            f"- {entry}" for entry in item["evidence"]
        )
        lines.append("")

    (REPORT_DIR / "report.md").write_text(
        "\n".join(lines),
        encoding="utf-8"
    )


def main():
    checks = [
        check_required_files,
        check_context_sha,
        check_manifest,
        check_test_coverage_presence,
        check_gradle_identity,
        check_release_version_architecture,
    ]

    for check in checks:
        try:
            check()
        except Exception as exc:
            record(
                "MAQIS-ENGINE-001",
                "BLOCKED",
                f"Check crashed: {check.__name__}",
                [f"{type(exc).__name__}: {exc}"]
            )

    try:
        write_reports()
    except Exception as exc:
        print(
            f"[BLOCKED] MAQIS-REPORT-001: "
            f"Could not write reports: {type(exc).__name__}: {exc}"
        )
        return 2

    for item in results:
        print(
            f"[{item['status']}] "
            f"{item['code']}: {item['message']}"
        )

    print(f"\nReports: {REPORT_DIR}")

    if any(item["status"] == "FAIL" for item in results):
        return 1

    if any(item["status"] == "BLOCKED" for item in results):
        return 2

    return 0


if __name__ == "__main__":
    sys.exit(main())
