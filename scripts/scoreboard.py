#!/usr/bin/env python3
"""Prints which skills this run proved. A row is green only if the job behind it really ran and passed."""
import json
import os
from pathlib import Path

ICON = {"success": "✅", "failure": "❌", "cancelled": "⏹️", "skipped": "⏭️"}
needs = {name: job["result"] for name, job in json.loads(os.environ["NEEDS"]).items()}
rows = json.loads(Path("docs/coverage.json").read_text(encoding="utf-8"))

runnable = [r for r in rows if r["job"] in needs]
passed = [r for r in runnable if needs[r["job"]] == "success"]
print(f"# Palisadoes scoreboard\n\n**{len(passed)} of {len(runnable)} automated proofs passed in this run.**")
area = None
for row in rows:
    if row["area"] != area:
        area = row["area"]
        print(f"\n### {area}\n\n| | Skill | Where it is proven |\n|---|---|---|")
    icon = ICON[needs[row["job"]]] if row["job"] in needs else {"azure": "☁️", "written": "📄"}[row["job"]]
    print(f"| {icon} | {row['skill']} | {row['proof']} |")
print("\n☁️ runs in the separate Azure workflow. 📄 is written work, not something a test can prove.")
for name in ("e2e", "load", "kubernetes", "drills-jvm", "drills-sql", "contracts", "release", "services"):
    file = Path("evidence", f"{name}.md")
    if file.exists():
        print(f"\n<details><summary>{name}</summary>\n\n{file.read_text(encoding='utf-8')}\n</details>")
