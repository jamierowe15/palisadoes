# <a href="README.md"><img src="art/icon-workflow.svg" width="40" align="center" alt="All documents"></a> Decisions

| # | Decision | Why | What it costs |
|---|---|---|---|
| 1 | Temporal for minting | A payment can wait hours for a chain or a person. Hand-written state tables, timers and retries would be a worse copy of it | One more system to run |
| 2 | Events, not Temporal, for redemption | Two steps between two services that already share Kafka | Harder to see the whole flow in one place |
| 3 | Outbox table, not a Kafka send in the transaction | A send cannot be rolled back | Up to 200 ms delay |
| 4 | Besu with QBFT | Permissioned, and a block is final at once. No waiting for confirmations | Needs more than two thirds of validators alive |
| 5 | Besu runs the Cancun rules, not Prague | Prague makes blocks call system contracts that a private genesis does not have. EIP-7702 is shown on Anvil instead | One feature lives on another chain |
| 6 | Private details stay off chain, with a salted hash on it | Besu has removed its private transactions | Parties must exchange documents themselves |
| 7 | An upgradeable token behind a proxy | A bank must be able to fix a fault | The upgrade key is powerful, so it has its own role |
| 8 | Reference check inside the contract as well | It still holds if every service is wrong | One storage write for each mint |
| 9 | Retries in Temporal only, not also in the HTTP client | Two layers multiply: 5 times 5 is 25 calls to a service in trouble | A blip costs one workflow retry |
| 10 | Money as whole cents in a `long` | Exact and fast | Currencies need their number of decimals looked up |

## Buy or build

| Need | Choice | Reason |
|---|---|---|
| Workflow engine | Adopt Temporal | Mature, open source, and wrong to write yourself |
| Token standards | Adopt OpenZeppelin | Reviewed by many. Ours would be reviewed by one |
| Custody in production | Buy | Certified hardware, insurance and round-the-clock cover. The code here is for understanding it |
| Ledger rules | Build | This is the business itself |

---

[Back: Design](design.md) · [Front page](../README.md) · [Next: Security](security.md)

<!-- SPDX-FileCopyrightText: 2026 Jamie Rowe -->
<!-- SPDX-License-Identifier: MIT -->
