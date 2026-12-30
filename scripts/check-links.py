#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Jamie Rowe
# SPDX-License-Identifier: MIT
"""Fails if a link in the documents points to a missing file, or if a picture can be clicked but leads nowhere useful."""
import json
import re
import subprocess
import sys
from pathlib import Path

files = {Path(f) for f in subprocess.run(["git", "ls-files"], capture_output=True, text=True, check=True).stdout.split("\n") if f}
known = files | {parent for f in files for parent in f.parents}
problems = []
for page in sorted(f for f in files if f.suffix == ".md"):
    text = re.sub(r"```.*?```", "", page.read_text(encoding="utf-8"), flags=re.S)
    pictures = re.findall(r"<img[^>]*>", text)
    linked = re.findall(r'<a href="[^"]+">(<img[^>]*>)</a>', text)
    problems += [f"{page}: picture without a link: {p[:80]}" for p in pictures if p not in linked]
    for target in re.findall(r"\]\(([^)\s]+)\)", text) + re.findall(r'(?:href|src)="([^"]+)"', text):
        if re.match(r"https?:|#", target) or re.search(r"\.\./(actions|issues|security/advisories)", target):
            continue
        parts = []
        for part in (page.parent / target.split("#")[0]).parts:
            if part == "..":
                parts.pop() if parts else problems.append(f"{page}: leaves the repository: {target}")
            else:
                parts.append(part)
        if "#" in target and Path(*parts) in files and f'name="{target.split("#")[1]}"' not in Path(*parts).read_text(encoding="utf-8"):
            problems.append(f"{page}: missing section: {target}")
        if Path(*parts) not in known:
            problems.append(f"{page}: missing file: {target}")
skills = Path("docs/skills.md").read_text(encoding="utf-8")
for row in json.loads(Path("docs/coverage.json").read_text(encoding="utf-8")):
    if f"| {row['skill']} | [{row['proof']}](../{row['link']})" not in skills:
        problems.append(f"docs/skills.md: missing or out of date: {row['skill']}")
    if Path(row["link"]) not in known:
        problems.append(f"docs/coverage.json: missing file: {row['link']}")
print("\n".join(problems) or "Every link works, and every picture leads somewhere.")
sys.exit(bool(problems))
