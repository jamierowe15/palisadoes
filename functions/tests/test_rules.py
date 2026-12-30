# SPDX-FileCopyrightText: 2026 Jamie Rowe
# SPDX-License-Identifier: MIT
import sys
from pathlib import Path

import pytest

sys.path.insert(0, str(Path(__file__).parents[1]))
import rules  # noqa: E402


def test_notice_must_be_complete():
    assert rules.read_notice(b'{"id":"p1","status":"SETTLED"}')["id"] == "p1"
    for bad in (b"{}", b'{"id":"p1","status":"MAYBE"}', b"not json"):
        with pytest.raises(ValueError):
            rules.read_notice(bad)


def test_only_statement_files_count():
    prefix = "/blobServices/default/containers/statements/blobs/"
    assert rules.is_statement(prefix + "2027-01-04.camt053.xml")
    assert not rules.is_statement(prefix + "malware.exe")
    assert not rules.is_statement("/blobServices/default/containers/other/blobs/x.camt053.xml")


def test_one_bad_event_does_not_stop_the_stream():
    counts = rules.count_by_action([b'{"outcome":"done"}', b"broken", b'{"outcome":"refused"}', b"[]"])
    assert counts == {"done": 1, "refused": 1, "unreadable": 2}


def test_functions_are_registered():
    pytest.importorskip("azure.functions")
    import function_app
    assert {f.get_function_name() for f in function_app.app.get_functions()} == {
        "payment_notice", "statement_arrived", "audit_stream"}
