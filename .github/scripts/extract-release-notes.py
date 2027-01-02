#!/usr/bin/env python3
"""Extract a release section from a changelog file by heading prefix."""

import re
import sys
from pathlib import Path


def extract_section(text: str, prefix: str) -> str:
    pattern = re.compile(rf"^## {re.escape(prefix)}(?:\s|\(|$)")
    lines = text.splitlines()
    collecting = False
    collected: list[str] = []

    for line in lines:
        if line.startswith("## "):
            if collecting:
                break
            if pattern.match(line):
                collecting = True
            continue
        if collecting:
            collected.append(line)

    return "\n".join(collected).strip()


def main() -> int:
    if len(sys.argv) != 3:
        print(f"Usage: {sys.argv[0]} <changelog_path> <section_prefix>", file=sys.stderr)
        return 1

    changelog_path = Path(sys.argv[1])
    if not changelog_path.is_file():
        return 0

    section = extract_section(changelog_path.read_text(encoding="utf-8"), sys.argv[2])
    if section:
        print(section)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
