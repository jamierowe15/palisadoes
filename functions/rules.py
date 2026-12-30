# SPDX-FileCopyrightText: 2026 Jamie Rowe
# SPDX-License-Identifier: MIT
import json
from collections import Counter
from collections.abc import Iterable


def read_notice(body: bytes) -> dict:
    notice = json.loads(body)
    if not notice.get("id"):
        raise ValueError("Notice has no id")
    if notice.get("status") not in {"SETTLED", "REJECTED", "RELEASED"}:
        raise ValueError(f"Unknown status {notice.get('status')}")
    return notice


def is_statement(subject: str) -> bool:
    """Only camt.053 files in the statements container count. Anything else there is a mistake or an attack."""
    return "/containers/statements/" in subject and subject.lower().endswith(".camt053.xml")


def count_by_action(bodies: Iterable[bytes]) -> Counter:
    """One unreadable event must not stop the stream, so it is counted and passed over."""
    counts: Counter = Counter()
    for body in bodies:
        try:
            counts[json.loads(body)["outcome"]] += 1
        except (ValueError, KeyError, TypeError):
            counts["unreadable"] += 1
    return counts
