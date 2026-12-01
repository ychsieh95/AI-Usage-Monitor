#!/usr/bin/env python3
"""Checks the bilingual update-history pairs: matching structure, alphabetical order, and app/project separation."""
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent / "docs" / "update-history"
PROJECT_ONLY = re.compile(r"\b(AGENTS\.md|CLAUDE\.md|README|tools/|Gradle wrapper|unit tests?|coding-agent)\b", re.I)


def parse(path: Path):
    versions, current = [], None
    for line in path.read_text(encoding="utf-8").splitlines():
        if line.startswith("## "):
            current = [line[3:].strip(), []]
            versions.append(current)
        elif line.startswith("### "):
            if current is None:
                raise SystemExit(f"{path}: entry before any version group")
            current[1].append(line[4:].strip())
        elif line.startswith("#### "):
            raise SystemExit(f"{path}: unexpected heading level: {line}")
    return versions


def main() -> int:
    errors = []
    for kind in ("app", "project"):
        en_path, zh_path = ROOT / kind / "README.en-US.md", ROOT / kind / "README.zh-TW.md"
        en, zh = parse(en_path), parse(zh_path)
        if len(en) != len(zh):
            errors.append(f"{kind}: version count differs ({len(en)} vs {len(zh)})")
        for (ev, ee), (zv, ze) in zip(en, zh):
            ev_norm = ev.replace("Unreleased", "未發行")
            if ev_norm != zv:
                errors.append(f"{kind}: version heading mismatch: '{ev}' vs '{zv}'")
            if len(ee) != len(ze):
                errors.append(f"{kind} {ev}: entry count differs ({len(ee)} vs {len(ze)})")
            if ee != sorted(ee, key=str.casefold):
                errors.append(f"{kind} {ev}: entries not sorted alphabetically by English title")
        if kind == "app":
            for line in en_path.read_text(encoding="utf-8").splitlines():
                if not line.startswith("#") and PROJECT_ONLY.search(line):
                    errors.append(f"app history mentions project-only work: {line[:80]}")
                if "`" in line and not line.startswith("#"):
                    errors.append(f"app history body must be plain text (no code spans): {line[:80]}")
    for e in errors:
        print(f"history check: {e}", file=sys.stderr)
    if not errors:
        print("history check: OK")
    return 1 if errors else 0


if __name__ == "__main__":
    sys.exit(main())
