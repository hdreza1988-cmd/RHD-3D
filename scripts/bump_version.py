#!/usr/bin/env python3
"""
Reusable semantic version bump script for RHD-3D.
Reads /version.properties, enforces idempotent batch IDs to prevent duplicate bumps,
increments MAJOR.MINOR.PATCH and monotonic VERSION_CODE, updates version.properties,
and prepends an entry to CHANGELOG.md.
"""

from __future__ import annotations

import argparse
from datetime import date
from pathlib import Path
import sys


def parse_properties(path: Path) -> dict[str, str]:
    props: dict[str, str] = {}
    if not path.exists():
        raise FileNotFoundError(f"Missing authoritative version file: {path}")
    for raw in path.read_text(encoding="utf-8").splitlines():
        line = raw.strip()
        if not line or line.startswith("#") or "=" not in line:
            continue
        k, v = line.split("=", 1)
        props[k.strip()] = v.strip()
    return props


def write_properties(path: Path, props: dict[str, str]) -> None:
    content = (
        "# Authoritative version source for RHD-3D.\n"
        "# Updated via scripts/bump_version.py once per completed change batch.\n"
        f"VERSION_MAJOR={props['VERSION_MAJOR']}\n"
        f"VERSION_MINOR={props['VERSION_MINOR']}\n"
        f"VERSION_PATCH={props['VERSION_PATCH']}\n"
        f"VERSION_CODE={props['VERSION_CODE']}\n"
        f"LAST_BATCH_ID={props['LAST_BATCH_ID']}\n"
    )
    path.write_text(content, encoding="utf-8")


def update_changelog(changelog_path: Path, version_name: str, version_code: int, summary: str) -> None:
    today = date.today().isoformat()
    entry = f"## [{version_name}] (Code {version_code}) - {today}\n- {summary}\n\n"
    if not changelog_path.exists():
        changelog_path.write_text(f"# Changelog\n\n{entry}", encoding="utf-8")
        return

    existing = changelog_path.read_text(encoding="utf-8")
    marker = "\n## ["
    idx = existing.find(marker)
    if idx != -1:
        updated = existing[: idx + 1] + entry + existing[idx + 1 :]
    else:
        updated = existing.rstrip() + "\n\n" + entry
    changelog_path.write_text(updated, encoding="utf-8")


def bump_version(
    root_dir: Path,
    bump_type: str,
    batch_id: str,
    summary: str,
) -> tuple[bool, str, int]:
    props_path = root_dir / "version.properties"
    changelog_path = root_dir / "CHANGELOG.md"
    props = parse_properties(props_path)

    major = int(props["VERSION_MAJOR"])
    minor = int(props["VERSION_MINOR"])
    patch = int(props["VERSION_PATCH"])
    code = int(props["VERSION_CODE"])
    last_batch = props.get("LAST_BATCH_ID", "")

    if batch_id and batch_id == last_batch:
        current_name = f"{major}.{minor}.{patch}"
        return (False, current_name, code)

    if bump_type == "major":
        major += 1
        minor = 0
        patch = 0
    elif bump_type == "minor":
        minor += 1
        patch = 0
    elif bump_type == "patch":
        patch += 1
    else:
        raise ValueError(f"Unsupported bump type: {bump_type}")

    code += 1
    new_name = f"{major}.{minor}.{patch}"

    props["VERSION_MAJOR"] = str(major)
    props["VERSION_MINOR"] = str(minor)
    props["VERSION_PATCH"] = str(patch)
    props["VERSION_CODE"] = str(code)
    props["LAST_BATCH_ID"] = batch_id

    write_properties(props_path, props)
    update_changelog(changelog_path, new_name, code, summary)
    return (True, new_name, code)


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="Increment RHD-3D semantic version and changelog.")
    parser.add_argument("--type", choices=["patch", "minor", "major"], required=True)
    parser.add_argument("--batch-id", required=True, help="Unique identifier preventing duplicate bumps.")
    parser.add_argument("--summary", required=True, help="Changelog summary line.")
    parser.add_argument("--root", default=str(Path(__file__).resolve().parent.parent))
    args = parser.parse_args(argv)

    changed, name, code = bump_version(
        root_dir=Path(args.root),
        bump_type=args.type,
        batch_id=args.batch_id.strip(),
        summary=args.summary.strip(),
    )
    if changed:
        print(f"BUMPED versionName={name} versionCode={code} batch={args.batch_id}")
    else:
        print(f"SKIPPED duplicate batch={args.batch_id} versionName={name} versionCode={code}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
