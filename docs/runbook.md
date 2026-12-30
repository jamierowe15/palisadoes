# <a href="README.md"><img src="art/icon-info.svg" width="40" align="center" alt="All documents"></a> Runbook

**Targets.** 99.9% of payment requests answered, 95% within 750 ms (tested at 2 payments a second for each processor). Settlement within 60 seconds while the chain is healthy.

First look: Grafana on port 3000, Temporal on port 8233. A payment `p1` is the workflow `mint-p1`.

| Sign | Likely cause | Do |
|---|---|---|
| Payments stay `HELD` | Gateway or chain down | Check the circuit breaker panel, then `eth_blockNumber` on two validators. Payments resume alone |
| Payments stay `MINTING` | Fewer than three validators, or a stuck transaction | Count validators. Look for "Raised the fee" in the gateway log |
| `X.dead` topic is growing | A producer changed its format | Read one message. Fix the reader, then send the messages again: repeats are safe |
| Messages on `DEV.QUEUE.2` | Unreadable or failing pacs.008 | The sender already has a rejection. Correct and resend under a new id |
| Callers waiting for a connection | Slow query, or a long transaction | `select * from pg_stat_activity`. Do not just enlarge the pool |
| Reconciliation: missing in ledger | Tokens or cash with no booking | **Pause the token first**, then investigate |
| Audit log not intact | Someone edited the table | Keep the database as it is. Security incident |

**Never** release a hold by hand because a mint "looks" stuck. If the mint lands later, the money exists twice.

## Restore

`e2e.py` rehearses this on every run: dump, restore to a new database, and compare every balance. After a real
restore, run reconciliation before opening for payments, because the chain may know of mints that the backup does not.

## Incident report: the drill "payments service killed mid-payment"

- **Impact:** new requests failed until the restart. No money was lost or doubled.
- **Timeline:** hold booked, service killed, service started, workflow resumed at the mint, payment settled.
- **Cause:** planted.
- **Why it was safe:** Temporal stored the finished hold, so only the mint was repeated, and a repeated mint finds the first one.
- **Action:** run two instances, so a crash is not visible to customers. The Helm chart does.

## Taking in third-party software

Before Temporal, Grafana or anything like it goes in: licence, pinned version, who fixes it and how fast, which ports
and permissions, where it keeps data, how to back it up, how to upgrade, and how to remove it.

---

[Back: Security](security.md) · [Front page](../README.md) · [Next: Azure](azure.md)

<!-- SPDX-FileCopyrightText: 2026 Jamie Rowe -->
<!-- SPDX-License-Identifier: MIT -->
