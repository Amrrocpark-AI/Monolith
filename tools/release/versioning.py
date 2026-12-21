#!/usr/bin/env python3
"""Deterministic MONOLITH release version selection.

The Android versionName is advanced once per successfully published release:
2.8 -> 2.9 -> 2.10. Legacy tags such as v1.0.1880 are intentionally ignored.
versionCode remains the monotonically increasing GitHub Actions run number.
"""
from __future__ import annotations

import argparse
import json
import re
import sys
from pathlib import Path
from typing import Any

VERSION_RE = re.compile(r"^v(?P<major>0|[1-9][0-9]*)\.(?P<minor>0|[1-9][0-9]*)$")


def parse_version(value: str) -> tuple[int, int]:
    match = re.fullmatch(r"(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)", value)
    if not match:
        raise ValueError(f"Invalid MONOLITH versionName: {value!r}; expected MAJOR.MINOR")
    return int(match.group(1)), int(match.group(2))


def next_version(releases: list[dict[str, Any]], initial_version: str = "2.8") -> str:
    current = parse_version(initial_version)
    published: list[tuple[int, int]] = []

    for release in releases:
        if release.get("draft") is True or release.get("prerelease") is True:
            continue
        if not release.get("published_at"):
            continue
        tag = str(release.get("tag_name", ""))
        match = VERSION_RE.fullmatch(tag)
        if match:
            published.append((int(match.group("major")), int(match.group("minor"))))

    if published:
        current = max([current, *published])

    return f"{current[0]}.{current[1] + 1}"


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--releases-json")
    parser.add_argument("--releases-json-stdin", action="store_true")
    parser.add_argument("--run-number", required=True, type=int)
    parser.add_argument("--initial-version", default="2.8")
    parser.add_argument("--output", default="")
    args = parser.parse_args()

    if args.run_number < 1:
        parser.error("--run-number must be a positive integer")

    try:
        if args.releases_json_stdin:
            raw_releases = sys.stdin.read()
        elif args.releases_json is not None:
            raw_releases = args.releases_json
        else:
            raise ValueError("Provide --releases-json or --releases-json-stdin")
        releases = json.loads(raw_releases)
        if not isinstance(releases, list):
            raise ValueError("GitHub releases response must be a JSON array")
        version_name = next_version(releases, args.initial_version)
    except (json.JSONDecodeError, ValueError) as exc:
        print(f"RELEASE_VERSION_RESOLUTION_FAILED: {exc}", file=sys.stderr)
        return 2

    output = f"version_name={version_name}\nversion_code={args.run_number}\n"
    if args.output:
        Path(args.output).write_text(output, encoding="utf-8")
    else:
        sys.stdout.write(output)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
