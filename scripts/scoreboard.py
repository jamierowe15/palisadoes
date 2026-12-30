#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Jamie Rowe
# SPDX-License-Identifier: MIT
"""Prints which skills this run proved. A row is green only if the job behind it really ran and passed."""
import datetime
import json
import os
from pathlib import Path

ICON = {"success": "✅", "failure": "❌", "cancelled": "⏹️", "skipped": "⏭️"}
needs = {name: job["result"] for name, job in json.loads(os.environ["NEEDS"]).items()}
rows = json.loads(Path("docs/coverage.json").read_text(encoding="utf-8"))

drills = Path("evidence/kubernetes.md")
drills = drills.read_text(encoding="utf-8") if drills.exists() else ""


def result(row):
    """A job can pass and still skip a drill, so a row that names its drill needs that drill's own tick."""
    job = needs[row["job"]]
    return "skipped" if job == "success" and "drill" in row and f"✅ {row['drill']}" not in drills else job


runnable = [r for r in rows if r["job"] in needs]
passed = [r for r in runnable if result(r) == "success"]
base = "{}/{}/blob/main".format(os.environ.get("GITHUB_SERVER_URL", ""), os.environ.get("GITHUB_REPOSITORY", ""))

# The same results as data, for the website.
site = {
    "at": datetime.datetime.now(datetime.timezone.utc).isoformat(timespec="seconds"),
    "run": "{GITHUB_SERVER_URL}/{GITHUB_REPOSITORY}/actions/runs/{GITHUB_RUN_ID}".format_map(
        {**dict.fromkeys(("GITHUB_SERVER_URL", "GITHUB_REPOSITORY", "GITHUB_RUN_ID"), ""), **os.environ}),
    "passed": len(passed),
    "runnable": len(runnable),
    "rows": [{**r, "result": result(r) if r["job"] in needs else r["job"]} for r in rows],
}
Path("scoreboard.json").write_text(json.dumps(site, ensure_ascii=False), encoding="utf-8")

print(f"# Palisadoes scoreboard\n\n**{len(passed)} of {len(runnable)} automated proofs passed in this run.**")
area = None
for row in rows:
    if row["area"] != area:
        area = row["area"]
        print(f"\n### {area}\n\n| | Skill | Where it is proven |\n|---|---|---|")
    icon = ICON[result(row)] if row["job"] in needs else {"azure": "☁️", "written": "📄"}[row["job"]]
    print(f"| {icon} | {row['skill']} | [{row['proof']}]({base}/{row['link']}) |")
print("\n☁️ runs in the separate Azure workflow. 📄 is written work, not something a test can prove. ⏭️ was skipped: it needs a public repository.")
for name in ("e2e", "load", "kubernetes", "drills-jvm", "drills-sql", "contracts", "release", "services"):
    file = Path("evidence", f"{name}.md")
    if file.exists():
        print(f"\n<details><summary>{name}</summary>\n\n{file.read_text(encoding='utf-8')}\n</details>")
