# <a href="README.md"><img src="art/icon-folder.svg" width="40" align="center" alt="All documents"></a> Design

**Goal.** Every token is backed by exactly one cent held in the ledger, whatever fails.

<a href="tour/services.md"><img src="art/architecture.svg" alt="Architecture diagram. Opens the services page" width="100%"></a>

## Services

| Service | Owns | Talks to |
|---|---|---|
| payments | The mint process, approvals, sanctions check, MQ intake, reconciliation. No database: Temporal keeps its state | ledger and gateway over REST |
| ledger | Accounts, bookings, redemptions, audit log | gateway over Kafka |
| gateway | The signing key, transaction numbers, the event index | Besu |

## The rules that keep money safe

1. **Hold before mint, burn before pay.** At any moment, tokens in circulation are at most the money set aside.
2. **After a mint, only forward.** A hold is released only on a definite "no" from the chain. A timeout is not a "no".
3. **Every step can be repeated.** The payment id names the workflow, the booking, the transaction and the on-chain reference. Each refuses a second copy on its own, so one mistake is not enough to double a payment.
4. **Save, then send.** The gateway stores the signed transaction before sending it. After a crash it sends the same bytes, and the chain can accept them only once.

## Consistency

The ledger is strongly consistent: one PostgreSQL transaction for each booking. Ledger and chain are eventually
consistent with each other. When the chain is unreachable the platform chooses consistency over availability: new
payments are accepted and wait, and no token is promised. Two of four QBFT validators cannot form a majority, so the
chain makes the same choice.

Kafka's exactly-once mode covers Kafka to Kafka only. Here the effects are in PostgreSQL, so delivery is at least once
and the inbox table drops repeats.

## Limits worth knowing

- The gateway runs as one instance per signing key. More would need the transaction counter in the database.
- The outbox relay is polled every 200 ms. Change data capture would be faster, with more to operate.
- `GET /settlements` and `GET /mints` return everything. Real volumes need paging by day.

## Changing the database without downtime

Expand, move, contract. Add the new column as nullable, write both, backfill, switch reads, and drop the old column in
a later release. Every version must work with the schema before and after it, because both run during a rollout. Events
follow the same rule: fields are added and never renamed, and readers ignore what they do not know.

---

[Back: Azure](azure.md) · [Front page](../README.md) · [Next: Decisions](decisions.md)

<!-- SPDX-FileCopyrightText: 2026 Jamie Rowe -->
<!-- SPDX-License-Identifier: MIT -->
