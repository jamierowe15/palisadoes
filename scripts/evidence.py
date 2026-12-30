#!/usr/bin/env python3
# SPDX-FileCopyrightText: 2026 Jamie Rowe
# SPDX-License-Identifier: MIT
"""Turns JUnit XML and JMH JSON into a short Markdown report. Usage: evidence.py <services-dir> <jmh.json>"""
import json
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

services, jmh = Path(sys.argv[1]), Path(sys.argv[2])
lines = ["| Module | Test | Result |", "|---|---|---|"]
total = failed = 0
for report in sorted(services.glob("*/target/*-reports/TEST-*.xml")):
    for case in ET.parse(report).getroot().iter("testcase"):
        total += 1
        bad = case.find("failure") is not None or case.find("error") is not None
        skipped = case.find("skipped") is not None
        failed += bad
        words = re.sub(r"(?<=[a-z0-9])(?=[A-Z])", " ", case.get("name").removesuffix("()")).lower()
        lines.append(f"| {report.parts[-4]} | {words} | {'❌' if bad else '⏭️' if skipped else '✅'} |")
lines.insert(0, f"**{total - failed} of {total} tests passed**\n")
if jmh.exists():
    lines += ["", "| Benchmark | Average | Unit |", "|---|---:|---|"]
    for result in json.loads(jmh.read_text()):
        metric = result["primaryMetric"]
        lines.append(f"| {result['benchmark'].split('.')[-1]} | {metric['score']:.3f} | {metric['scoreUnit']} |")
Path("evidence").mkdir(exist_ok=True)
Path("evidence/services.md").write_text("\n".join(lines) + "\n", encoding="utf-8")
