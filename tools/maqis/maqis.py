
#!/usr/bin/env python3
"""
MONOLITH Adversarial Quality & Integrity System (MAQIS)
Initial source-integrity scanner.
Uses Python standard library only.
"""

from __future__ import annotations

import hashlib
import json
import re
import subprocess
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
REPORT_DIR = ROOT / "build" / "reports" / "maqis"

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
    except Exception:
        return None


def check_required_files():
    required = [
        ".github/workflows/build.yml",
        "MONOLITH_CONTEXT.md",
        "app/build.gradle",
        "app/src/main/AndroidManifest.xml",
    ]

    missing = [p for p in required if not (ROOT / p).is_file()]

    if missing:
        record("MAQIS-SRC-001", "FAIL",
               "Required project files are missing.", missing)
    else:
        record("MAQIS-SRC-001", "PASS",
               "Required project files exist.")


def check_context_sha():
    context = ROOT / "MONOLITH_CONTEXT.md"
    workflow = ROOT / ".github/workflows/build.yml"

    if not context.is_file() or not workflow.is_file():
        record("MAQIS-SRC-002", "BLOCKED",
               "Cannot compare context and workflow.")
        return

    actual = git_blob_sha(workflow)

    if not actual:
        record("MAQIS-SRC-002", "BLOCKED",
               "Git could not calculate workflow blob SHA.")
        return

    text = context.read_text(encoding="utf-8")

    match = re.search(
        r"Latest inspected file SHA:\s*([0-9a-f]{40})",
        text,
        re.IGNORECASE
    )

    if not match:
        record("MAQIS-SRC-002", "WARN",
               "Context does not contain a recognized workflow SHA.",
               [f"Actual SHA: {actual}"])
    elif match.group(1).lower() != actual.lower():
        record("MAQIS-SRC-002", "WARN",
               "Context workflow SHA is stale.",
               [f"Recorded: {match.group(1)}",
                f"Actual: {actual}"])
    else:
        record("MAQIS-SRC-002", "PASS",
               "Context workflow SHA matches the current file.",
               [actual])


def check_manifest():
    manifest = ROOT / "app/src/main/AndroidManifest.xml"

    if not manifest.is_file():
        return

    try:
        tree = ET.parse(manifest)
        root = tree.getroot()
    except ET.ParseError as exc:
        record("MAQIS-AND-001", "FAIL",
               "AndroidManifest.xml is invalid XML.", [str(exc)])
        return

    android = "{http://schemas.android.com/apk/res/android}"
    components = []

    for element in root.iter():
        if element.tag in ("activity", "service", "receiver", "provider"):
            name = element.attrib.get(android + "name")
            if name:
                components.append(name)

    duplicates = sorted({
        name for name in components
        if components.count(name) > 1
    })

    if duplicates:
        record("MAQIS-AND-002", "FAIL",
               "Duplicate Android component declarations detected.",
               duplicates)
    else:
        record("MAQIS-AND-002", "PASS",
               "No duplicate component declarations detected.")

    launchers = []

    for activity in root.findall(".//activity"):
        for intent in activity.findall("intent-filter"):
            actions = [
                item.attrib.get(android + "name")
                for item in intent.findall("action")
            ]
            categories = [
                item.attrib.get(android + "name")
                for item in intent.findall("category")
            ]

            if ("android.intent.action.MAIN" in actions
                    and "android.intent.category.LAUNCHER" in categories):
                launchers.append(activity.attrib.get(android + "name"))

    if len(launchers) == 1:
        record("MAQIS-AND-003", "PASS",
               "Exactly one launcher activity was declared.", launchers)
    else:
        record("MAQIS-AND-003", "FAIL",
               "Launcher activity declaration is missing or ambiguous.",
               launchers)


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
        record("MAQIS-TST-001", "PASS",
               "Test source directories exist.", found)
    else:
        record("MAQIS-TST-001", "WARN",
               "No unit or Android instrumentation test directories found.")


def check_gradle_identity():
    gradle = ROOT / "app/build.gradle"

    if not gradle.is_file():
        return

    content = gradle.read_text(encoding="utf-8")

    application_id = re.search(
        r'applicationId\s+["\']([^"\']+)["\']',
        content
    )

    namespace = re.search(
        r'namespace\s+["\']([^"\']+)["\']',
        content
    )

    if not application_id or not namespace:
        record("MAQIS-GRADLE-001", "WARN",
               "Could not reliably read namespace and applicationId.")
        return

    if application_id.group(1) != namespace.group(1):
        record("MAQIS-GRADLE-001", "WARN",
               "Namespace and applicationId differ.",
               [f"namespace={namespace.group(1)}",
                f"applicationId={application_id.group(1)}"])
    else:
        record("MAQIS-GRADLE-001", "PASS",
               "Namespace and applicationId match.",
               [application_id.group(1)])


def write_reports():
    REPORT_DIR.mkdir(parents=True, exist_ok=True)

    summary = {
        "system": "MONOLITH Adversarial Quality & Integrity System",
        "version": "0.1.0",
        "checks": len(results),
        "counts": {
            status: sum(1 for item in results
                        if item["status"] == status)
            for status in ("PASS", "WARN", "FAIL", "BLOCKED")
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
        f"- Checks: {summary['checks']}",
        f"- PASS: {summary['counts']['PASS']}",
        f"- WARN: {summary['counts']['WARN']}",
        f"- FAIL: {summary['counts']['FAIL']}",
        f"- BLOCKED: {summary['counts']['BLOCKED']}",
        "",
    ]

    for item in results:
        lines.extend([
            f"## {item['status']} — {item['code']}",
            item["message"],
        ])
        lines.extend(f"- {entry}" for entry in item["evidence"])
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

    write_reports()

    for item in results:
        print(
            f"[{item['status']}] "
            f"{item['code']}: {item['message']}"
        )

    print(f"\nReports: {REPORT_DIR}")

    if any(item["status"] == "FAIL" for item in results):
        return 1

    return 0


if __name__ == "__main__":
    sys.exit(main())
