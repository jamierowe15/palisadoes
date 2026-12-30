# <a href="../README.md"><img src="../docs/art/icon-workflow.svg" width="40" align="center" alt="Back to the main page"></a> Services

| Module | What it does | Start reading here |
|---|---|---|
| [core](core) | The rules, with no libraries at all | [JournalEntry](core/src/main/java/ca/palisadoes/core/JournalEntry.java) |
| [starter](starter) | What every service shares: security, errors, outbox, Kafka retries | [PlatformAutoConfiguration](starter/src/main/java/ca/palisadoes/starter/PlatformAutoConfiguration.java) |
| [ledger-service](ledger-service) | Accounts, bookings, redemptions, audit log | [Bookkeeper](ledger-service/src/main/java/ca/palisadoes/ledger/Bookkeeper.java) |
| [payments-service](payments-service) | The mint process, approvals, IBM MQ, reconciliation | [MintWorkflowImpl](payments-service/src/main/java/ca/palisadoes/payments/MintWorkflowImpl.java) |
| [chain-gateway](chain-gateway) | Signing, sending, following and indexing transactions | [TransactionDesk](chain-gateway/src/main/java/ca/palisadoes/chain/TransactionDesk.java) |
| [benchmarks](benchmarks) | JMH measurements | [CoreBenchmarks](benchmarks/src/main/java/ca/palisadoes/benchmarks/CoreBenchmarks.java) |

`mvn verify` runs everything. Tests ending in `Test` need nothing. Those ending in `IT` start real PostgreSQL, Kafka, IBM MQ and Anvil containers.

[← Back to the main page](../README.md)

<!-- SPDX-FileCopyrightText: 2026 Jamie Rowe -->
<!-- SPDX-License-Identifier: MIT -->
