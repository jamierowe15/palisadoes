<a href="README.md"><img src="../art/tiles/postgresql.svg" width="120" alt="PostgreSQL. Opens the tour"></a>

# PostgreSQL

Holds the accounts and bookings, and checks the money rules a second time.

- At commit, every booking must add up to zero
- A customer's balance can never go below zero
- A backup is restored and compared on every run

## Open it

- [The ledger tables](../../services/ledger-service/src/main/resources/db/migration/V1__ledger.sql)
- [Indexes, deadlocks and write skew](../../performance/sql-drills.sh)
- [How to restore](../../docs/runbook.md)

**Tested by** [The database drills](../../performance/sql-drills.sh)

---

[Back: IBM MQ](ibm-mq.md) · [Front page](../../README.md) · [Next: Solidity](solidity.md)

<!-- SPDX-FileCopyrightText: 2026 Jamie Rowe -->
<!-- SPDX-License-Identifier: MIT -->
