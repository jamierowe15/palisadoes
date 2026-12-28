#!/usr/bin/env python3
"""Prints which skills this run proved. A row is green only if the job behind it really ran and passed."""
import datetime
import json
import os
from pathlib import Path

ICON = {"success": "✅", "failure": "❌", "cancelled": "⏹️", "skipped": "⏭️"}
needs = {name: job["result"] for name, job in json.loads(os.environ["NEEDS"]).items()}
rows = json.loads(Path("docs/coverage.json").read_text(encoding="utf-8"))

runnable = [r for r in rows if r["job"] in needs]
passed = [r for r in runnable if needs[r["job"]] == "success"]
base = "{}/{}/blob/main".format(os.environ.get("GITHUB_SERVER_URL", ""), os.environ.get("GITHUB_REPOSITORY", ""))

# The same results as data, for the website.
site = {
    "at": datetime.datetime.now(datetime.timezone.utc).isoformat(timespec="seconds"),
    "run": "{GITHUB_SERVER_URL}/{GITHUB_REPOSITORY}/actions/runs/{GITHUB_RUN_ID}".format_map(
        {**dict.fromkeys(("GITHUB_SERVER_URL", "GITHUB_REPOSITORY", "GITHUB_RUN_ID"), ""), **os.environ}),
    "passed": len(passed),
    "runnable": len(runnable),
    "rows": [{**r, "result": needs.get(r["job"], r["job"])} for r in rows],
}
Path("scoreboard.json").write_text(json.dumps(site, ensure_ascii=False), encoding="utf-8")

print(f"# Palisadoes scoreboard\n\n**{len(passed)} of {len(runnable)} automated proofs passed in this run.**")
area = None
for row in rows:
    if row["area"] != area:
        area = row["area"]
        print(f"\n### {area}\n\n| | Skill | Where it is proven |\n|---|---|---|")
    icon = ICON[needs[row["job"]]] if row["job"] in needs else {"azure": "☁️", "written": "📄"}[row["job"]]
    print(f"| {icon} | {row['skill']} | [{row['proof']}]({base}/{row['link']}) |")
print("\n☁️ runs in the separate Azure workflow. 📄 is written work, not something a test can prove.")
for name in ("e2e", "load", "kubernetes", "drills-jvm", "drills-sql", "contracts", "release", "services"):
    file = Path("evidence", f"{name}.md")
    if file.exists():
        print(f"\n<details><summary>{name}</summary>\n\n{file.read_text(encoding='utf-8')}\n</details>")
